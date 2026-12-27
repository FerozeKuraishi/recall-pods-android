import Foundation

public enum FeedError: Error, Equatable {
    case badAddress
    case hasPassword
    case status(Int)
    case tooLarge
    case redirectRefused
    case unreachable
    case notAFeed
}

/// An https address the app may fetch a feed from.
public struct FeedAddress: Hashable, Sendable {
    public let url: URL
    public var text: String { url.absoluteString }
    /// Names a show whose feed has no title.
    var host: String { url.host ?? text }

    /// Accepts what people paste: `https://`, `http://`, `feed://` or a bare address. Always ends up as https.
    public init(_ pasted: String) throws {
        var rest = pasted.trimmingCharacters(in: .whitespacesAndNewlines)
        func drop(_ prefix: String) -> Bool {
            guard rest.lowercased().hasPrefix(prefix) else { return false }
            rest.removeFirst(prefix.count)
            return true
        }
        if !drop("feed://") { _ = drop("feed:") }
        let wasHttp = drop("http://")
        if !wasHttp { _ = drop("https://") }

        guard !rest.contains(where: \.isWhitespace), !rest.contains("://"),
              var parts = URLComponents(string: "https://" + rest) else { throw FeedError.badAddress }
        guard parts.user == nil, parts.password == nil else { throw FeedError.hasPassword }
        // A dot is what tells "feeds.example" from a word someone meant to search for.
        guard let host = parts.host, host.contains(".") else { throw FeedError.badAddress }
        parts.host = host.lowercased() // the same show pasted twice must stay one show
        if wasHttp, parts.port == 80 { parts.port = nil }
        parts.fragment = nil
        guard let url = parts.url else { throw FeedError.badAddress }
        self.url = url
    }

    static func allowsRedirect(to url: URL?, hop: Int, limit: Int = 5) -> Bool {
        guard let url, hop <= limit else { return false }
        return url.scheme?.lowercased() == "https" && url.user == nil && url.password == nil
    }
}
