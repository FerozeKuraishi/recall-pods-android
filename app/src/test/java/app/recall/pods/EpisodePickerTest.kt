package app.recall.pods

import app.recall.pods.policy.EpState
import app.recall.pods.policy.EpisodePicker
import app.recall.pods.policy.PickerCandidate
import app.recall.pods.policy.Retention
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodePickerTest {

    @Test
    fun selectableIdsExcludesDownloadedAndSortsNewestFirst() {
        val episodes = listOf(
            PickerCandidate(id = 1, title = "A", pubTs = 300, downloaded = false, played = false, kept = false),
            PickerCandidate(id = 2, title = "B", pubTs = 200, downloaded = true, played = false, kept = false),
            PickerCandidate(id = 3, title = "C", pubTs = 300, downloaded = false, played = false, kept = false),
            PickerCandidate(id = 4, title = "D", pubTs = 400, downloaded = false, played = false, kept = false),
        )

        val result = EpisodePicker.selectableIds(episodes)

        // id=4 (pubTs=400) first, then id=3 and id=1 (both pubTs=300, tie-break id DESC), id=2 excluded (downloaded)
        assertEquals(listOf(4L, 3L, 1L), result)
    }

    @Test
    fun selectNextMorePicksNextUndownloadedUnselectedNewestFirst() {
        val episodes = listOf(
            PickerCandidate(id = 1, title = "A", pubTs = 500, downloaded = false, played = false, kept = false),
            PickerCandidate(id = 2, title = "B", pubTs = 400, downloaded = true, played = false, kept = false),
            PickerCandidate(id = 3, title = "C", pubTs = 300, downloaded = false, played = false, kept = false),
            PickerCandidate(id = 4, title = "D", pubTs = 200, downloaded = false, played = false, kept = false),
            PickerCandidate(id = 5, title = "E", pubTs = 100, downloaded = false, played = false, kept = false),
        )
        val alreadySelected = setOf(1L)

        val result = EpisodePicker.selectNextMore(episodes, alreadySelected, 3)

        // id=2 is downloaded (skip), id=1 already selected (skip), then 3, 4, 5 in newest-first order
        assertEquals(setOf(1L, 3L, 4L, 5L), result)
    }

    @Test
    fun selectNextMoreHandlesZeroNegativeAndFewerRemaining() {
        val episodes = listOf(
            PickerCandidate(id = 1, title = "A", pubTs = 300, downloaded = false, played = false, kept = false),
            PickerCandidate(id = 2, title = "B", pubTs = 200, downloaded = false, played = false, kept = false),
            PickerCandidate(id = 3, title = "C", pubTs = 100, downloaded = true, played = false, kept = false),
        )
        val alreadySelected = setOf(1L)

        // count = 0 returns alreadySelected unchanged
        val resultZero = EpisodePicker.selectNextMore(episodes, alreadySelected, 0)
        assertEquals(alreadySelected, resultZero)

        // count = -2 returns alreadySelected unchanged
        val resultNegative = EpisodePicker.selectNextMore(episodes, alreadySelected, -2)
        assertEquals(alreadySelected, resultNegative)

        // count = 5 but only 1 undownloaded unselected remains (id=2; id=3 is downloaded)
        val resultFewer = EpisodePicker.selectNextMore(episodes, alreadySelected, 5)
        assertEquals(setOf(1L, 2L), resultFewer)
    }

    @Test
    fun planManualDownloadIncludesPlayedAndBlockedEpisodes() {
        val episodes = listOf(
            PickerCandidate(id = 1, title = "Old Played Blocked", pubTs = 100, downloaded = false, played = true, kept = false, autoDownloadBlocked = true),
            PickerCandidate(id = 2, title = "New Normal", pubTs = 300, downloaded = false, played = false, kept = false),
            PickerCandidate(id = 3, title = "Downloaded", pubTs = 200, downloaded = true, played = false, kept = false),
            PickerCandidate(id = 4, title = "Mid Played", pubTs = 200, downloaded = false, played = true, kept = false),
        )
        // Request ids 1, 2, 3, 4, and 99 (unknown)
        val requestedIds = setOf(1L, 2L, 3L, 4L, 99L)

        val result = EpisodePicker.planManualDownload(episodes, requestedIds)

        // id=3 excluded (downloaded), id=99 excluded (unknown), sorted newest-first: 2 (300), 4 (200), 1 (100)
        assertEquals(listOf(2L, 4L, 1L), result)
    }

    @Test
    fun filterCandidatesMatchesCaseInsensitiveTrimmedTitle() {
        val items = listOf(
            PickerCandidate(id = 1, title = "Hello World", pubTs = 100, downloaded = false, played = false, kept = false),
            PickerCandidate(id = 2, title = "Goodbye Moon", pubTs = 200, downloaded = false, played = false, kept = false),
            PickerCandidate(id = 3, title = "HELLO Again", pubTs = 300, downloaded = false, played = false, kept = false),
        )

        // Blank query returns all items in original order
        val allBlank = EpisodePicker.filterCandidates(items, "")
        assertEquals(items, allBlank)

        // Whitespace-only query returns all items in original order
        val allWhitespace = EpisodePicker.filterCandidates(items, "   ")
        assertEquals(items, allWhitespace)

        // Trimmed mixed-case query matches substring case-insensitively
        val helloResult = EpisodePicker.filterCandidates(items, "  hello  ")
        assertEquals(listOf(1L, 3L), helloResult.map { it.id })

        // No match returns empty list
        val noMatch = EpisodePicker.filterCandidates(items, "xyz")
        assertTrue(noMatch.isEmpty())
    }

    @Test
    fun retentionNeverDeletesManuallyPickedOlderEpisodeOutsideLatest() {
        val episodes = listOf(
            // Episode 1: older, downloaded, played, kept=true (manually picked / pinned)
            EpState(id = 1, pubTs = 100, downloaded = true, played = true, playedAt = 50_000L, kept = true),
            // Episode 2: older, downloaded, played, kept=false (not pinned)
            EpState(id = 2, pubTs = 200, downloaded = true, played = true, playedAt = 50_000L, kept = false),
            // Episodes 3, 4, 5: newest three (within keepLatest = 3)
            EpState(id = 3, pubTs = 400, downloaded = false, played = false, playedAt = null, kept = false),
            EpState(id = 4, pubTs = 300, downloaded = false, played = false, playedAt = null, kept = false),
            EpState(id = 5, pubTs = 500, downloaded = false, played = false, playedAt = null, kept = false),
        )

        val plan = Retention.plan(
            episodes = episodes,
            keepLatest = 3,
            autoDelete = true,
            graceMs = 0L,
            now = 100_000L,
            deletePlayed = true,
            deleteOutsideLatest = true,
        )

        // Episode 1 is outside latest 3 and played, but kept=true so it must NOT be deleted
        assertFalse("Kept episode #1 should not be deleted", plan.delete.contains(1L))

        // Episode 2 is outside latest 3 and played, kept=false so it SHOULD be deleted
        assertTrue("Unpinned older episode #2 should be deleted", plan.delete.contains(2L))
    }
}
