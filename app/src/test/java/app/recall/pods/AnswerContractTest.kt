package app.recall.pods

import app.recall.pods.ai.Ask
import app.recall.pods.ai.cleanModelOutput
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The iPhone app must pass the same cases (IOS-ADR-014). */
class AnswerContractTest {
    private val json = JSONObject(File("../contracts/v1/answer.json").readText())

    private fun list(name: String): List<JSONObject> {
        assertEquals("answerText", json.getString("rule"))
        assertEquals(1, json.getInt("version"))
        val items = json.getJSONArray(name)
        assertTrue(items.length() > 0)
        return (0 until items.length()).map(items::getJSONObject)
    }

    @Test fun androidWritesEverySharedPrompt() {
        assertEquals(json.getString("system"), Ask.SYSTEM)
        for (case in list("cases")) {
            val passages = case.getJSONArray("passages").let { all ->
                (0 until all.length()).map { i -> all.getJSONObject(i).run { getString("title") to getString("text") } }
            }
            val plan = Ask.planPrompt(case.getString("question"), passages, case.getInt("contextTokens"))
            val prompt = Ask.buildPrompt(plan.question, passages.map { it.first }.zip(plan.excerpts))
            assertEquals(case.getString("id"), case.getString("expected"), prompt)
        }
    }

    @Test fun androidCleansEverySharedReply() {
        for (reply in list("replies")) assertEquals(reply.getString("id"), reply.getString("expected"), cleanModelOutput(reply.getString("raw")))
    }
}
