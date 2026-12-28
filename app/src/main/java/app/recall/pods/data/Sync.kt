package app.recall.pods.data

import android.content.Context
import app.recall.pods.diag.AppLogs
import app.recall.pods.diag.ErrorText
import app.recall.pods.feed.Net
import app.recall.pods.feed.Transcripts
import app.recall.pods.model.Episode
import app.recall.pods.model.Show
import app.recall.pods.model.TextSource
import app.recall.pods.policy.DownloadGate
import app.recall.pods.policy.DownloadPolicy
import app.recall.pods.policy.EpisodePicker
import app.recall.pods.policy.NetworkDecision
import app.recall.pods.policy.PickerCandidate
import app.recall.pods.policy.WifiOnlyBlocked
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

data class SyncResult(
    val show: String,
    val newEpisodes: Int,
    val downloaded: Int,
    val deleted: Int,
    val error: String?,
    val skippedWifiOnly: Int = 0,
    val waitingFor: NetworkDecision? = null,
)

/** Refresh feeds, apply the retention rules, download what is wanted, fetch text for search. */
object Sync {
    private val lock = Mutex()
    const val GRACE_MS = 24L * 60 * 60 * 1000

    fun episodeFile(context: Context, id: Long) = File(File(context.filesDir, "episodes"), "$id.mp3")

    suspend fun refreshAll(context: Context): List<SyncResult> = lock.withLock {
        val store = Store.get(context)
        // Cleanup works even when a feed is unreachable and before downloads need space.
        MemorySaver.clean(context, automatic = true)
        store.shows().map { refreshShow(context, store, it) }
    }

    suspend fun refreshOne(context: Context, showId: Long, onProgress: (Int, Int) -> Unit = { _, _ -> }): SyncResult? = lock.withLock {
        val store = Store.get(context)
        MemorySaver.clean(context, automatic = true)
        store.show(showId)?.let { refreshShow(context, store, it, onProgress) }
    }

    /** Save and refresh under the same lock so cleanup cannot use an outdated episode limit. */
    suspend fun setEpisodeSelection(
        context: Context, showId: Long, keepLatest: Int,
        onSaved: suspend () -> Unit, onProgress: (Int, Int) -> Unit,
    ): SyncResult? = lock.withLock {
        val store = Store.get(context)
        if (store.show(showId) == null) return@withLock null
        store.setEpisodeSelection(showId, keepLatest)
        onSaved()
        MemorySaver.clean(context, automatic = true)
        store.show(showId)?.let { refreshShow(context, store, it, onProgress) }
    }

    /** Runs the rules without touching the network: used after a policy change or after playing. */
    suspend fun applyPolicy(context: Context, showId: Long) = lock.withLock {
        val store = Store.get(context)
        if (store.show(showId) != null) MemorySaver.clean(context, automatic = true)
    }

    suspend fun storageSnapshot(context: Context): StorageSnapshot = lock.withLock { MemorySaver.inspect(context) }

    suspend fun cleanStorage(context: Context, approved: List<CleanupFile>? = null): CleanupResult = lock.withLock {
        MemorySaver.clean(context, automatic = approved == null, approved = approved)
    }

    suspend fun download(context: Context, episodeId: Long) = lock.withLock {
        val store = Store.get(context)
        val ep = store.episode(episodeId) ?: return@withLock
        if (!ep.downloaded) {
            val gate = DownloadGate.forContext(context)
            gate.checkNow()
            downloadEpisode(context, store, ep, gate)
        }
        indexText(store, store.episode(episodeId) ?: return@withLock, DownloadPolicy.canDownloadNow(context))
    }

    /** Download explicitly picked episodes under the lock, check DownloadGate, index text, and protect finished picks. */
    suspend fun downloadEpisodes(
        context: Context, showId: Long, episodeIds: Set<Long>,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): SyncResult? = lock.withLock {
        val store = Store.get(context)
        val show = store.show(showId) ?: return@withLock null
        val candidates = store.episodes(showId).map {
            PickerCandidate(it.id, it.title, it.pubTs, it.downloaded, it.played, it.kept, it.autoDownloadBlocked)
        }
        val toDownload = EpisodePicker.planManualDownload(candidates, episodeIds)
        var downloaded = 0; var skippedWifiOnly = 0; var failed = 0
        var firstError: String? = null
        var waitingFor: NetworkDecision? = null
        val coroutineContext = currentCoroutineContext()
        var networkAllowed = DownloadPolicy.canDownloadNow(context)
        val gate = DownloadGate.forContext(context)
        onProgress(0, toDownload.size)
        for ((index, id) in toDownload.withIndex()) {
            coroutineContext.ensureActive()
            val ep = store.episode(id) ?: continue
            try {
                downloadEpisode(context, store, ep, gate) { _, _ ->
                    coroutineContext.ensureActive()
                    gate.check()
                }
                store.setKept(ep.id, true)
                downloaded++
                store.episode(ep.id)?.let { indexText(store, it, networkAllowed) }
            } catch (e: CancellationException) { throw e }
            catch (e: WifiOnlyBlocked) {
                skippedWifiOnly = toDownload.size - index
                networkAllowed = false
                waitingFor = e.reason
                onProgress(index, toDownload.size)
                break
            }
            catch (e: Exception) {
                failed++
                AppLogs.record("Sync", "episode_download_failed", e, ErrorText.statusOf(e))
                if (firstError == null) firstError = ErrorText.describe(e)
            }
            onProgress(index + 1, toDownload.size)
        }
        SyncResult(
            show.title, 0, downloaded, 0,
            if (failed == 0) null else "$failed episode download(s) failed: $firstError",
            skippedWifiOnly,
            waitingFor = waitingFor,
        )
    }

