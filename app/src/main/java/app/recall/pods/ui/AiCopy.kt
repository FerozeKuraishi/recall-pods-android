package app.recall.pods.ui

import app.recall.pods.ai.RuntimeKind
import java.net.URI

/** Says where questions and episode text are processed, so no screen has to guess. */
internal data class AiCopy(
    val place: String,
    val askDisclosure: String,
    val summaryDisclosure: String,
    val askBusy: String,
    val summaryBusy: String,
    val summarize: String,
    val readyWord: String
)

/** Host and port only. Credentials, paths and queries in a server address are never shown. */
internal fun safeServerLabel(baseUrl: String): String? = runCatching {
    val uri = URI(baseUrl.trim())
    if (uri.scheme !in listOf("http", "https")) return@runCatching null
    val host = uri.host ?: return@runCatching null
    if (host.isBlank()) return@runCatching null
    val port = uri.port
    if (port > 0) "$host:$port" else host
}.getOrNull()

internal fun aiCopy(runtime: RuntimeKind, baseUrl: String): AiCopy {
    return if (runtime == RuntimeKind.LOCAL_HTTP) {
        val label = safeServerLabel(baseUrl)
        AiCopy(
            place = if (label != null) "Configured server · $label" else "Configured server",
            askDisclosure = "Your question and matching excerpts go to the configured server.",
            summaryDisclosure = "The episode text is sent to the configured server.",
            askBusy = "Waiting for the configured server…",
            summaryBusy = "Writing a summary on the configured server…",
            summarize = "Summarize on server",
            readyWord = "is configured"
        )
    } else {
        AiCopy(
            place = "On this device",
            askDisclosure = "Your question and the excerpts stay on this phone.",
            summaryDisclosure = "The episode text stays on this phone.",
            askBusy = "Thinking on your phone…",
            summaryBusy = "Writing a summary on your phone…",
            summarize = "Summarize on device",
            readyWord = "is ready"
        )
    }
}
