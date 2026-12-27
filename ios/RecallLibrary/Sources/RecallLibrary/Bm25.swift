import Foundation

/// Keyword ranking for the text on one phone (POD-ADR-003).
/// Android's `Bm25.kt` must give the same order for `contracts/v1/search.json`.
enum Bm25 {
    private static let common: Set<String> = [
        "the", "a", "an", "and", "or", "of", "to", "in", "on", "is", "are", "was", "were", "it", "that", "this",
        "what", "who", "how", "why", "when", "do", "does", "did", "about", "with", "for", "from", "have", "has",
        "my", "i", "you", "we", "they", "be", "as", "at", "by", "me", "said", "say", "podcasts", "podcast",
    ]
    private static let commonBytes = common.map { Array($0.utf8) }

    static func tokens(_ text: String) -> [String] {
        // Bytes, not characters: an accent added to a plain letter would otherwise hide that letter.
        text.lowercased().utf8.split { !isWordByte($0) }.map { String(decoding: $0, as: UTF8.self) }
            .filter { $0.utf8.count > 1 && !common.contains($0) }
    }

    private static func isWordByte(_ byte: UInt8) -> Bool {
        switch byte {
        case UInt8(ascii: "a")...UInt8(ascii: "z"), UInt8(ascii: "A")...UInt8(ascii: "Z"), UInt8(ascii: "0")...UInt8(ascii: "9"), UInt8(ascii: "'"): true
        default: false
        }
    }

    /// Positions of the matching texts, best first.
    static func rank(query: String, texts: [String], limit: Int) -> [Int] {
        var scorer = Scorer(query: query)
        for (position, text) in texts.enumerated() { scorer.add(id: Int64(position), text) }
        return scorer.top(limit).map(Int.init)
    }

    /// Scores texts one at a time, so a large library is never in memory at once.
    struct Scorer: Sendable {
        private struct Match { var id: Int64, length: Int, counts: [Int] }
        private static let k1 = 1.2, b = 0.75

        private let terms: [[UInt8]]
        private var matches: [Match] = []
        /// How many texts contain each term.
        private var textsWith: [Int]
        private var texts = 0
        private var totalLength = 0

        /// True when the question has no word to look for.
        var isEmpty: Bool { terms.isEmpty }

        init(query: String) {
            var seen = Set<String>()
            terms = Bm25.tokens(query).filter { seen.insert($0).inserted }.map { Array($0.utf8) }
            textsWith = Array(repeating: 0, count: terms.count)
        }

        mutating func add(id: Int64, _ text: String) {
            guard !isEmpty else { return }
            // Lowercasing plain text only changes A to Z, so its bytes are read in place. Other text is lowercased first.
            var text = text.utf8.allSatisfy { $0 < 0x80 } ? text : text.lowercased()
            let (length, counts) = text.withUTF8(count)
            texts += 1
            totalLength += length
            guard counts.contains(where: { $0 > 0 }) else { return }
            for (term, hits) in counts.enumerated() where hits > 0 { textsWith[term] += 1 }
            matches.append(Match(id: id, length: length, counts: counts))
        }

        /// Counts the words that `tokens` would return, and how many of them are each term.
        private func count(_ bytes: UnsafeBufferPointer<UInt8>) -> (length: Int, counts: [Int]) {
            var length = 0, counts = Array(repeating: 0, count: terms.count), end = 0
            while end < bytes.count {
                guard Bm25.isWordByte(bytes[end]) else { end += 1; continue }
                let start = end
                while end < bytes.count, Bm25.isWordByte(bytes[end]) { end += 1 }
                func isWord(_ word: [UInt8]) -> Bool {
                    guard word.count == end - start else { return false }
                    for (offset, letter) in word.enumerated() {
                        let byte = bytes[start + offset]
                        if (byte >= UInt8(ascii: "A") && byte <= UInt8(ascii: "Z") ? byte | 0x20 : byte) != letter { return false }
                    }
                    return true
                }
                guard end - start > 1, !(end - start <= 8 && Bm25.commonBytes.contains(where: isWord)) else { continue }
                length += 1
                if let term = terms.firstIndex(where: isWord) { counts[term] += 1 }
            }
            return (length, counts)
        }

        /// IDs of the best matches, best first. Equal scores keep the order they were added in.
        func top(_ limit: Int) -> [Int64] {
            guard texts > 0 else { return [] }
            let average = max(Double(totalLength) / Double(texts), 1)
            let weights = textsWith.map { log(1 + (Double(texts - $0) + 0.5) / (Double($0) + 0.5)) }
            let scores = matches.map { match in
                var score = 0.0
                for (term, hits) in match.counts.enumerated() where hits > 0 {
                    let f = Double(hits)
                    score += weights[term] * (f * (Self.k1 + 1)) / (f + Self.k1 * (1 - Self.b + Self.b * Double(match.length) / average))
                }
                return score
            }
            return matches.indices.sorted { (scores[$0], $1) > (scores[$1], $0) }.prefix(limit).map { matches[$0].id }
        }
    }
}
