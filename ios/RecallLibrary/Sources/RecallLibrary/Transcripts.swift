import Foundation

/// Reads SRT, WebVTT or plain text, and groups it into pieces for search.
/// Android's `Transcripts.kt` must give the same result for `contracts/v1/transcript.json`.
enum Transcripts {
    /// One cue, or a whole text without times, which starts at 0.
    struct Segment: Equatable, Sendable {
        var startS: Double
        var text: String
    }

    private static let timeLine = try! NSRegularExpression(
        pattern: "(\\d{1,2}:)?(\\d{1,2}):(\\d{2})[.,](\\d{1,3})\\s*-->\\s*(\\d{1,2}:)?(\\d{1,2}):(\\d{2})[.,](\\d{1,3})")
    private static let blockSep = try! NSRegularExpression(pattern: "\n\n+")
    private static let htmlTag = try! NSRegularExpression(pattern: "<[^>]+>")

    static func parse(_ raw: String) -> [Segment] {
        let text = raw.replacingOccurrences(of: "\r\n", with: "\n").trimmingCharacters(in: .whitespacesAndNewlines)
        let ns = text as NSString
        let fullRange = NSRange(location: 0, length: ns.length)
        if timeLine.firstMatch(in: text, range: fullRange) == nil {
            return text.isEmpty ? [] : [Segment(startS: 0, text: text)]
        }
        var out: [Segment] = []
        let blockRanges = blockSep.matches(in: text, range: fullRange).map { $0.range }
        var prev = 0
        for br in blockRanges {
            let block = ns.substring(with: NSRange(location: prev, length: br.location - prev))
            prev = br.location + br.length
            if let seg = parseBlock(block) { out.append(seg) }
        }
        let block = ns.substring(from: prev)
        if let seg = parseBlock(block) { out.append(seg) }
        return out
    }

    private static func parseBlock(_ block: String) -> Segment? {
        let lines = block.components(separatedBy: "\n")
        guard let idx = lines.firstIndex(where: { timeLine.firstMatch(in: $0, range: NSRange($0.startIndex..., in: $0)) != nil }) else { return nil }
        guard let m = timeLine.firstMatch(in: lines[idx], range: NSRange(lines[idx].startIndex..., in: lines[idx])) else { return nil }
        func g(_ i: Int) -> String? {
            let r = m.range(at: i)
            return r.location != NSNotFound ? (lines[idx] as NSString).substring(with: r) : nil
        }
        let startS = seconds(g(1), g(2)!, g(3)!, g(4) ?? "")
        let endS = seconds(g(5), g(6)!, g(7)!, g(8) ?? "")
        _ = endS
        let body = lines[(idx + 1)...]
            .map { htmlTag.stringByReplacingMatches(in: $0, range: NSRange($0.startIndex..., in: $0), withTemplate: "").trimmingCharacters(in: .whitespaces) }
            .joined(separator: " ")
            .trimmingCharacters(in: .whitespaces)
        guard !body.isEmpty else { return nil }
        return Segment(startS: startS, text: body)
    }

    private static func seconds(_ h: String?, _ m: String, _ s: String, _ ms: String) -> Double {
        let hours = h.map { $0.trimmingCharacters(in: CharacterSet(charactersIn: ":")).isEmpty ? 0 : Int($0)! } ?? 0
        let padded = ms.padding(toLength: 3, withPad: "0", startingAt: 0)
        return Double(hours) * 3600.0 + Double(Int(m)!) * 60 + Double(Int(s)!) + Double(Int(padded)!) / 1000.0
    }

    /// Joins segments into pieces of about `target` UTF-16 units. Each piece remembers where it starts.
    static func chunk(_ segments: [Segment], target: Int = 1200) -> [Segment] {
        var out: [Segment] = []
        var cur = ""
        var curLen = 0
        var start = 0.0
        for s in segments {
            if cur.isEmpty { start = s.startS }
            let sLen = s.text.utf16.count
            if !cur.isEmpty && curLen + sLen > target {
                out.append(Segment(startS: start, text: cur.trimmingCharacters(in: .whitespaces)))
                cur = ""
                curLen = 0
                start = s.startS
            }
            if sLen > target {
                let units = Array(s.text.utf16)
                var i = 0
                while i < units.count {
                    var end = min(i + target, units.count)
                    if end < units.count && isHighSurrogate(units[end - 1]) && isLowSurrogate(units[end]) {
                        end -= 1
                    }
                    let piece = String(utf16CodeUnits: Array(units[i..<end]), count: end - i)
                    out.append(Segment(startS: s.startS, text: piece.trimmingCharacters(in: .whitespaces)))
                    i = end
                }
                continue
            }
            cur += s.text
            cur += " "
            curLen += sLen + 1
        }
        if !cur.trimmingCharacters(in: .whitespaces).isEmpty {
            out.append(Segment(startS: start, text: cur.trimmingCharacters(in: .whitespaces)))
        }
        return out
    }

    private static func isHighSurrogate(_ u: UInt16) -> Bool { u >= 0xD800 && u <= 0xDBFF }
    private static func isLowSurrogate(_ u: UInt16) -> Bool { u >= 0xDC00 && u <= 0xDFFF }
}
