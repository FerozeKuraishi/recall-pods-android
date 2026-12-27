import Foundation

/// Reads SRT, WebVTT or plain text, and groups it into pieces for search.
/// Android's `Transcripts.kt` must give the same result for `contracts/v1/transcript.json`.
enum Transcripts {
    /// One cue, or a whole text without times, which starts at 0.
    struct Segment: Equatable, Sendable {
        var startS: Double
        var text: String
    }

    // [0-9], because \d also matches digits that Int can't read.
    private static let timeLine = try! NSRegularExpression(
        pattern: "(?:([0-9]{1,2}):)?([0-9]{1,2}):([0-9]{2})[.,]([0-9]{1,3})\\s*-->\\s*(?:[0-9]{1,2}:)?[0-9]{1,2}:[0-9]{2}[.,][0-9]{1,3}")
    private static let tag = try! NSRegularExpression(pattern: "<[^>]+>")

    static func parse(_ raw: String) -> [Segment] {
        let text = trim(raw.replacingOccurrences(of: "\r\n", with: "\n"))
        guard !text.isEmpty else { return [] }
        guard startTime(in: text) != nil else { return [Segment(startS: 0, text: text)] }
        // More than one empty line only gives empty blocks, which have no time line.
        return text.components(separatedBy: "\n\n").compactMap { block in
            let lines = block.components(separatedBy: "\n")
            for (index, line) in lines.enumerated() {
                guard let startS = startTime(in: line) else { continue }
                let body = trim(lines[(index + 1)...].map(withoutTags).joined(separator: " "))
                return body.isEmpty ? nil : Segment(startS: startS, text: body)
            }
            return nil
        }
    }

    /// Joins segments into pieces of about `target` UTF-16 units. Each piece remembers where it starts.
    static func chunk(_ segments: [Segment], target: Int = 1200) -> [Segment] {
        var pieces: [Segment] = []
        var joined = "", length = 0, startS = 0.0
        func finish() {
            let text = trim(joined)
            if !text.isEmpty { pieces.append(Segment(startS: startS, text: text)) }
            joined = ""
            length = 0
        }
        for segment in segments {
            let size = segment.text.utf16.count
            if length > 0, length + size > target { finish() }
            if size > target {
                pieces += split(segment.text, target: target).map { Segment(startS: segment.startS, text: trim($0)) }
                continue
            }
            if length == 0 { startS = segment.startS }
            joined += segment.text + " "
            length += size + 1
        }
        finish()
        return pieces
    }

    /// Cuts every `target` units, or one earlier where that would halve a character such as an emoji.
    private static func split(_ text: String, target: Int) -> [String] {
        var parts: [String] = []
        var part = String.UnicodeScalarView(), length = 0
        for scalar in text.unicodeScalars {
            let size = scalar.value > 0xFFFF ? 2 : 1
            if length > 0, length + size > target {
                parts.append(String(part))
                part = String.UnicodeScalarView()
                length = 0
            }
            part.append(scalar)
            length += size
        }
        parts.append(String(part))
        return parts
    }

    private static func startTime(in text: String) -> Double? {
        guard text.contains("-->"), // much quicker than the pattern for lines without a time
              let match = timeLine.firstMatch(in: text, range: NSRange(location: 0, length: text.utf16.count)) else { return nil }
        func number(_ group: Int, digits: Int = 0) -> Double {
            guard let range = Range(match.range(at: group), in: text) else { return 0 }
            return Double(text[range].padding(toLength: max(digits, text[range].count), withPad: "0", startingAt: 0)) ?? 0
        }
        return number(1) * 3600 + number(2) * 60 + number(3) + number(4, digits: 3) / 1000
    }

    private static func withoutTags(_ line: String) -> String {
        guard line.contains("<") else { return trim(line) }
        return trim(tag.stringByReplacingMatches(in: line, range: NSRange(location: 0, length: line.utf16.count), withTemplate: ""))
    }

    private static func trim(_ text: String) -> String { text.trimmingCharacters(in: .whitespacesAndNewlines) }
}
