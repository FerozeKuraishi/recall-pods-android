package app.recall.pods.policy

/** Defaults preserve the original per-show retention policy. */
data class MemorySaverSettings(
    val enabled: Boolean = true,
    val deletePlayed: Boolean = true,
    val playedAfterDays: Int = 1,
    val deleteOutsideLatest: Boolean = true,
    val deleteOldDownloads: Boolean = false,
    val downloadedBeforeDays: Int = 30,
    val deleteUnfinished: Boolean = false,
) {
    companion object {
        const val DAY_MS = 86_400_000L
        val PLAYED_DAYS = listOf(1, 7, 30)
        val DOWNLOAD_DAYS = listOf(7, 30, 90)
    }
}
