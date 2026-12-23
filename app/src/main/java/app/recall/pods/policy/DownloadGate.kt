package app.recall.pods.policy

import android.content.Context

/** Re-checks the download setting while a transfer runs. Not thread-safe; one per transfer. */
class DownloadGate(
    private val decide: () -> NetworkDecision,
    private val now: () -> Long = System::currentTimeMillis,
    private val everyMs: Long = 1_000,
) {
    private var lastCheckMs: Long = 0L
    private var hasChecked: Boolean = false

    fun checkNow() {
        lastCheckMs = now()
        hasChecked = true
        val result = decide()
        if (result != NetworkDecision.ALLOWED) {
            throw WifiOnlyBlocked(DownloadPolicy.waitingMessage(result), result)
        }
    }

    fun check() {
        if (hasChecked && now() - lastCheckMs < everyMs) return
        checkNow()
    }

    companion object {
        fun forContext(context: Context) = DownloadGate({ DownloadPolicy.decision(context) })
    }
}
