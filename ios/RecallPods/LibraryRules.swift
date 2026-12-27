import RecallRules

/// Applies the app's default storage settings to the shared retention rule.
enum LibraryRules {
    /// Returns candidates only. Whoever deletes a file must check it again first.
    static func plan(for episodes: [EpisodeState], loadedEpisode: Int64?, now: Int64) -> RetentionPlan {
        let protectedIds: Set<Int64> = loadedEpisode.map { Set([$0]) } ?? []
        return Retention.plan(
            episodes: episodes,
            keepLatest: 3,
            autoDelete: true,
            graceMs: Retention.dayMs,
            now: now,
            deletePlayed: true,
            deleteOutsideLatest: true,
            downloadedBeforeDays: nil,
            protectedIds: protectedIds
        )
    }
}
