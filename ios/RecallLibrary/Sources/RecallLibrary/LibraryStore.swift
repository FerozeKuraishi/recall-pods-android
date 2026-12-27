import RecallRules

public enum LibraryError: Error, Equatable {
    /// The file can't be opened or isn't a library. It is left as it was.
    case cannotOpen
    /// A newer version of the app wrote this library. It is left as it was.
    case madeByNewerVersion
    /// SQLite's result code. Never carries SQLite's message: it can quote titles and links.
    case database(Int32)
    case showNotFound
    case invalidEpisodeCount
    case episodeLoaded
    case hasDownloads
}

/// The saved library: followed shows and their episodes. One writer, one file.
public actor LibraryStore {
    static let schemaVersion: Int64 = 1

    public init(path: String) throws {}

    @discardableResult
    public func follow(feedUrl: String, feed: ParsedFeed, keepLatest: Int = 3, now: Int64) throws -> Int64 { 0 }
    @discardableResult
    public func refresh(showId: Int64, feed: ParsedFeed) throws -> Int { 0 }
    public func shows() throws -> [Show] { [] }
    public func episodes(showId: Int64) throws -> [Episode] { [] }
    public func latest(now: Int64) throws -> [Episode] { [] }
    public func setKeepLatest(showId: Int64, count: Int) throws {}
    public func unfollow(showId: Int64, loadedEpisode: Int64? = nil) throws {}
    func execute(_ sql: String) throws {}
    func number(_ sql: String) throws -> Int64 { 0 }
}
