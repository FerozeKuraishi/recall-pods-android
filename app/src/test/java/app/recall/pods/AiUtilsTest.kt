package app.recall.pods

import app.recall.pods.ai.Ask
import app.recall.pods.ai.LocalHttpBackend
import app.recall.pods.ai.ModelCatalog
import app.recall.pods.ai.Summarizer
import app.recall.pods.ai.cleanModelOutput
import app.recall.pods.feed.DownloadRejected
import app.recall.pods.feed.Net
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.file.Files
import kotlin.concurrent.thread

class AiUtilsTest {
    @Test fun cleansClosedAndStreamingThinkingBlocks() {
        assertEquals("Final answer.", cleanModelOutput("<think>step 1\nstep 2</think>\nFinal answer."))
        assertEquals("Final answer.", cleanModelOutput("<thought>hmm</thought> Final answer."))
        assertEquals("Prefix", cleanModelOutput("Prefix <think>still thinking..."))
        assertEquals("", cleanModelOutput("<think>not finished yet"))
        assertEquals("Clean text", cleanModelOutput("stale</think> Clean text"))
    }

    @Test fun parsesHttpContentRangeAndSha256() {
        assertEquals(2600000000L, Net.parseTotalFromContentRange("bytes 1000-2599999999/2600000000"))
        assertNull(Net.parseTotalFromContentRange("bytes 0-10/*"))
        assertNull(Net.parseTotalFromContentRange(null))

        val tmp = File.createTempFile("recall-sha", ".txt")
        try {
            tmp.writeText("abc")
            assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Net.sha256Hex(tmp))
        } finally {
            tmp.delete()
        }
    }

    @Test fun parsesOpenAiSseAndNonStreamingJson() {
        val delta = """{"choices":[{"delta":{"content":"Hello "}}]}"""
        val full = """{"choices":[{"message":{"content":"World"}}]}"""
        assertEquals("Hello ", LocalHttpBackend.parseSseDelta(delta))
        assertEquals("World", LocalHttpBackend.parseNonStreamingContent(full))
    }

    @Test fun streamIsCompleteOnlyAfterAnEndSignal() {
        fun read(vararg lines: String): Pair<String, Boolean> {
            val reader = LocalHttpBackend.SseReader()
            val text = StringBuilder()
            for (line in lines) {
                text.append(reader.read(line))
                if (reader.finished) break
            }
            return text.toString() to reader.finished
        }
        val part = """data: {"choices":[{"delta":{"content":"Part"},"finish_reason":null}]}"""
        val stop = """data: {"choices":[{"delta":{},"finish_reason":"stop"}]}"""
        val lastWithStop = """data: {"choices":[{"delta":{"content":" end"},"finish_reason":"stop"}]}"""
        // The connection closed mid-answer: no [DONE] and no finish_reason.
        assertEquals("Part" to false, read(part))
        assertEquals("Part" to true, read(part, "data: [DONE]"))
        assertEquals("Part" to true, read(part, stop))
        assertEquals("Part end" to true, read(part, lastWithStop))
        assertEquals("" to false, read(": keep-alive", ""))
        // Nothing after the end signal is used.
        assertEquals("Part" to true, read(part, "data: [DONE]", part))
    }

    @Test fun onlyNonBlankSummariesAreSaved() {
        assertEquals("A summary.", Summarizer.summaryToSave("  A summary.\n"))
        assertNull(Summarizer.summaryToSave(""))
        assertNull(Summarizer.summaryToSave(" \n "))
    }

    @Test fun parsesOllamaTagsAndFiltersEmbeddingModels() {
        val tags = """{"models":[{"name":"granite4.2:8b"},{"name":"nomic-embed-text:latest"},{"name":"granite-embedding:30m"},{"name":"gemma4:26b"}]}"""
        assertEquals(listOf("granite4.2:8b", "gemma4:26b"), LocalHttpBackend.parseOllamaTags(tags))

        val oai = """{"data":[{"id":"granite4.2:3b"},{"id":"qwen3-embedding:0.6b"}]}"""
        assertEquals(listOf("granite4.2:3b"), LocalHttpBackend.parseOpenAiModels(oai))
    }

    @Test fun everyDownloadIsPinnedAndHasAChecksum() {
        val downloads = ModelCatalog.builtIn.filter { it.downloadUrl != null }
        assertTrue(downloads.isNotEmpty())
        for (spec in downloads) {
            assertTrue(spec.id, Regex("[0-9a-f]{64}").matches(spec.sha256.orEmpty()))
            // A branch name such as "main" can change under a fixed checksum.
            assertTrue(spec.id, Regex("https://.+/resolve/[0-9a-f]{40}/.+").matches(spec.downloadUrl!!))
        }
    }

    @Test fun downloadKeepsOnlyAFileThatMatchesItsChecksum() {
        val dir = Files.createTempDirectory("recall-download").toFile()
        ServerSocket(0, 5, InetAddress.getLoopbackAddress()).use { server ->
            thread(isDaemon = true) {
                runCatching {
                    while (true) server.accept().use { socket ->
                        val request = socket.getInputStream().bufferedReader()
                        while (!request.readLine().isNullOrEmpty()) { /* skip the headers */ }
                        socket.getOutputStream().apply {
                            write("HTTP/1.1 200 OK\r\nContent-Length: 3\r\nConnection: close\r\n\r\nabc".toByteArray())
                            flush()
                        }
                    }
                }
            }
            try {
                val url = "http://127.0.0.1:${server.localPort}/model"
                val good = File(dir, "good")
                Net.download(url, good, expectedSha256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
                assertEquals("abc", good.readText())

                val bad = File(dir, "bad")
                val error = assertThrows(DownloadRejected::class.java) { Net.download(url, bad, expectedSha256 = "0".repeat(64)) }
                assertTrue(error.message!!.contains("Checksum mismatch"))
                assertFalse(bad.exists())
                assertFalse(File(bad.path + ".part").exists())
            } finally {
                dir.deleteRecursively()
            }
        }
    }

    @Test fun catalogAndPromptBudgetsAreConsistent() {
        assertEquals(ModelCatalog.builtIn.size, ModelCatalog.builtIn.map { it.id }.distinct().size)
        assertTrue(Summarizer.windowCharsForContext(2048) < Summarizer.windowCharsForContext(8192))
        assertTrue(Ask.excerptCharsForContext(2048) < Ask.excerptCharsForContext(8192))
    }

    /** KAI found (contextTokens - 768) * 2 wrapping around for huge context sizes. */
    @Test fun summaryWindowNeverOverflows() {
        fun reference(t: Int) = ((t.toLong() - 768).coerceAtLeast(1024) * 2).coerceIn(2400, 7500).toInt()
        assertEquals(7500, Summarizer.windowCharsForContext(1073742755)) // the verifier's counterexample
        assertEquals(7500, Summarizer.windowCharsForContext(Int.MAX_VALUE))
        assertEquals(2400, Summarizer.windowCharsForContext(Int.MIN_VALUE))
        for (t in (-5_000..20_000) + listOf(1967, 1968, 1969, 4517, 4518, 4519, 32_768, 131_072, 1_048_576)) {
            assertEquals("contextTokens=$t", reference(t), Summarizer.windowCharsForContext(t))
        }
    }

    @Test fun aDownloadTokenIsOnlySentOverHttps() {
        assertEquals("Bearer hf_x", Net.bearerHeader("https://huggingface.co/m/resolve/main/a.task", " hf_x "))
        assertNull(Net.bearerHeader("http://huggingface.co/m/resolve/main/a.task", "hf_x"))
        assertNull(Net.bearerHeader("http://127.0.0.1:8080/a.task", "hf_x"))
        assertNull(Net.bearerHeader("https://huggingface.co/a.task", " "))
        val dir = Files.createTempDirectory("recall-token").toFile()
        ServerSocket(0, 5, InetAddress.getLoopbackAddress()).use { server ->
            var auth: String? = "not read"
            thread(isDaemon = true) {
                runCatching {
                    server.accept().use { socket ->
                        val lines = socket.getInputStream().bufferedReader().let { r -> generateSequence { r.readLine()?.takeIf { it.isNotEmpty() } }.toList() }
                        auth = lines.firstOrNull { it.startsWith("Authorization:", true) }
                        socket.getOutputStream().apply { write("HTTP/1.1 200 OK\r\nContent-Length: 3\r\nConnection: close\r\n\r\nabc".toByteArray()); flush() }
                    }
                }
            }
            try {
                Net.download("http://127.0.0.1:${server.localPort}/model", File(dir, "m"), bearerToken = "hf_dummy")
                assertNull("the token went over plain http", auth)
            } finally { dir.deleteRecursively() }
        }
    }
}
