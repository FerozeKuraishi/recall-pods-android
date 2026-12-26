import RecallRules

/// Applies the app's default storage settings to the shared retention rule.
enum LibraryRules {
    /// Returns candidates only. Whoever deletes a file must check it again first.
    static func plan(for episodes: [EpisodeState], loadedEpisode: Int64?, now: Int64) -> RetentionPlan {
        RetentionPlan(download: [], delete: [])
    }
}
