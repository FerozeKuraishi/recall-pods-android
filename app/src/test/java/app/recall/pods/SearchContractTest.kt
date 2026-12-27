package app.recall.pods

import app.recall.pods.ai.Bm25
import app.recall.pods.feed.Transcripts
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The iPhone app must pass the same cases (IOS-ADR-012). */
class SearchContractTest {
    private fun cases(name: String, rule: String): List<JSONObject> {
        val json = JSONObject(File("../contracts/v1/$name.json").readText())
        assertEquals(rule, json.getString("rule"))
        assertEquals(1, json.getInt("version"))
        val cases = json.getJSONArray("cases")
        assertTrue(cases.length() > 0)
        return (0 until cases.length()).map(cases::getJSONObject)
    }

    private fun <T> JSONArray.list(read: JSONArray.(Int) -> T): List<T> = (0 until length()).map { read(it) }

    @Test fun androidCutsEverySharedTranscript() {
        for (case in cases("transcript", "chunkTranscript")) {
            val expected = case.getJSONArray("expected").list { getJSONObject(it).run { getDouble("startS") to getString("text") } }
            assertEquals(case.getString("id"), expected, Transcripts.chunk(Transcripts.parse(case.getString("raw")), case.getInt("target")))
        }
    }

    @Test fun androidRanksEverySharedQuestion() {
        for (case in cases("search", "rankText")) {
            val texts = case.getJSONArray("texts").list { getString(it) }
            assertEquals(case.getString("id"), case.getJSONArray("expected").list { getInt(it) }, Bm25.rank(case.getString("query"), texts, case.getInt("limit")))
        }
    }
}
