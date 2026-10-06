package app.recall.pods.policy

/** What the retention rules need to know about one episode. */
data class EpState(
    val id: Long,
    val pubTs: Long,
    val downloaded: Boolean,
    val played: Boolean,
    val playedAt: Long?,
    val kept: Boolean,
)

data class Plan(val download: List<Long>, val delete: List<Long>)

/**
 * The "keep it light" rules, per show:
 *  - the newest [keepLatest] episodes are the ones worth having;
 *  - unplayed ones among them are downloaded;
 *  - with [autoDelete], a downloaded episode is deleted once it has been played
 *    for [graceMs], or once it has fallen out of the newest [keepLatest];
 *  - an episode the user pinned ([EpState.kept]) is never deleted and, if played
 *    or old, is simply left alone.
 */
object Retention {
    fun plan(episodes: List<EpState>, keepLatest: Int, autoDelete: Boolean, graceMs: Long, now: Long): Plan {
        val latest = episodes.sortedByDescending { it.pubTs }.take(keepLatest.coerceAtLeast(0))
        val latestIds = latest.map { it.id }.toSet()

        val download = latest.filter { !it.downloaded && !it.played }.map { it.id }

        val delete = if (!autoDelete) emptyList() else episodes.filter { e ->
            e.downloaded && !e.kept && (
                (e.played && e.playedAt != null && now - e.playedAt >= graceMs) ||
                    e.id !in latestIds
                )
        }.map { it.id }

        return Plan(download = download, delete = delete)
    }
}
