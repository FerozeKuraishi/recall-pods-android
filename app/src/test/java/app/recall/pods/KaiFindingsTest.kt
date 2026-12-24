package app.recall.pods

import app.recall.pods.feed.FeedParser
import app.recall.pods.feed.Transcripts
import app.recall.pods.play.mayLoadMedia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regressions for the KAI verifier report on recall-mobile. */
class KaiFindingsTest {
    @Test fun onlyThisAppMayLoadAudioIntoThePlayer() {
        assertTrue(mayLoadMedia("app.recall.pods", "app.recall.pods"))
        assertTrue(mayLoadMedia("app.recall.pods.debug", "app.recall.pods.debug"))
        // Another app, or the release app talking to the debug build, can still pause or seek, but not load items.
        assertFalse(mayLoadMedia("com.example.other", "app.recall.pods"))
        assertFalse(mayLoadMedia("app.recall.pods", "app.recall.pods.debug"))
        assertFalse(mayLoadMedia("", "app.recall.pods"))
    }

    @Test fun unreadableDatesAndCuesAreSkippedWithoutAssertions() {
        assertEquals(0L, FeedParser.parseDate("not a date"))
        assertTrue(FeedParser.parseDate("Wed, 14 Jan 2026 00:00:00 GMT") > 0L)
        val vtt = "WEBVTT\n\n00:00:01.000 --> 00:00:03.000\nHello\n\nNOTE no cue here\n\n00:00:04.000 --> 00:00:05.000\nWorld"
        assertEquals(listOf("Hello", "World"), Transcripts.parse(vtt).map { it.text })
    }
}
