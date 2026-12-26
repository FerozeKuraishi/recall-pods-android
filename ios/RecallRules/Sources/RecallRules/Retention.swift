/// What the retention rules need to know about one episode. Times are UTC milliseconds.
public struct EpisodeState: Equatable, Sendable {
    public var id: Int64
    public var pubTs: Int64
    public var downloaded: Bool
    public var played: Bool
    public var playedAt: Int64?
    public var kept: Bool
    public var downloadedAt: Int64?
    public var autoDownloadBlocked: Bool

    public init(
        id: Int64, pubTs: Int64, downloaded: Bool, played: Bool, playedAt: Int64?, kept: Bool,
        downloadedAt: Int64? = nil, autoDownloadBlocked: Bool = false
    ) {
        self.id = id
        self.pubTs = pubTs
        self.downloaded = downloaded
        self.played = played
        self.playedAt = playedAt
        self.kept = kept
        self.downloadedAt = downloadedAt
        self.autoDownloadBlocked = autoDownloadBlocked
    }
}

/// Candidates only. Whoever deletes a file must check it again first.
public struct RetentionPlan: Equatable, Sendable {
    public var download: [Int64]
    public var delete: [Int64]

    public init(download: [Int64], delete: [Int64]) {
        self.download = download
        self.delete = delete
    }
}

public enum Retention {
    /// Keep every episode. Zero means no automatic downloads.
    public static let allEpisodes = -1
    public static let dayMs: Int64 = 86_400_000

    public static func plan(
        episodes: [EpisodeState], keepLatest: Int, autoDelete: Bool, graceMs: Int64, now: Int64,
        deletePlayed: Bool = true, deleteOutsideLatest: Bool = true,
        downloadedBeforeDays: Int? = nil, protectedIds: Set<Int64> = []
    ) -> RetentionPlan {
        RetentionPlan(download: [], delete: [])
    }
}
