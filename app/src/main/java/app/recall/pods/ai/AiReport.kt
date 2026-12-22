package app.recall.pods.ai

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.recall.pods.BuildConfig
import app.recall.pods.feed.Net
import java.io.IOException
import java.io.InterruptedIOException
import java.net.URI
import java.net.URISyntaxException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

enum class ReportReason(val label: String) {
    OFFENSIVE("Offensive or hateful"),
    HARMFUL("Dangerous or harmful"),
    SEXUAL("Sexual content"),
    INACCURATE("Wrong or misleading"),
    OTHER("Something else")
}

/** Everything a report contains. The listener's question is deliberately not part of it. */
data class AiReport(
    val kind: String,
    val reason: ReportReason,
    val note: String,
    val output: String,
    val model: String,
    val appVersion: String
) {
    internal fun fields(): Map<String, String> = mapOf(
        "kind" to kind,
        "reason" to reason.name,
        "note" to note.trim().take(1000),
        "output" to output.take(4000),
        "model" to model,
        "appVersion" to appVersion,
    )

    fun toJson(): String = JSONObject(fields()).toString()

    fun toEmailSubject(): String = "Recall Pods AI report ($kind - ${reason.label})"

    fun toEmailBody(): String = buildString {
        val f = fields()
        appendLine("Type: ${f["kind"]}")
        appendLine("Reason: ${reason.label} (${f["reason"]})")
        appendLine("Model: ${f["model"]}")
        appendLine("App version: ${f["appVersion"]}")
        val cleanNote = f["note"].orEmpty()
        if (cleanNote.isNotEmpty()) {
            appendLine()
            appendLine("Note:")
            appendLine(cleanNote)
        }
        appendLine()
        appendLine("AI response:")
        append(f["output"].orEmpty())
    }
}

/**
 * Sends reports to RECALL_REPORT_URL from inside the app. An email draft to RECALL_SUPPORT_EMAIL is
 * optional support, and the only route in a debug build without a receiver.
 */
object AiReports {
    val hasWebhook: Boolean
        get() = isValidEndpoint(BuildConfig.AI_REPORT_URL)

    val hasEmail: Boolean
        get() = isValidEmail(BuildConfig.AI_REPORT_EMAIL)

    val available: Boolean
        get() = hasWebhook || hasEmail

    /**
     * A real https address with a host, and no name, password or token inside it. Debug builds may
     * also post over http to a fake receiver on this device.
     */
    internal fun isValidEndpoint(url: String, allowLoopbackHttp: Boolean = BuildConfig.DEBUG): Boolean {
        val uri = try { URI(url.trim()) } catch (e: URISyntaxException) { return false }
        if (uri.rawUserInfo != null || uri.rawFragment != null) return false
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return false
        return when (uri.scheme?.lowercase()) {
            "https" -> true
            "http" -> allowLoopbackHttp && ServerPolicy.isLoopback(host)
            else -> false
        }
    }

    /** Redirects are refused, so a report only ever reaches the configured receiver. */
    internal fun noRedirects(base: OkHttpClient): OkHttpClient =
        base.newBuilder().followRedirects(false).followSslRedirects(false).build()

    private val client by lazy { noRedirects(Net.client.newBuilder().callTimeout(30, TimeUnit.SECONDS).build()) }

    /** What the listener reads when a report could not be delivered. Their note is kept for a retry. */
    internal fun failureMessage(e: Throwable): String = when (e) {
        is ReportNotAccepted -> "The report service did not accept it (HTTP ${e.code}). Try again later."
        is InterruptedIOException -> "The report service didn't answer in time. Try again."
        is IOException -> "The report was not sent. Check your connection and try again."
        else -> "The report was not sent. Try again."
    }

    internal fun isValidEmail(email: String): Boolean {
        val trimmed = email.trim()
        if (trimmed.isEmpty() || trimmed == "CONTACT_EMAIL_HERE") return false
        if (trimmed.any { it.isWhitespace() || it.isISOControl() }) return false
        val parts = trimmed.split('@')
        if (parts.size != 2) return false
        val (local, domain) = parts
        return local.isNotEmpty() && domain.length >= 3 && '.' in domain && !domain.startsWith('.') && !domain.endsWith('.')
    }

    fun openEmail(context: Context, report: AiReport) {
        val address = BuildConfig.AI_REPORT_EMAIL.trim()
        check(isValidEmail(address)) { "Support email is not configured." }
        val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", address, null)).apply {
            putExtra(Intent.EXTRA_SUBJECT, report.toEmailSubject())
            putExtra(Intent.EXTRA_TEXT, report.toEmailBody())
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /**
     * Delivers [report] and returns only once the receiver accepted it with a 2xx. [id] stays the same
     * across retries of one report, so a receiver can drop a copy that arrived before a timeout.
     */
    suspend fun send(
        report: AiReport, id: String,
        url: String = BuildConfig.AI_REPORT_URL, http: OkHttpClient = client,
    ) = withContext(Dispatchers.IO) {
        check(isValidEndpoint(url)) { "Reporting is not set up in this version of the app." }
        val request = Request.Builder()
            .url(url.trim())
            .post(report.toJson().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("Accept", "application/json")
            .header("Idempotency-Key", id)
            .build()
        http.newCall(request).execute().use { response ->
            if (response.code !in 200..299) throw ReportNotAccepted(response.code)
        }
    }
}

/** The receiver answered, but not with a 2xx, so the report doesn't count as delivered. */
class ReportNotAccepted(val code: Int) : IOException("The report service answered HTTP $code.")
