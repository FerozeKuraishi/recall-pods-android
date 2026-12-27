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
        // Sort newest first by pubTs, then by higher id.
        let ordered = episodes.sorted { a, b in
            if a.pubTs != b.pubTs { return a.pubTs > b.pubTs }
            return a.id > b.id
        }

        // Take the newest N before any filtering.
        let latest: [EpisodeState]
        if keepLatest == allEpisodes {
            latest = ordered
        } else {
            latest = Array(ordered.prefix(max(0, keepLatest)))
        }
        let latestIds = Set(latest.map { $0.id })

        // Download: from latest, newest first, unplayed, not downloaded, not blocked.
        let download = latest
            .filter { !$0.downloaded && !$0.played && !$0.autoDownloadBlocked }
            .map { $0.id }

        // Delete: keep input order, only when autoDelete is on.
        let delete: [Int64]
        if autoDelete {
            let ageThreshold: Int64? = downloadedBeforeDays.flatMap { days in
                let clamped = max(1, days)
                let (result, overflow) = Int64(clamped).multipliedReportingOverflow(by: dayMs)
                return overflow ? nil : result
            }
            delete = episodes.filter { e in
                guard e.downloaded, !e.kept, !protectedIds.contains(e.id) else { return false }
                if deletePlayed, e.played, let playedAt = e.playedAt, now - playedAt >= graceMs {
                    return true
                }
                if deleteOutsideLatest, !latestIds.contains(e.id) {
                    return true
                }
                if let threshold = ageThreshold, let downloadedAt = e.downloadedAt,
                   now - downloadedAt >= threshold {
                    return true
                }
                return false
            }.map { $0.id }
        } else {
            delete = []
        }

        return RetentionPlan(download: download, delete: delete)
    }
}
