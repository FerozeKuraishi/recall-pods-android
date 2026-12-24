package app.recall.pods

import app.recall.pods.ai.AiReport
import app.recall.pods.ai.AiReports
import app.recall.pods.ai.ReportReason
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The app and report-service/ must agree on what a report is. */
class ReportServiceTest {
    private val service = listOf(File("../report-service/src/worker.js"), File("report-service/src/worker.js"))
        .first { it.isFile }.readText()

    private fun listed(name: String): List<String> {
        val line = service.lineSequence().single { it.startsWith("const $name = ") }
        return Regex("\"([^\"]+)\"").findAll(line).map { it.groupValues[1] }.toList()
    }

    @Test fun `the service accepts every reason and field the app sends`() {
        assertEquals(ReportReason.entries.map { it.name }.toSet(), listed("REASONS").toSet())
        val report = AiReport("answer", ReportReason.OTHER, "n".repeat(5000), "o".repeat(9000), "m", "0")
        assertEquals(report.fields().keys, listed("FIELDS").toSet())
        assertTrue(service.contains("obj.note.length > ${report.fields().getValue("note").length}"))
        assertTrue(service.contains("obj.output.length > ${report.fields().getValue("output").length}"))
    }

    /** Runs only with RECALL_LOCAL_REPORT_URL set to a service on this computer. See report-service/README.md. */
    @Test fun `the app's own client delivers to a service on this computer`() {
        val url = System.getenv("RECALL_LOCAL_REPORT_URL").orEmpty()
        assumeTrue(url.startsWith("http://127.0.0.1:"))
        val id = UUID.randomUUID().toString()
        val http = AiReports.noRedirects(OkHttpClient())
        val report = AiReport("summary", ReportReason.INACCURATE, "Wrong date é 🎧", "Line one\nLine \"two\"", "Made-up model", "0.1.3")
        runBlocking {
            AiReports.send(report, id, url, http)
            AiReports.send(report.copy(note = "Edited before trying again"), id, url, http)
        }
    }
}
