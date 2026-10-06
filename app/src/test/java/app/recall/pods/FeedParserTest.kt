package app.recall.pods

import app.recall.pods.feed.FeedParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedParserTest {
    private val xml = """<?xml version="1.0" encoding="UTF-8"?>
<rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd"
     xmlns:content="http://purl.org/rss/1.0/modules/content/" xmlns:podcast="https://podcastindex.org/namespace/1.0">
 <channel>
  <title>Test Show</title>
  <itunes:author>Some Author</itunes:author>
  <image><url>https://x/logo.png</url><title>Image Title Must Be Ignored</title></image>
  <itunes:image href="https://x/art.jpg"/>
  <item>
    <title>Ep 2</title><guid>g2</guid><pubDate>Tue, 02 Sep 2026 10:00:00 +0000</pubDate>
    <itunes:duration>1:02:03</itunes:duration>
    <enclosure url="https://x/2.mp3" type="audio/mpeg" length="1"/>
    <description><![CDATA[<p>Notes &amp; links</p>]]></description>
    <podcast:transcript url="https://x/2.vtt" type="text/vtt"/>
  </item>
  <item>
    <title>Ep 1</title><pubDate>Mon, 01 Sep 2026 10:00:00 GMT</pubDate>
    <itunes:duration>45:10</itunes:duration>
    <enclosure url="https://x/1.mp3" type="audio/mpeg"/>
    <itunes:image href="https://x/ep1.jpg"/>
  </item>
  <item><title>No audio</title></item>
 </channel>
</rss>"""

    @Test fun parsesChannelAndItems() {
        val f = FeedParser.parse(xml)
        assertEquals("Test Show", f.title)
        assertEquals("Some Author", f.author)
        assertEquals("https://x/art.jpg", f.artUrl)
        assertEquals(2, f.episodes.size)
        val e = f.episodes[0]
        assertEquals("Ep 2", e.title); assertEquals("g2", e.guid); assertEquals("https://x/2.mp3", e.audioUrl)
        assertEquals(3723, e.durationS); assertEquals("Notes & links", e.description)
        assertEquals("https://x/2.vtt", e.transcriptUrl)
        assertTrue(e.pubTs > f.episodes[1].pubTs)
    }

    @Test fun guidFallsBackToAudioUrlAndItemArtIsKept() {
        val e = FeedParser.parse(xml).episodes[1]
        assertEquals("https://x/1.mp3", e.guid)
        assertEquals("https://x/ep1.jpg", e.artUrl)
        assertNull(e.transcriptUrl)
        assertEquals(2710, e.durationS)
    }

    @Test fun channelImageUrlUsedWhenNoItunesImage() {
        val f = FeedParser.parse("<rss><channel><title>T</title><image><url>https://x/l.png</url></image>" +
            "<item><title>a</title><enclosure url=\"https://x/a.mp3\"/></item></channel></rss>")
        assertEquals("https://x/l.png", f.artUrl)
        assertEquals("T", f.title)
    }

    @Test(expected = Exception::class) fun rejectsNonFeeds() {
        FeedParser.parse("<html><body>hello</body></html>")
    }

    @Test fun durationForms() {
        assertEquals(90, FeedParser.parseDuration("90")); assertEquals(125, FeedParser.parseDuration("2:05"))
        assertEquals(0, FeedParser.parseDuration("n/a"))
    }
}
