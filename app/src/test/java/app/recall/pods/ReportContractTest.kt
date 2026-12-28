package app.recall.pods

import app.recall.pods.ai.AiReport
import app.recall.pods.ai.ReportReason
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The iPhone app must pass the same cases (IOS-ADR-016). */
class ReportContractTest {
    private val json = JSONObject(File("../contracts/v1/report.json").readText())

    private fun list(name: String): List<JSONObject> {
        assertEquals("answerReport", json.getString("rule"))
        assertEquals(1, json.getInt("version"))
        val items = json.getJSONArray(name)
        assertTrue(items.length() > 0)
        return (0 until items.length()).map(items::getJSONObject)
    }

    private fun text(pieces: JSONArray): String =
        (0 until pieces.length()).joinToString("") { i -> pieces.getJSONObject(i).run { getString("t").repeat(optInt("n", 1)) } }

    @Test fun androidOffersTheSharedReasons() {
        assertEquals(list("reasons").map { it.getString("id") to it.getString("label") }, ReportReason.entries.map { it.name to it.label })
    }

    @Test fun androidWritesEverySharedReport() {
        for (case in list("cases")) {
            val id = case.getString("id")
            val expected = case.getJSONObject("expected")
            val same = listOf("kind", "reason", "model", "appVersion").associateWith(case::getString)
            val report = AiReport(
                same.getValue("kind"), ReportReason.valueOf(same.getValue("reason")), text(case.getJSONArray("note")),
                text(case.getJSONArray("output")), same.getValue("model"), same.getValue("appVersion"),
            )
            assertEquals(id, same + listOf("note", "output").associateWith { text(expected.getJSONArray(it)) }, report.fields())
            assertEquals(id, expected.getString("subject"), report.toEmailSubject())
            assertEquals(id, text(expected.getJSONArray("body")), report.toEmailBody())
        }
    }
}
