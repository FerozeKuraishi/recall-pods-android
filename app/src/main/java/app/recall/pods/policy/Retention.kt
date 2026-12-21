package app.recall.pods.policy

/** What the retention rules need to know about one episode. */
data class EpState(
    val id: Long,
    val pubTs: Long,
    val downloaded: Boolean,
    val played: Boolean,
    val playedAt: Long?,
    val kept: Boolean,
    val downloadedAt: Long? = null,
    val autoDownloadBlocked: Boolean = false,
)

data class Plan(val download: List<Long>, val delete: List<Long>)

/**
 * The "keep it light" rules, per show:
 *  - the newest [keepLatest] episodes (or [ALL_EPISODES]) are the ones worth having;
 *  - unplayed ones among them are downloaded;
 *  - with [autoDelete], a downloaded episode is deleted once it has been played
 *    for [graceMs], or once it has fallen out of the newest [keepLatest];
 *  - an episode the user pinned ([EpState.kept]) is never deleted and, if played
 *    or old, is simply left alone.
 */
object Retention {
    /** Stored in shows.keep_latest; zero retains its existing meaning of no automatic downloads. */
    const val ALL_EPISODES = -1

    fun plan(
        episodes: List<EpState>, keepLatest: Int, autoDelete: Boolean, graceMs: Long, now: Long,
        deletePlayed: Boolean = true, deleteOutsideLatest: Boolean = true,
        downloadedBeforeDays: Int? = null, protectedIds: Set<Long> = emptySet(),
    ): Plan {
        val ordered = episodes.sortedWith(compareByDescending<EpState> { it.pubTs }.thenByDescending { it.id })
        val latest = if (keepLatest == ALL_EPISODES) ordered else ordered.take(keepLatest.coerceAtLeast(0))
        val latestIds = latest.map { it.id }.toSet()

        val download = latest.filter { !it.downloaded && !it.played && !it.autoDownloadBlocked }.map { it.id }

        val delete = if (!autoDelete) emptyList() else episodes.filter { e ->
            e.downloaded && !e.kept && e.id !in protectedIds && (
                (deletePlayed && e.played && e.playedAt != null && now - e.playedAt >= graceMs) ||
                    (deleteOutsideLatest && e.id !in latestIds) ||
                    (downloadedBeforeDays != null && e.downloadedAt != null &&
                        now - e.downloadedAt >= downloadedBeforeDays.coerceAtLeast(1) * MemorySaverSettings.DAY_MS)
                )
        }.map { it.id }

        return Plan(download = download, delete = delete)
    }
}
