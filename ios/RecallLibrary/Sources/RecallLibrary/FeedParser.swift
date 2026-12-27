import Foundation
#if canImport(FoundationXML)
import FoundationXML
#endif

public struct NotAPodcastFeed: Error {}

/// Reads a podcast RSS feed. Android's `FeedParser.kt` must give the same result for `contracts/v1/feed.json`.
public enum FeedParser {
    public static func parse(_ data: Data) throws -> ParsedFeed {
        let cleaned = stripLeading(data)
        if cleaned.isEmpty { throw NotAPodcastFeed() }

        let delegate = Delegate()
        let parser = XMLParser(data: cleaned)
        parser.delegate = delegate
        parser.shouldProcessNamespaces = false
        parser.shouldResolveExternalEntities = false

        // Linux reports success for a feed that stops halfway, so check that every element was closed.
        guard parser.parse(), delegate.openElements == 0 else { throw NotAPodcastFeed() }
        if delegate.channelTitle.isEmpty && delegate.episodes.isEmpty { throw NotAPodcastFeed() }

        return ParsedFeed(
            title: delegate.channelTitle,
            author: delegate.channelAuthor,
            artUrl: delegate.artUrl,
            episodes: delegate.episodes
        )
    }

    private static func stripLeading(_ data: Data) -> Data {
        var idx = 0
        let count = data.count

        // BOM: EF BB BF
        if count >= 3 && data[data.startIndex] == 0xEF
            && data[data.startIndex + 1] == 0xBB
            && data[data.startIndex + 2] == 0xBF {
            idx = 3
        }

        // Leading whitespace (spaces, tabs, newlines) in any order
        while idx < count {
            let byte = data[data.startIndex + idx]
            if byte == 0x20 || byte == 0x09 || byte == 0x0A || byte == 0x0D {
                idx += 1
            } else {
                break
            }
        }

        return idx == 0 ? data : data.subdata(in: data.startIndex + idx ..< data.endIndex)
    }
}

private final class Delegate: NSObject, XMLParserDelegate {
    var channelTitle = ""
    var channelAuthor = ""
    var episodes: [ParsedEpisode] = []
    var openElements = 0

    private var itunesArt: String?
    private var logoArt: String?
    var artUrl: String? { itunesArt ?? logoArt }

    private var text = ""
    private var inItem = false
    private var inChannelImage = false

    private var guid = ""
    private var title = ""
    private var pub = ""
    private var audio = ""
    private var duration = ""
    private var desc = ""
    private var content = ""
    private var itemArt: String?
    private var transcript: String?

    // Date formatters created once per parse
    private let dfRFC822 = makeFormatter("d MMM yyyy HH:mm:ss Z")
    private let dfRFC822zzz = makeFormatter("d MMM yyyy HH:mm:ss zzz")
    private let dfRFC822Short = makeFormatter("d MMM yyyy HH:mm Z")
    private let dfISO = makeFormatter("yyyy-MM-dd'T'HH:mm:ssZ")
    private let dfISOXXXXX = makeFormatter("yyyy-MM-dd'T'HH:mm:ssXXXXX")

    private static func makeFormatter(_ format: String) -> DateFormatter {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = TimeZone(identifier: "UTC")
        f.dateFormat = format
        return f
    }

    // MARK: - XMLParserDelegate

    func parser(_ parser: XMLParser, didStartElement elementName: String, namespaceURI: String?,
                qualifiedName qName: String?, attributes attributeDict: [String: String] = [:]) {
        openElements += 1
        text = ""
        switch elementName {
        case "item":
            inItem = true
            guid = ""; title = ""; pub = ""; audio = ""; duration = ""
            desc = ""; content = ""; itemArt = nil; transcript = nil
        case "image":
            if !inItem { inChannelImage = true }
        case "itunes:image":
            if let href = attributeDict["href"] {
                if inItem {
                    itemArt = href
                } else if itunesArt == nil {
                    itunesArt = href
                }
            }
        case "enclosure":
            if inItem {
                let type = attributeDict["type"] ?? ""
                let url = attributeDict["url"] ?? ""
                if !url.isEmpty && (type.isEmpty || type.hasPrefix("audio") || audio.isEmpty) {
                    audio = url
                }
            }
        case "podcast:transcript":
            if inItem && transcript == nil {
                transcript = attributeDict["url"]
            }
        default:
            break
        }
    }

