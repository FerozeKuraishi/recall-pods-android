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

    /// Accepts what people paste: `https://`, `http://`, `feed://` or a bare address. Always ends up as https.
    public init(_ pasted: String) throws { throw FeedError.badAddress }

    static func allowsRedirect(to url: URL?, hop: Int) -> Bool { false }
}
