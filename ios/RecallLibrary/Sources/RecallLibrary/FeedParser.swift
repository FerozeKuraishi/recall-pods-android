import Foundation

public struct NotAPodcastFeed: Error {}

/// Reads a podcast RSS feed. Android's `FeedParser.kt` must give the same result for `contracts/v1/feed.json`.
public enum FeedParser {
    public static func parse(_ data: Data) throws -> ParsedFeed {
        ParsedFeed(title: "")
    }
}
