package app.recall.pods.ai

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
}

/** Sends reports to the address in the RECALL_REPORT_URL build property. Without one, reporting is hidden. */
object AiReports {
    val available: Boolean
        get() = isValidEndpoint(BuildConfig.AI_REPORT_URL)

    internal fun isValidEndpoint(url: String): Boolean =
        url.startsWith("https://") && url.length > 8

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
