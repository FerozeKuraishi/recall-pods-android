package app.recall.pods.data

import android.content.Context
import app.recall.pods.model.Show
import app.recall.pods.policy.MemorySaverSettings
import app.recall.pods.policy.PlaybackFiles
import app.recall.pods.policy.Plan
import app.recall.pods.policy.Retention
import java.io.File

data class CleanupFile(
    val episodeId: Long, val title: String, val path: String, val bytes: Long,
    val modifiedAt: Long, val unfinished: Boolean,
)

data class StorageSnapshot(
    val audioBytes: Long = 0, val unfinishedBytes: Long = 0, val modelBytes: Long = 0,
    val candidates: List<CleanupFile> = emptyList(),
) {
    val reclaimableBytes: Long get() = candidates.sumOf { it.bytes }
}

data class CleanupResult(val removed: Int = 0, val freedBytes: Long = 0, val failed: Int = 0)

/** Called under Sync's lock, so cleanup cannot race with episode downloads. */
internal object MemorySaver {
    fun plan(store: Store, show: Show, settings: MemorySaverSettings, now: Long): Plan = Retention.plan(
        store.states(show.id), show.keepLatest, show.autoDelete,
        settings.playedAfterDays * MemorySaverSettings.DAY_MS, now,
        deletePlayed = settings.deletePlayed,
        deleteOutsideLatest = settings.deleteOutsideLatest,
        downloadedBeforeDays = settings.downloadedBeforeDays.takeIf { settings.deleteOldDownloads },
        protectedIds = setOfNotNull(PlaybackFiles.episodeId),
    )

    fun inspect(context: Context): StorageSnapshot {
        val store = Store.get(context)
        val settings = MemorySaverPreferences(context).read()
        val now = System.currentTimeMillis()
        val shows = store.shows()
        val episodes = shows.flatMap { store.episodes(it.id) }.associateBy { it.id }
        val selectedShows = shows.filter { it.autoDelete }.map { it.id }.toSet()
        val audio = shows.flatMap { plan(store, it, settings, now).delete }.mapNotNull { id ->
            val ep = episodes[id] ?: return@mapNotNull null
            val file = ep.filePath?.let(::File) ?: return@mapNotNull null
            if (!file.isFile || file.canonicalFile != Sync.episodeFile(context, id).canonicalFile) return@mapNotNull null
            CleanupFile(id, ep.title, file.path, file.length(), file.lastModified(), false)
        }
        val episodeFiles = File(context.filesDir, "episodes").listFiles().orEmpty().filter { it.isFile }
        val partials = episodeFiles.filter { it.name.endsWith(".mp3.part") }
        val unfinished = if (!settings.deleteUnfinished) emptyList() else partials.mapNotNull { file ->
            val id = file.name.removeSuffix(".mp3.part").toLongOrNull() ?: return@mapNotNull null
            val ep = episodes[id] ?: return@mapNotNull null
            if (ep.kept || ep.showId !in selectedShows || id == PlaybackFiles.episodeId ||
                file.lastModified() <= 0 || now - file.lastModified() < MemorySaverSettings.DAY_MS
            ) return@mapNotNull null
            CleanupFile(id, ep.title, file.path, file.length(), file.lastModified(), true)
        }
        return StorageSnapshot(
            audioBytes = episodeFiles.filter { it.name.endsWith(".mp3") }.sumOf { it.length() },
            unfinishedBytes = partials.sumOf { it.length() },
            modelBytes = File(context.filesDir, "models").listFiles().orEmpty().filter { it.isFile }.sumOf { it.length() },
            candidates = audio + unfinished,
        )
    }

    /** Manual cleanup is limited to the preview the user approved, rechecking eligibility. */
    fun clean(context: Context, automatic: Boolean, approved: List<CleanupFile>? = null): CleanupResult {
        if (automatic && !MemorySaverPreferences(context).read().enabled) return CleanupResult()
        val store = Store.get(context)
        val candidates = inspect(context).candidates
        val approvedFiles = approved?.associateBy { it.path }
        var removed = 0; var freed = 0L; var failed = 0
        for (candidate in candidates) {
            if (approvedFiles != null && approvedFiles[candidate.path] != candidate) continue
            if (automatic && !MemorySaverPreferences(context).read().enabled) break
            val success = runCatching {
                val file = File(candidate.path)
                if (file.length() != candidate.bytes || file.lastModified() != candidate.modifiedAt) return@runCatching false
                if (candidate.unfinished) store.deleteUnfinished(candidate.episodeId)
                else store.episode(candidate.episodeId)?.let { store.deleteFile(it, automatic = true) } ?: false
            }.getOrDefault(false)
            if (success) { removed++; freed += candidate.bytes } else failed++
        }
        return CleanupResult(removed, freed, failed)
    }
}
