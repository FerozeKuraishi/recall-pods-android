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
}
