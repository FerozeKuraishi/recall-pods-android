package app.recall.pods.ai

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.recall.pods.BuildConfig
import app.recall.pods.feed.Net
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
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

/** Sends reports to RECALL_REPORT_URL when set, or opens an email draft to RECALL_SUPPORT_EMAIL. */
object AiReports {
    val hasWebhook: Boolean
        get() = isValidEndpoint(BuildConfig.AI_REPORT_URL)

    val hasEmail: Boolean
        get() = isValidEmail(BuildConfig.AI_REPORT_EMAIL)

    val available: Boolean
        get() = hasWebhook || hasEmail

    internal fun isValidEndpoint(url: String): Boolean =
        url.startsWith("https://") && url.length > 8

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

    suspend fun send(report: AiReport) = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(BuildConfig.AI_REPORT_URL)
            .post(report.toJson().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("Accept", "application/json")
            .build()
        Net.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("The report could not be sent (HTTP ${response.code}).")
            }
        }
    }
}
