package app.recall.pods

import app.recall.pods.ai.Bm25
import app.recall.pods.feed.Transcripts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptsTest {
    @Test fun parsesVttWithTagsAndHours() {
        val vtt = "WEBVTT\n\n00:00:01.500 --> 00:00:04.000\nHello <v Ben>world</v>\n\n1:02:03.000 --> 1:02:05.250\nLater line\n"
        val s = Transcripts.parse(vtt)
        assertEquals(2, s.size)
        assertEquals(1.5, s[0].startS, 0.001); assertEquals("Hello world", s[0].text)
        assertEquals(3723.0, s[1].startS, 0.001)
    }

    @Test fun parsesSrtWithIndexLines() {
        val srt = "1\n00:00:00,000 --> 00:00:02,000\nFirst\n\n2\n00:00:02,000 --> 00:00:05,000\nSecond\nline\n"
        val s = Transcripts.parse(srt)
        assertEquals(listOf("First", "Second line"), s.map { it.text })
    }

    @Test fun plainTextBecomesOneSegment() {
        assertEquals(1, Transcripts.parse("just words").size)
        assertEquals(0, Transcripts.parse("  ").size)
    }

    @Test fun chunksKeepStartTimeAndSplitLongText() {
        val segs = (0 until 10).map { app.recall.pods.model.Segment(it * 10.0, it * 10.0 + 9, "x".repeat(300)) }
        val chunks = Transcripts.chunk(segs, 1000)
        assertTrue(chunks.size >= 3)
        assertEquals(0.0, chunks[0].first, 0.001)
        assertTrue(chunks.all { it.second.length <= 1000 })
        val plain = Transcripts.chunk(listOf(app.recall.pods.model.Segment(0.0, 0.0, "y".repeat(2500))), 1000)
        assertEquals(3, plain.size)
    }

    @Test fun bm25RanksTheRelevantChunkFirst() {
        val docs = listOf(
            "We talked about cooking pasta and sauces all afternoon",
            "Grid batteries store renewable energy from wind and solar for later use",
            "The football match ended in a draw",
        )
        assertEquals(1, Bm25.rank("How is renewable energy stored?", docs).first())
        assertTrue(Bm25.rank("zebra", docs).isEmpty())
    }
}
