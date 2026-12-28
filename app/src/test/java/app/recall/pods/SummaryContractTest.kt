package app.recall.pods

import app.recall.pods.ai.Summarizer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The iPhone app must pass the same cases (IOS-ADR-015). */
class SummaryContractTest {
    private val json = JSONObject(File("../contracts/v1/summary.json").readText())

    private fun list(name: String): List<JSONObject> {
        assertEquals("summaryText", json.getString("rule"))
        assertEquals(1, json.getInt("version"))
        val items = json.getJSONArray(name)
        assertTrue(items.length() > 0)
        return (0 until items.length()).map(items::getJSONObject)
    }

    private fun text(pieces: JSONArray): String =
        (0 until pieces.length()).joinToString("") { i -> pieces.getJSONObject(i).run { getString("t").repeat(optInt("n", 1)) } }

    private fun texts(all: JSONArray): List<String> = (0 until all.length()).map { text(all.getJSONArray(it)) }

    @Test fun androidWritesEverySharedPrompt() {
        assertEquals(json.getString("system"), Summarizer.SYSTEM)
        for (case in list("cases")) {
            val title = text(case.getJSONArray("title"))
            val windows = Summarizer.planWindows(text(case.getJSONArray("text")), case.getInt("contextTokens"), title)
            val prompts = windows.map { Summarizer.chunkPrompt(title, it, whole = windows.size == 1) }
            assertEquals(case.getString("id"), texts(case.getJSONArray("prompts")), prompts)
        }
    }

    @Test fun androidJoinsEverySharedSummary() {
        for (case in list("joins")) {
            val prompt = Summarizer.mergePrompt(texts(case.getJSONArray("parts")), case.getInt("contextTokens"))
            assertEquals(case.getString("id"), text(case.getJSONArray("expected")), prompt)
        }
    }
}
