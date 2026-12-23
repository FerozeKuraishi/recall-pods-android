package app.recall.pods.policy

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.NetworkType
import java.io.IOException

class WifiOnlyBlocked(
    message: String = "Downloads are set to Wi-Fi only. Connect to Wi-Fi or allow mobile data in Storage.",
    val reason: NetworkDecision = NetworkDecision.WAIT_FOR_WIFI,
) : IOException(message)

enum class NetworkDecision { ALLOWED, WAIT_FOR_WIFI, WAIT_FOR_CONNECTION }

data class NetworkFacts(
    val internet: Boolean,
    val validated: Boolean,
    val captivePortal: Boolean,
    val wifi: Boolean,
    val cellular: Boolean,
    val ethernet: Boolean,
    val otherTransport: Boolean,
    val vpn: Boolean,
    val notMetered: Boolean,
)

/** Decides whether episodes and AI models may download now: on usable unmetered Wi-Fi only, or on any usable network. */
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

    fun decide(facts: NetworkFacts?, wifiOnly: Boolean): NetworkDecision {
        if (facts == null) return NetworkDecision.WAIT_FOR_CONNECTION
        val usable = facts.internet && facts.validated && !facts.captivePortal
        if (!usable) return NetworkDecision.WAIT_FOR_CONNECTION
        if (!wifiOnly) return NetworkDecision.ALLOWED
        return if (facts.wifi && !facts.cellular && !facts.ethernet && !facts.otherTransport && facts.notMetered) {
            NetworkDecision.ALLOWED
        } else {
            NetworkDecision.WAIT_FOR_WIFI
        }
    }

    fun currentFacts(context: Context): NetworkFacts? = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val network = cm?.activeNetwork
        val caps = if (network != null) cm?.getNetworkCapabilities(network) else null
        if (caps == null) {
            NetworkFacts(
                internet = false, validated = false, captivePortal = false,
                wifi = false, cellular = false, ethernet = false,
                otherTransport = false, vpn = false, notMetered = false,
            )
        } else {
            NetworkFacts(
                internet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
                validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
                captivePortal = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL),
                notMetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
                wifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI),
                cellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR),
                ethernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET),
                vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN),
                otherTransport = caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI_AWARE) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_LOWPAN) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_USB),
            )
        }
    }.getOrNull()

    fun decision(context: Context): NetworkDecision = decide(currentFacts(context), wifiOnly(context))

    fun canDownloadNow(context: Context): Boolean = decision(context) == NetworkDecision.ALLOWED

    fun waitingMessage(decision: NetworkDecision): String = when (decision) {
        NetworkDecision.WAIT_FOR_WIFI -> "Downloads are set to Wi-Fi only. Connect to Wi-Fi or allow mobile data in Storage."
        NetworkDecision.WAIT_FOR_CONNECTION -> "No usable internet connection right now. Downloads can start once you're online."
        NetworkDecision.ALLOWED -> ""
    }

    fun usesDataPlan(facts: NetworkFacts?, wifiOnly: Boolean): Boolean =
        !wifiOnly && decide(facts, wifiOnly = false) == NetworkDecision.ALLOWED && decide(facts, wifiOnly = true) == NetworkDecision.WAIT_FOR_WIFI

    fun waitingNote(skipped: Int, reason: NetworkDecision?): String {
        if (skipped <= 0) return ""
        val n = if (skipped == 1) "1 episode" else "$skipped episodes"
        return when (reason) {
            NetworkDecision.WAIT_FOR_CONNECTION -> "$n will download at the next check once you're online."
            else -> "$n will download at the next check on unmetered Wi-Fi. You can allow mobile data in Storage."
        }
    }
}
