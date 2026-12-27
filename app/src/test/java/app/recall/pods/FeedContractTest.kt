package app.recall.pods

import app.recall.pods.feed.FeedParser
import app.recall.pods.model.ParsedEpisode
import app.recall.pods.model.ParsedFeed
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FeedContractTest {

    @Test
    fun androidReadsEverySharedFeed() {
        val root = File("../contracts/v1/feed.json")
        val json = JSONObject(root.readText())

        assertEquals("rule", "parseFeed", json.getString("rule"))
        assertEquals(1, json.getInt("version"))

        val casesArray = json.getJSONArray("cases")
        assertTrue("Expected at least one case", casesArray.length() > 0)

        val seenIds = mutableSetOf<String>()
        for (i in 0 until casesArray.length()) {
            val caseId = casesArray.getJSONObject(i).getString("id")
            assertTrue("Duplicate case id: $caseId", seenIds.add(caseId))
        }

        val failures = mutableListOf<String>()

        for (i in 0 until casesArray.length()) {
            val case = casesArray.getJSONObject(i)
            val caseId = case.getString("id")

            val rejected = case.optBoolean("rejected", false)
            val xml = case.getString("xml")

            if (rejected) {
                try {
                    FeedParser.parse(xml)
                    failures.add("[$caseId] expected exception but parse succeeded")
                } catch (_: Exception) {
                    // expected
                }
                continue
            }

            val expectedFeed: ParsedFeed = try {
                val expected = case.getJSONObject("expected")
                val title = expected.getString("title")
                val author = expected.getString("author")
                val artUrl = if (expected.isNull("artUrl")) null else expected.getString("artUrl")
                val episodesArray = expected.getJSONArray("episodes")
                val episodes = (0 until episodesArray.length()).map { j ->
                    val ep = episodesArray.getJSONObject(j)
                    ParsedEpisode(
                        guid = ep.getString("guid"),
                        title = ep.getString("title"),
                        pubTs = ep.getLong("pubTs"),
                        audioUrl = ep.getString("audioUrl"),
                        durationS = ep.getInt("durationS"),
                        description = ep.getString("description"),
                        artUrl = if (ep.isNull("artUrl")) null else ep.getString("artUrl"),
                        transcriptUrl = if (ep.isNull("transcriptUrl")) null else ep.getString("transcriptUrl"),
                    )
                }
                ParsedFeed(
                    title = title,
                    author = author,
                    artUrl = artUrl,
                    episodes = episodes,
                )
            } catch (e: Exception) {
                failures.add("[$caseId] failed to build expected value: ${e.message}")
                continue
            }

            val actual: ParsedFeed = try {
                FeedParser.parse(xml)
            } catch (e: Exception) {
                failures.add("[$caseId] unexpected exception: ${e.message}")
                continue
            }

            if (actual != expectedFeed) {
                failures.add("[$caseId] mismatch:\n  expected: $expectedFeed\n  actual:   $actual")
            }
        }

        if (failures.isNotEmpty()) {
            throw AssertionError(failures.joinToString("\n"))
        }
    }
}