    suspend fun removeDownload(context: Context, episodeId: Long) = lock.withLock {
        val store = Store.get(context)
        store.episode(episodeId)?.let { check(store.deleteFile(it)) { "Could not remove the download. Stop playback and try again." } }
    }

    suspend fun unsubscribe(context: Context, showId: Long) = lock.withLock { Store.get(context).unsubscribe(showId) }

    private suspend fun refreshShow(context: Context, store: Store, show: Show, onProgress: (Int, Int) -> Unit = { _, _ -> }): SyncResult {
        var added = 0; var downloaded = 0; var deleted = 0; var skippedWifiOnly = 0
        var failed = 0
        var firstError: String? = null
        var waitingFor: NetworkDecision? = null
        try {
            val feed = Net.fetchFeed(show.feedUrl)
            added = store.upsertEpisodes(show.id, feed)
            val settings = MemorySaverPreferences(context).read()
            val currentShow = store.show(show.id) ?: return SyncResult(show.title, added, 0, 0, null)
            val plan = MemorySaver.plan(store, currentShow, settings, System.currentTimeMillis())
            if (settings.enabled) for (id in plan.delete) store.episode(id)?.let {
                if (store.deleteFile(it, automatic = true)) deleted++
            }
            val coroutineContext = currentCoroutineContext()
            var networkAllowed = DownloadPolicy.canDownloadNow(context)
            val gate = DownloadGate.forContext(context)
            onProgress(0, plan.download.size)
            for ((index, id) in plan.download.withIndex()) {
                coroutineContext.ensureActive()
                val ep = store.episode(id) ?: continue
                try {
                    downloadEpisode(context, store, ep, gate) { _, _ ->
                        coroutineContext.ensureActive()
                        gate.check()
                    }
                    downloaded++
                } catch (e: CancellationException) { throw e }
                catch (e: WifiOnlyBlocked) {
                    skippedWifiOnly = plan.download.size - index
                    networkAllowed = false
                    waitingFor = e.reason
                    onProgress(index, plan.download.size)
                    break
                }
                catch (e: Exception) {
                    failed++
                    AppLogs.record("Sync", "episode_download_failed", e, ErrorText.statusOf(e))
                    if (firstError == null) firstError = ErrorText.describe(e)
                }
                onProgress(index + 1, plan.download.size)
            }
            // Text for search/summaries: only for episodes we already have audio for, and only once.
            store.episodes(show.id).filter { it.downloaded && (!it.hasTranscript || (networkAllowed && it.textSource == TextSource.SHOW_NOTES && it.transcriptUrl != null)) }.forEach {
                coroutineContext.ensureActive()
                if (networkAllowed) {
                    networkAllowed = DownloadPolicy.canDownloadNow(context)
                }
                indexText(store, it, networkAllowed)
            }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            AppLogs.record("Sync", "show_refresh_failed", e, ErrorText.statusOf(e))
            return SyncResult(show.title, added, downloaded, deleted, ErrorText.describe(e), skippedWifiOnly, waitingFor = waitingFor)
        }
        return SyncResult(
            show.title, added, downloaded, deleted,
            if (failed == 0) null else "$failed episode download(s) failed: $firstError",
            skippedWifiOnly,
            waitingFor = waitingFor,
        )
    }

    private fun downloadEpisode(context: Context, store: Store, ep: Episode, gate: DownloadGate, onProgress: (Long, Long) -> Unit = { _, _ -> }) {
        gate.checkNow()
        val dest = episodeFile(context, ep.id)
        Net.download(ep.audioUrl, dest, onProgress = { done, total ->
            gate.check()
            onProgress(done, total)
        })
        store.setFile(ep.id, dest.absolutePath)
    }

    /**
     * Prefers the feed's own transcript (podcast:transcript); otherwise indexes the show notes.
     * Show-notes text is a weaker source than a transcript, which the UI says plainly.
     */
    fun indexText(store: Store, ep: Episode, allowNetwork: Boolean) {
        var chunks: List<Pair<Double, String>> = emptyList()
        var source = TextSource.NONE
        if (allowNetwork) {
            ep.transcriptUrl?.let { url ->
                runCatching { Transcripts.chunk(Transcripts.parse(Net.getString(url))) }.onSuccess {
                    if (it.isNotEmpty()) {
                        chunks = it
                        source = TextSource.FEED_TRANSCRIPT
                    }
                }
            }
        }
        if (chunks.isEmpty() && ep.description.isNotBlank()) {
            chunks = Transcripts.chunk(Transcripts.parse(ep.title + ". " + ep.description))
            if (chunks.isNotEmpty()) source = TextSource.SHOW_NOTES
        }
        store.replaceChunks(ep.id, chunks, source)
    }
}
