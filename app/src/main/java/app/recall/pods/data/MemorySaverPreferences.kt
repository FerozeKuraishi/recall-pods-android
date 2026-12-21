package app.recall.pods.data

import android.content.Context
import app.recall.pods.policy.MemorySaverSettings

class MemorySaverPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("memory-saver", Context.MODE_PRIVATE)

    fun read() = MemorySaverSettings(
        enabled = prefs.getBoolean("enabled", true),
        deletePlayed = prefs.getBoolean("played", true),
        playedAfterDays = prefs.getInt("played-days", 1).takeIf { it in MemorySaverSettings.PLAYED_DAYS } ?: 1,
        deleteOutsideLatest = prefs.getBoolean("outside-latest", true),
        deleteOldDownloads = prefs.getBoolean("old-downloads", false),
        downloadedBeforeDays = prefs.getInt("download-days", 30).takeIf { it in MemorySaverSettings.DOWNLOAD_DAYS } ?: 30,
        deleteUnfinished = prefs.getBoolean("unfinished", false),
    )

    fun save(settings: MemorySaverSettings) {
        prefs.edit().putBoolean("enabled", settings.enabled)
            .putBoolean("played", settings.deletePlayed).putInt("played-days", settings.playedAfterDays)
            .putBoolean("outside-latest", settings.deleteOutsideLatest)
            .putBoolean("old-downloads", settings.deleteOldDownloads).putInt("download-days", settings.downloadedBeforeDays)
            .putBoolean("unfinished", settings.deleteUnfinished).apply()
    }
}
