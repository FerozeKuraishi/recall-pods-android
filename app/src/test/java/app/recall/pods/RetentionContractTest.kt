package app.recall.pods

import app.recall.pods.policy.EpState
import app.recall.pods.policy.Retention
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RetentionContractTest {

    @Test
    fun androidMatchesEverySharedCase() {
        val root = File("../contracts/v1/retention.json")
        val json = JSONObject(root.readText())

        assertEquals("rule", "planRetention", json.getString("rule"))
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

            val now = case.getLong("now")
            val keepLatest = case.getInt("keepLatest")
            val autoDelete = case.getBoolean("autoDelete")
            val graceMs = case.getLong("graceMs")
            val deletePlayed = case.getBoolean("deletePlayed")
            val deleteOutsideLatest = case.getBoolean("deleteOutsideLatest")
            val downloadedBeforeDays = if (case.has("downloadedBeforeDays")) case.getInt("downloadedBeforeDays") else null
            val protectedIdsArray = case.getJSONArray("protectedIds")
            val protectedIds = (0 until protectedIdsArray.length()).map { protectedIdsArray.getLong(it) }.toSet()

            val episodesArray = case.getJSONArray("episodes")
            val episodes = (0 until episodesArray.length()).map { j ->
                val ep = episodesArray.getJSONObject(j)
                EpState(
                    id = ep.getLong("id"),
                    pubTs = ep.getLong("pubTs"),
                    downloaded = ep.optBoolean("downloaded", false),
                    played = ep.optBoolean("played", false),
                    playedAt = if (ep.has("playedAt")) ep.getLong("playedAt") else null,
                    kept = ep.optBoolean("kept", false),
                    downloadedAt = if (ep.has("downloadedAt")) ep.getLong("downloadedAt") else null,
                    autoDownloadBlocked = ep.optBoolean("autoDownloadBlocked", false),
                )
            }

            val result = Retention.plan(
                episodes = episodes,
                keepLatest = keepLatest,
                autoDelete = autoDelete,
                graceMs = graceMs,
                now = now,
                deletePlayed = deletePlayed,
                deleteOutsideLatest = deleteOutsideLatest,
                downloadedBeforeDays = downloadedBeforeDays,
                protectedIds = protectedIds,
            )

            val expected = case.getJSONObject("expected")
            val expectedDownloadArray = expected.getJSONArray("download")
            val expectedDownload = (0 until expectedDownloadArray.length()).map { expectedDownloadArray.getLong(it) }
            val expectedDeleteArray = expected.getJSONArray("delete")
            val expectedDelete = (0 until expectedDeleteArray.length()).map { expectedDeleteArray.getLong(it) }

            val actualDownload = result.download
            val actualDelete = result.delete

            if (actualDownload != expectedDownload) {
                failures.add("[$caseId] download: expected $expectedDownload but got $actualDownload")
            }
            if (actualDelete != expectedDelete) {
                failures.add("[$caseId] delete: expected $expectedDelete but got $actualDelete")
            }
        }

        if (failures.isNotEmpty()) {
            throw AssertionError(failures.joinToString("\n"))
        }
    }
}
