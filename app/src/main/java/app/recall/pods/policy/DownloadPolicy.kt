package app.recall.pods.policy

import android.content.Context
import android.net.ConnectivityManager
import androidx.work.NetworkType
import java.io.IOException

class WifiOnlyBlocked(
    message: String = "Downloads are set to Wi-Fi only. Connect to Wi-Fi or allow mobile data in Storage.",
) : IOException(message)

/** Controls whether episodes and AI models may download over metered (mobile) networks. */
object DownloadPolicy {
    private const val PREFS_NAME = "download-settings"
    private const val KEY_WIFI_ONLY = "wifi-only"

    fun wifiOnly(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_WIFI_ONLY, true)

    fun setWifiOnly(context: Context, wifiOnly: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_WIFI_ONLY, wifiOnly)
            .apply()
    }

    fun requiredNetworkType(wifiOnly: Boolean): NetworkType =
        if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED

    fun allowsDownload(wifiOnly: Boolean, isMetered: Boolean): Boolean =
        !wifiOnly || !isMetered

    fun isMetered(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        cm?.isActiveNetworkMetered == true
    }.getOrDefault(false)

    fun canDownloadNow(context: Context): Boolean =
        allowsDownload(wifiOnly(context), isMetered(context))
}
