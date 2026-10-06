package app.recall.pods.data

import android.content.Context
import app.recall.pods.ai.Transcripts
import app.recall.pods.feed.Net
import app.recall.pods.model.Episode
import app.recall.pods.model.Show
import app.recall.pods.policy.Retention
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

data class SyncResult(val show: String, val newEpisodes: Int, val downloaded: Int, val deleted: Int, val error: String?)

/** Refresh feeds, apply the retention rules, download what is wanted, fetch text for search. */
object Sync {
    private val lock = Mutex()
    const val GRACE_MS = 24L * 60 * 60 * 1000

    fun episodeFile(context: Context, id: Long) = File(File(context.filesDir, "episodes"), "$id.mp3")

    suspend fun refreshAll(context: Context): List<SyncResult> = lock.withLock {
        val store = Store.get(context)
        store.shows().map { refreshShow(context, store, it) }
    }

    suspend fun refreshOne(context: Context, showId: Long): SyncResult? = lock.withLock {
        val store = Store.get(context)
        store.show(showId)?.let { refreshShow(context, store, it) }
    }

    /** Runs the rules without touching the network: used after a policy change or after playing. */
    suspend fun applyPolicy(context: Context, showId: Long) = lock.withLock {
        val store = Store.get(context)
        val show = store.show(showId) ?: return@withLock
        val plan = Retention.plan(store.states(showId), show.keepLatest, show.autoDelete, GRACE_MS, System.currentTimeMillis())
        plan.delete.forEach { id -> store.episode(id)?.let(store::deleteFile) }
    }

    private fun refreshShow(context: Context, store: Store, show: Show): SyncResult {
        var added = 0; var downloaded = 0; var deleted = 0
        try {
            val feed = Net.fetchFeed(show.feedUrl)
            added = store.upsertEpisodes(show.id, feed)
            val plan = Retention.plan(store.states(show.id), show.keepLatest, show.autoDelete, GRACE_MS, System.currentTimeMillis())
            for (id in plan.delete) store.episode(id)?.let { store.deleteFile(it); deleted++ }
            for (id in plan.download) {
                val ep = store.episode(id) ?: continue
                downloadEpisode(context, store, ep)
                downloaded++
            }
            // Text for search/summaries: only for episodes we already have audio for, and only once.
            store.episodes(show.id).filter { it.downloaded && !it.hasTranscript }.forEach { indexText(store, it) }
        } catch (e: Exception) {
            return SyncResult(show.title, added, downloaded, deleted, e.message ?: e.javaClass.simpleName)
        }
        return SyncResult(show.title, added, downloaded, deleted, null)
    }

    fun downloadEpisode(context: Context, store: Store, ep: Episode, onProgress: (Long, Long) -> Unit = { _, _ -> }) {
        val dest = episodeFile(context, ep.id)
        Net.download(ep.audioUrl, dest, onProgress)
        store.setFile(ep.id, dest.absolutePath)
    }

    /**
     * Prefers the feed's own transcript (podcast:transcript); otherwise indexes the show notes.
     * Show-notes text is a weaker source than a transcript, which the UI says plainly.
     */
    fun indexText(store: Store, ep: Episode) {
        var chunks: List<Pair<Double, String>> = emptyList()
        ep.transcriptUrl?.let { url ->
            runCatching { Transcripts.chunk(Transcripts.parse(Net.getString(url))) }.onSuccess { chunks = it }
        }
        if (chunks.isEmpty() && ep.description.isNotBlank()) {
            chunks = Transcripts.chunk(Transcripts.parse(ep.title + ". " + ep.description))
        }
        store.replaceChunks(ep.id, chunks)
    }
}
