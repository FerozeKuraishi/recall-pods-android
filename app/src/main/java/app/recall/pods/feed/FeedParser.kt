package app.recall.pods.feed

import app.recall.pods.model.ParsedEpisode
import app.recall.pods.model.ParsedFeed
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Locale
import javax.xml.parsers.SAXParserFactory

/** Parses a podcast RSS feed. Pure JVM (SAX), so it runs in unit tests. */
object FeedParser {
    fun parse(xml: String): ParsedFeed {
        val handler = Handler()
        val parser = SAXParserFactory.newInstance().newSAXParser()
        parser.parse(InputSource(StringReader(xml.trimStart('\uFEFF', ' ', '\n', '\r', '\t'))), handler)
        if (handler.channelTitle.isBlank() && handler.items.isEmpty()) {
            throw IllegalArgumentException("Not a podcast feed")
        }
        return ParsedFeed(handler.channelTitle.trim(), handler.channelAuthor.trim(), handler.artUrl, handler.items)
    }

    private class Handler : DefaultHandler() {
        var channelTitle = ""
        var channelAuthor = ""
        val artUrl: String? get() = itunesArt ?: logoArt
        private var itunesArt: String? = null
        private var logoArt: String? = null
        val items = mutableListOf<ParsedEpisode>()

        private val text = StringBuilder()
        private var inItem = false
        private var inChannelImage = false
        private var guid = ""; private var title = ""; private var pub = ""
        private var audio = ""; private var duration = ""; private var desc = ""
        private var content = ""; private var art: String? = null; private var transcript: String? = null

        override fun startElement(uri: String?, local: String?, q: String, a: Attributes) {
            text.setLength(0)
            when (q) {
                "item" -> {
                    inItem = true
                    guid = ""; title = ""; pub = ""; audio = ""; duration = ""
                    desc = ""; content = ""; art = null; transcript = null
                }
                "image" -> if (!inItem) inChannelImage = true
                "itunes:image" -> {
                    val href = a.getValue("href")
                    if (inItem) art = href else if (itunesArt == null) itunesArt = href
                }
                "enclosure" -> if (inItem) {
                    val type = a.getValue("type") ?: ""
                    val url = a.getValue("url") ?: ""
                    if (url.isNotBlank() && (type.isBlank() || type.startsWith("audio") || audio.isBlank())) audio = url
                }
                "podcast:transcript" -> if (inItem && transcript == null) transcript = a.getValue("url")
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            text.append(ch, start, length)
        }

        override fun endElement(uri: String?, local: String?, q: String) {
            val value = text.toString().trim()
            if (inItem) {
                when (q) {
                    "title" -> title = value
                    "guid" -> guid = value
                    "pubDate" -> pub = value
                    "itunes:duration" -> duration = value
                    "description" -> desc = value
                    "content:encoded" -> content = value
                    "item" -> {
                        inItem = false
                        if (audio.isNotBlank()) {
                            items += ParsedEpisode(
                                guid = guid.ifBlank { audio },
                                title = title.ifBlank { "Untitled" },
                                pubTs = parseDate(pub),
                                audioUrl = audio,
                                durationS = parseDuration(duration),
                                description = stripHtml(content.ifBlank { desc }),
                                artUrl = art,
                                transcriptUrl = transcript,
                            )
                        }
                    }
                }
            } else {
                when (q) {
                    "title" -> if (!inChannelImage && channelTitle.isBlank()) channelTitle = value
                    "itunes:author" -> if (channelAuthor.isBlank()) channelAuthor = value
                    "url" -> if (inChannelImage && logoArt == null) logoArt = value
                    "image" -> inChannelImage = false
                }
            }
            text.setLength(0)
        }
    }

    private val datePatterns = listOf(
        "EEE, dd MMM yyyy HH:mm:ss Z", "EEE, dd MMM yyyy HH:mm:ss zzz", "EEE, d MMM yyyy HH:mm:ss Z",
        "dd MMM yyyy HH:mm:ss Z", "EEE, dd MMM yyyy HH:mm Z", "yyyy-MM-dd'T'HH:mm:ssZ", "yyyy-MM-dd'T'HH:mm:ss'Z'",
    )

    fun parseDate(raw: String): Long {
        val s = raw.trim()
        if (s.isEmpty()) return 0L
        for (p in datePatterns) {
            try {
                val f = SimpleDateFormat(p, Locale.US)
                f.isLenient = true
                f.parse(s)?.time?.let { return it }
            } catch (_: Exception) { }
        }
        return 0L
    }

    fun parseDuration(raw: String): Int {
        val s = raw.trim()
        if (s.isEmpty()) return 0
        val parts = s.split(":").map { it.toDoubleOrNull() ?: return 0 }
        return when (parts.size) {
            1 -> parts[0].toInt()
            2 -> (parts[0] * 60 + parts[1]).toInt()
            3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]).toInt()
            else -> 0
        }
    }

    fun stripHtml(html: String): String =
        html.replace(Regex("(?i)<br\\s*/?>|</p>|</li>"), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
}
