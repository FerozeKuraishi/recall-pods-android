package app.recall.pods

import app.recall.pods.ai.Answer
import app.recall.pods.ai.Source
import app.recall.pods.data.nextId
import app.recall.pods.data.sameEpisode
import app.recall.pods.model.Episode
import app.recall.pods.ui.answerCitesShow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodeIdentityTest {
    @Test fun idsFreedByAnUnsubscribeAreNeverHandedOutAgain() {
        // River Journal had episodes 1..3 and was deleted, so the table is empty again.
        // Plain SQLite would give the next episode id 1; the counter remembers 3.
        assertEquals(4L, nextId(lastIssued = 3, maxPresent = 0))
        // Rows inserted some other way still can't be overtaken.
        assertEquals(10L, nextId(lastIssued = 3, maxPresent = 9))
        // A fresh install starts at 1.
        assertEquals(1L, nextId(lastIssued = 0, maxPresent = 0))
    }

    @Test fun aSourceOnlyPlaysWhileItsEpisodeIsStillTheSameRow() {
        val cited = episode(id = 1, showId = 1, guid = "river-1")
        assertTrue(sameEpisode(cited, cited.copy(positionMs = 12_000, filePath = "/x/1.mp3")))
        assertFalse("deleted", sameEpisode(cited, null))
        assertFalse("another show took the row", sameEpisode(cited, episode(id = 1, showId = 2, guid = "space-1")))
        assertFalse("another feed item", sameEpisode(cited, cited.copy(guid = "river-2")))
    }

    @Test fun anAnswerIsDroppedOnlyWhenItQuotesTheRemovedShow() {
        val answer = Answer("Rain [1] and the moon [2].", listOf(
            Source(1, episode(id = 1, showId = 1, guid = "river-1"), 12.0, "rainfall"),
            Source(2, episode(id = 5, showId = 2, guid = "space-1"), 0.0, "landing"),
        ))
        assertTrue(answerCitesShow(answer, 1))
        assertTrue(answerCitesShow(answer, 2))
        assertFalse(answerCitesShow(answer, 3))
        assertFalse(answerCitesShow(null, 1))
        assertFalse("the app's own nothing-found message", answerCitesShow(Answer("Nothing found.", emptyList()), 1))
    }

    private fun episode(id: Long, showId: Long, guid: String) = Episode(
        id = id, showId = showId, guid = guid, title = "Test", pubTs = 0, audioUrl = "https://example.com/a.mp3",
        durationS = 90, description = "", artUrl = null, filePath = null, played = false, playedAt = null,
        kept = false, positionMs = 0, transcriptUrl = null, hasTranscript = false, summary = null,
    )
}
