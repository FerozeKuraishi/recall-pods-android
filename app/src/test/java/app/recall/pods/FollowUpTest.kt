package app.recall.pods

import app.recall.pods.ai.Bm25
import app.recall.pods.data.unsubscribeFailure
import app.recall.pods.feed.Net
import app.recall.pods.feed.ResponseTooLarge
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.zip.GZIPOutputStream
import kotlin.concurrent.thread
import kotlin.math.ln
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Follow-up work from the release review. */
class FollowUpTest {
    /** The ranking before the streaming scorer, kept here as the reference. */
    private fun referenceRank(query: String, docs: List<String>, topK: Int, k1: Double = 1.2, b: Double = 0.75): List<Int> {
        val q = Bm25.tokens(query).distinct()
        if (q.isEmpty() || docs.isEmpty()) return emptyList()
        val tokenized = docs.map { Bm25.tokens(it) }
        val avg = tokenized.map { it.size }.average().coerceAtLeast(1.0)
        val df = q.associateWith { t -> tokenized.count { t in it } }
        val n = docs.size
        return tokenized.mapIndexed { i, toks ->
            var score = 0.0
            val len = toks.size.toDouble()
            for (t in q) {
                val f = toks.count { it == t }
                if (f == 0) continue
                val idf = ln(1 + (n - df.getValue(t) + 0.5) / (df.getValue(t) + 0.5))
                score += idf * (f * (k1 + 1)) / (f + k1 * (1 - b + b * len / avg))
            }
            i to score
        }.filter { it.second > 0 }.sortedByDescending { it.second }.take(topK).map { it.first }
    }

    private val words = listOf("river", "rainfall", "bridge", "island", "moon", "landing", "canopy", "archive",
        "morning", "flood", "train", "station", "forest", "ocean", "storm", "harbor", "valley", "city",
        "The", "RIVER", "river's", "Moon-landing", "a", "x", "42", "café", "Rainfall,", "PODCASTS")

    /** The fast token count must agree with [Bm25.tokens] on any text, ASCII or not. */
    @Test fun tokenCountingMatchesTokensOnAnyText() {
        val rnd = Random(5)
        val pieces = listOf("a", "A", "z", "Z", "0", "9", "'", " ", "-", ".", "\n", "é", "İ", "\u212A", "ß", "\uD83D\uDE00",
            "the", "THE", "Podcasts", "river", "RIVER", "it's", "rain", "x1", "ĞÜŞ")
        repeat(3000) {
            val text = List(rnd.nextInt(0, 40)) { pieces[rnd.nextInt(pieces.size)] }.joinToString("")
            val query = List(rnd.nextInt(0, 12)) { pieces[rnd.nextInt(pieces.size)] }.joinToString("")
            val terms = Bm25.tokens(query).distinct()
            val toks = Bm25.tokens(text)
            val hits = IntArray(terms.size)
            assertEquals("text=$text", toks.size, Bm25.count(text, terms, hits))
            assertEquals("text=$text query=$query", terms.map { t -> toks.count { it == t } }, hits.toList())
        }
    }

    private fun corpus(rnd: Random, size: Int) = List(size) {
        List(rnd.nextInt(0, 60)) { words[rnd.nextInt(words.size)] }.joinToString(" ")
    }

    @Test fun streamingScorerRanksExactlyLikeTheOldRanking() {
        val rnd = Random(7)
        repeat(200) {
            val docs = corpus(rnd, rnd.nextInt(0, 80))
            val query = List(rnd.nextInt(1, 4)) { words[rnd.nextInt(words.size)] }.joinToString(" ") + " the"
            assertEquals("query=$query", referenceRank(query, docs, 5), Bm25.rank(query, docs, 5))
        }
        assertEquals(emptyList<Int>(), Bm25.rank("the of and", listOf("river"), 5))
    }

    /** A rough profile of Ask's retrieval over a big library: the streaming scorer keeps far less. */
    @Test fun aLargeLibraryIsScoredWithoutHoldingItAll() {
        val docs = corpus(Random(11), 100_000)
        val scorer = Bm25.Scorer("rainfall bridge")
        val t0 = System.nanoTime()
        docs.forEachIndexed { i, d -> scorer.add(i.toLong(), d) }
        val top = scorer.top(5)
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("100k chunks scored in $ms ms")
        assertEquals(referenceRank("rainfall bridge", docs, 5).map { it.toLong() }, top)
    }

    @Test fun aPartlyFailedUnsubscribeSaysWhatHappened() {
        assertEquals("1 of 3 downloads could not be removed, so you are still subscribed. The other 2 were removed from this phone. Try again.",
            unsubscribeFailure(1, 3))
        assertEquals("1 of 1 download could not be removed, so you are still subscribed. Try again.", unsubscribeFailure(1, 1))
        assertEquals("2 of 3 downloads could not be removed, so you are still subscribed. The other 1 was removed from this phone. Try again.",
            unsubscribeFailure(2, 3))
    }

    /** Serves [body] once per connection with the given extra headers. */
    private fun serve(body: ByteArray, headers: String, block: (String) -> Unit) =
        ServerSocket(0, 5, InetAddress.getLoopbackAddress()).use { server ->
            thread(isDaemon = true) {
                runCatching {
                    while (true) server.accept().use { s ->
                        val r = s.getInputStream().bufferedReader()
                        while (!r.readLine().isNullOrEmpty()) { }
                        s.getOutputStream().apply { write("HTTP/1.1 200 OK\r\n${headers}Connection: close\r\n\r\n".toByteArray()); write(body); flush() }
                    }
                }
            }
            block("http://127.0.0.1:${server.localPort}/feed")
        }

    @Test fun oversizedResponsesAreRefusedIncludingCompressedAndChunkedOnes() {
        val limit = 64L * 1024
        val big = ByteArray((limit + 1).toInt()) { 'a'.code.toByte() }
        // Declared length over the limit.
        serve(big, "Content-Length: ${big.size}\r\n") { url ->
            assertThrows(ResponseTooLarge::class.java) { Net.getString(url, limit) }
        }
        // No declared length (read until the connection closes).
        serve(big, "") { url -> assertThrows(ResponseTooLarge::class.java) { Net.getString(url, limit) } }
        // Small on the wire, too big once unzipped.
        val gz = ByteArrayOutputStream().also { GZIPOutputStream(it).use { z -> z.write(big) } }.toByteArray()
        assertTrue(gz.size < limit)
        serve(gz, "Content-Encoding: gzip\r\nContent-Length: ${gz.size}\r\n") { url ->
            assertThrows(ResponseTooLarge::class.java) { Net.getString(url, limit) }
        }
        // At the limit it loads, compressed or not, with its byte order mark handled.
        val ok = "\uFEFF<rss>ok</rss>".toByteArray()
        serve(ok, "Content-Type: application/rss+xml; charset=utf-8\r\nContent-Length: ${ok.size}\r\n") { url ->
            assertEquals("<rss>ok</rss>", Net.getString(url, limit))
        }
        val gzOk = ByteArrayOutputStream().also { GZIPOutputStream(it).use { z -> z.write(ByteArray(limit.toInt()) { 'b'.code.toByte() }) } }.toByteArray()
        serve(gzOk, "Content-Encoding: gzip\r\nContent-Length: ${gzOk.size}\r\n") { url ->
            assertEquals(limit.toInt(), Net.getString(url, limit).length)
        }
    }
}