    func parser(_ parser: XMLParser, foundCharacters string: String) {
        text += string
    }

    func parser(_ parser: XMLParser, foundCDATA CDATA: Data) {
        if let s = String(data: CDATA, encoding: .utf8) {
            text += s
        }
    }

    func parser(_ parser: XMLParser, didEndElement elementName: String, namespaceURI: String?,
                qualifiedName qName: String?) {
        openElements -= 1
        let value = text.trimmingCharacters(in: .whitespacesAndNewlines)
        text = ""

        if inItem {
            switch elementName {
            case "title": title = value
            case "guid": guid = value
            case "pubDate": pub = value
            case "itunes:duration": duration = value
            case "description": desc = value
            case "content:encoded": content = value
            case "item":
                inItem = false
                if !audio.isEmpty {
                    episodes.append(ParsedEpisode(
                        guid: guid.isEmpty ? audio : guid,
                        title: title.isEmpty ? "Untitled" : title,
                        pubTs: parseDate(pub),
                        audioUrl: audio,
                        durationS: parseDuration(duration),
                        description: stripHtml(content.isEmpty ? desc : content),
                        artUrl: itemArt,
                        transcriptUrl: transcript
                    ))
                }
            default:
                break
            }
        } else {
            switch elementName {
            case "title":
                if !inChannelImage && channelTitle.isEmpty { channelTitle = value }
            case "itunes:author":
                if channelAuthor.isEmpty { channelAuthor = value }
            case "url":
                if inChannelImage && logoArt == nil { logoArt = value }
            case "image":
                inChannelImage = false
            default:
                break
            }
        }
    }

    // MARK: - Date parsing

    private func parseDate(_ raw: String) -> Int64 {
        let s = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if s.isEmpty { return 0 }

        // Drop weekday prefix: everything up to and including the first comma
        let stripped: String
        if let commaIdx = s.firstIndex(of: ",") {
            stripped = String(s[s.index(after: commaIdx)...]).trimmingCharacters(in: .whitespaces)
        } else {
            stripped = s
        }

        let formatters = [dfRFC822, dfRFC822zzz, dfRFC822Short, dfISO, dfISOXXXXX]
        for f in formatters {
            if let date = f.date(from: stripped) {
                return Int64((date.timeIntervalSince1970 * 1000).rounded())
            }
        }
        return 0
    }

    // MARK: - Duration parsing

    private func parseDuration(_ raw: String) -> Int {
        let s = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if s.isEmpty { return 0 }

        let parts = s.components(separatedBy: ":")
        var values: [Double] = []
        for p in parts {
            guard let d = Double(p) else { return 0 }
            values.append(d)
        }

        let total: Double
        switch values.count {
        case 1: total = values[0]
        case 2: total = values[0] * 60 + values[1]
        case 3: total = values[0] * 3600 + values[1] * 60 + values[2]
        default: return 0
        }

        guard total.isFinite, total >= 0, total < 1_000_000_000 else { return 0 }
        return Int(total)
    }

    // MARK: - HTML stripping

    private func stripHtml(_ html: String) -> String {
        var s = html
        s = s.replacingOccurrences(of: "(?i)<br\\s*/?>|</p>|</li>", with: "\n", options: .regularExpression)
        s = s.replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
        s = s.replacingOccurrences(of: "&amp;", with: "&")
        s = s.replacingOccurrences(of: "&lt;", with: "<")
        s = s.replacingOccurrences(of: "&gt;", with: ">")
        s = s.replacingOccurrences(of: "&quot;", with: "\"")
        s = s.replacingOccurrences(of: "&#39;", with: "'")
        s = s.replacingOccurrences(of: "&nbsp;", with: " ")
        s = s.replacingOccurrences(of: "[ \\t]+", with: " ", options: .regularExpression)
        s = s.replacingOccurrences(of: "\\n{3,}", with: "\n\n", options: .regularExpression)
        return s.trimmingCharacters(in: .whitespacesAndNewlines)
    }
}
