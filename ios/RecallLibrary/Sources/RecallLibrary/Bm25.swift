import Foundation

/// Keyword ranking for the text on one phone (POD-ADR-003).
/// Android's `Bm25.kt` must give the same order for `contracts/v1/search.json`.
enum Bm25 {
    private static let stopSet: Set<String> = [
        "the", "a", "an", "and", "or", "of", "to", "in", "on", "is", "are", "was", "were", "it", "that", "this",
        "what", "who", "how", "why", "when", "do", "does", "did", "about", "with", "for", "from", "have", "has",
        "my", "i", "you", "we", "they", "be", "as", "at", "by", "me", "said", "say", "podcasts", "podcast",
    ]

    private static let tokenRegex = try! NSRegularExpression(pattern: "[a-z0-9']+")

    static func tokens(_ text: String) -> [String] {
        let lower = text.lowercased()
        let ns = lower as NSString
        let matches = tokenRegex.matches(in: lower, range: NSRange(location: 0, length: ns.length))
        return matches.compactMap { m in
            let r = m.range
            guard r.location != NSNotFound else { return nil }
            let val = ns.substring(with: r)
            return val.utf16.count > 1 && !stopSet.contains(val) ? val : nil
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
        /// True when the question has no word to look for.
        var isEmpty: Bool { q.isEmpty }

        private let q: [String]
        private let k1: Double = 1.2
        private let b: Double = 0.75
        private var ids: [Int64] = []
        private var lengths: [Int] = []
        private var counts: [[Int]] = []
        private var df: [Int]
        private var scratch: [Int]
        private var n: Int = 0
        private var totalLength: Int = 0

        init(query: String) {
            var seen = Set<String>()
            q = Bm25.tokens(query).filter { seen.insert($0).inserted }
            df = [Int](repeating: 0, count: q.count)
            scratch = [Int](repeating: 0, count: q.count)
        }

        mutating func add(id: Int64, _ text: String) {
            guard !q.isEmpty else { return }
            for i in 0..<scratch.count { scratch[i] = 0 }
            let len = countInto(text)
            n += 1
            totalLength += len
            var anyMatch = false
            for i in 0..<scratch.count {
                if scratch[i] > 0 { df[i] += 1; anyMatch = true }
            }
            guard anyMatch else { return }
            ids.append(id)
            lengths.append(len)
            counts.append(Array(scratch))
        }

        /// IDs of the best matches, best first. Equal scores keep the order they were added in.
        func top(_ limit: Int) -> [Int64] {
            if n == 0 || ids.isEmpty { return [] }
            let avg = max(Double(totalLength) / Double(n), 1.0)
            let idf = (0..<q.count).map { k -> Double in
                log(1.0 + (Double(n) - Double(df[k]) + 0.5) / (Double(df[k]) + 0.5))
            }
            var scored: [(Int, Double)] = []
            for i in ids.indices {
                var score = 0.0
                let len = Double(lengths[i])
                for k in 0..<q.count {
                    let f = counts[i][k]
                    if f == 0 { continue }
                    score += idf[k] * (Double(f) * (k1 + 1.0)) / (Double(f) + k1 * (1.0 - b + b * len / avg))
                }
                if score > 0 { scored.append((i, score)) }
            }
            scored.sort { a, b in
                if a.1 != b.1 { return a.1 > b.1 }
                return a.0 < b.0
            }
            return scored.prefix(limit).map { ids[$0.0] }
        }

        private func countInto(_ text: String) -> Int {
            let utf8 = Array(text.utf8)
            let hasHigh = utf8.contains { $0 >= 0x80 }
            if !hasHigh {
                return countASCII(utf8)
            }
            let toks = Bm25.tokens(text)
            var c = 0
            for t in toks {
                if let k = q.firstIndex(of: t) { scratch[k] += 1; c += 1 }
            }
            return c
        }

        private func countASCII(_ bytes: [UInt8]) -> Int {
            var count = 0
            var i = 0
            while i < bytes.count {
                if !isTokenByte(bytes[i]) { i += 1; continue }
                let start = i
                while i < bytes.count && isTokenByte(bytes[i]) { i += 1 }
                let len = i - start
                if len < 2 { continue }
                let token = asciiToken(bytes, start: start, len: len)
                if Bm25.stopSet.contains(token) { continue }
                count += 1
                for k in 0..<q.count {
                    if q[k].utf8.count == len && asciiTokenMatches(bytes, start: start, len: len, token: q[k]) {
                        scratch[k] += 1
                    }
                }
            }
            return count
        }

        private func isTokenByte(_ b: UInt8) -> Bool {
            (b >= 0x61 && b <= 0x7A) || (b >= 0x41 && b <= 0x5A) || (b >= 0x30 && b <= 0x39) || b == 0x27
        }

        private func asciiToken(_ bytes: [UInt8], start: Int, len: Int) -> String {
            var s = ""
            s.reserveCapacity(len)
            for i in start..<start + len {
                let b = bytes[i]
                if b >= 0x41 && b <= 0x5A {
                    s.unicodeScalars.append(UnicodeScalar(b + 32))
                } else {
                    s.unicodeScalars.append(UnicodeScalar(b))
                }
            }
            return s
        }

        private func asciiTokenMatches(_ bytes: [UInt8], start: Int, len: Int, token: String) -> Bool {
            let tokenBytes = Array(token.utf8)
            guard tokenBytes.count == len else { return false }
            for j in 0..<len {
                var a = bytes[start + j]
                if a >= 0x41 && a <= 0x5A { a += 32 }
                if a != tokenBytes[j] { return false }
            }
            return true
        }
    }
}
