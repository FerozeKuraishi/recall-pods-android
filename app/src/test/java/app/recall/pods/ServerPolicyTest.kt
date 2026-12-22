package app.recall.pods

import app.recall.pods.ai.AiSession
import app.recall.pods.ai.AiSettings
import app.recall.pods.ai.AiSettingsChanged
import app.recall.pods.ai.CompletionRequest
import app.recall.pods.ai.LocalHttpBackend
import app.recall.pods.ai.ServerBlocked
import app.recall.pods.ai.ServerCheck
import app.recall.pods.ai.ServerPolicy
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.util.Collections
import kotlin.concurrent.thread

class ServerPolicyTest {
    private fun allowed(url: String) = ServerPolicy.check(url) as? ServerCheck.Allowed
    private fun blocked(url: String) = (ServerPolicy.check(url) as? ServerCheck.Blocked)?.reason

    @Test fun plainHttpOnlyForThisPhoneAndTheHomeNetwork() {
        for (url in listOf("http://127.0.0.1:11434", "http://localhost:1234", "http://[::1]:8080", "http://192.168.1.20:11434",
            "http://10.0.0.5", "http://172.20.1.1:8000", "http://169.254.3.4", "http://desktop.local:11434",
            "http://nas.home.arpa", "http://[fd12:3456::1]:11434", "http://[fe80::1]")) {
            assertTrue(url, allowed(url) != null)
        }
        for (url in listOf("http://example.com:11434", "http://8.8.8.8", "http://172.32.0.1", "http://192.169.1.1",
            "http://11.0.0.1", "http://[2001:db8::1]", "http://localhost.example.com", "http://127.0.0.1.example.com")) {
            assertEquals(url, ServerPolicy.NEEDS_HTTPS, blocked(url))
        }
        assertTrue(allowed("https://models.example.com/v1/") != null)
    }

    @Test fun rejectsInvalidAddressesAndEmbeddedCredentials() {
        for (url in listOf("", "   ", "ftp://host", "192.168.1.20:11434", "http://", "https://exa mple.com",
            "https://user:pass@example.com", "https://token@example.com", "https://example.com/?key=1",
            "https://example.com/#x", "https://example.com:99999")) {
            assertTrue("'$url'", blocked(url) != null)
        }
        assertTrue(blocked("https://user:pass@example.com")!!.contains("API key field"))
    }

    @Test fun originUsesTheEffectivePort() {
        assertEquals("https://example.com:443", allowed("https://Example.com")!!.origin.toString())
        assertEquals(ServerPolicy.originOf("https://example.com"), ServerPolicy.originOf("https://example.com:443/"))
        assertEquals(ServerPolicy.originOf("http://192.168.1.20"), ServerPolicy.originOf("http://192.168.1.20:80"))
        assertTrue(ServerPolicy.originOf("https://example.com") != ServerPolicy.originOf("https://example.com:8443"))
        assertTrue(ServerPolicy.originOf("https://example.com") != ServerPolicy.originOf("http://example.com"))
        assertEquals("", ServerPolicy.originOf("http://example.com"))
        assertEquals("https://example.com/ollama", allowed("https://example.com:443/ollama/")!!.baseUrl)
    }

    @Test fun aKeyOnlyGoesToTheOriginItWasEnteredFor() {
        val a = ServerPolicy.originOf("https://a.example.com")
        assertEquals("k", ServerPolicy.target("https://a.example.com/v1", "k", a).apiKey)
        assertEquals("k", ServerPolicy.target("https://a.example.com:443", "k", a).apiKey)
        for (other in listOf("https://b.example.com", "https://a.example.com:8443", "https://a.example.com.evil.test")) {
            assertEquals(ServerPolicy.KEY_OTHER_ADDRESS, assertThrows(ServerBlocked::class.java) { ServerPolicy.target(other, "k", a) }.message)
        }
        // A key saved before keys were tied to an address must be entered again.
        assertEquals(ServerPolicy.KEY_REENTER, assertThrows(ServerBlocked::class.java) { ServerPolicy.target("https://a.example.com", "k", "") }.message)
        // Over plain http a key may only go to this phone.
        val lan = ServerPolicy.originOf("http://192.168.1.20:11434")
        assertEquals(ServerPolicy.KEY_NEEDS_HTTPS, assertThrows(ServerBlocked::class.java) { ServerPolicy.target("http://192.168.1.20:11434", "k", lan) }.message)
        val loop = ServerPolicy.originOf("http://127.0.0.1:11434")
        assertEquals("k", ServerPolicy.target("http://127.0.0.1:11434", "k", loop).apiKey)
        // No key: nothing to check beyond the address.
        assertNull(ServerPolicy.target("http://192.168.1.20:11434", "", "").apiKey)
        assertNull(ServerPolicy.problem("http://192.168.1.20:11434", " ", "anything"))
    }

    /** A tiny HTTP server on this computer that records every request it gets. */
    private class Recorder(private val respond: (path: String) -> String) : AutoCloseable {
        val seen: MutableList<String> = Collections.synchronizedList(mutableListOf())
        private val socket = ServerSocket(0, 10, InetAddress.getLoopbackAddress())
        val base = "http://127.0.0.1:${socket.localPort}"
        val origin = ServerPolicy.originOf(base)

        init {
            thread(isDaemon = true) {
                runCatching {
                    while (true) socket.accept().use { s ->
                        val reader = s.getInputStream().bufferedReader()
                        val first = reader.readLine().orEmpty()
                        var auth = ""
                        var length = 0
                        while (true) {
                            val line = reader.readLine()
                            if (line.isNullOrEmpty()) break
                            if (line.startsWith("Authorization:", true)) auth = line.substringAfter(':').trim()
                            if (line.startsWith("Content-Length:", true)) length = line.substringAfter(':').trim().toInt()
                        }
                        val body = CharArray(length).also { var n = 0; while (n < length) { val r = reader.read(it, n, length - n); if (r < 0) break; n += r } }
                        seen += "$first auth=$auth body=${String(body).take(40)}"
                        s.getOutputStream().apply { write(respond(first.split(' ').getOrElse(1) { "" }).toByteArray()); flush() }
                    }
                }
            }
        }

        override fun close() = socket.close()
    }

    private fun ok(type: String, body: String) =
        "HTTP/1.1 200 OK\r\nContent-Type: $type\r\nContent-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n$body"
    private val tags = ok("application/json", """{"models":[{"name":"fixture"}]}""")
    private fun sse(text: String) = ok("text/event-stream",
        "data: {\"choices\":[{\"delta\":{\"content\":\"$text\"},\"finish_reason\":\"stop\"}]}\n\ndata: [DONE]\n\n")
    private fun redirectTo(target: String) = { path: String ->
        "HTTP/1.1 307 Temporary Redirect\r\nLocation: $target$path\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
    }

    @Test fun aKeyForServerANeverReachesServerB() = runBlocking {
        Recorder { tags }.use { a ->
            Recorder { tags }.use { b ->
                // Keyless loopback works.
                assertEquals(listOf("fixture"), LocalHttpBackend.fetchModels(a.base, "", ""))
                // The key was typed for A; the address now says B (another port on the same host).
                assertThrows(ServerBlocked::class.java) { runBlocking { LocalHttpBackend.fetchModels(b.base, "secret-a", a.origin) } }
                val backend = LocalHttpBackend({ AiSettings(localBaseUrl = b.base, localModelName = "m", localApiKey = "secret-a", localApiKeyOrigin = a.origin) })
                assertThrows(ServerBlocked::class.java) { runBlocking { backend.streamComplete(CompletionRequest("s", "episode text")).toList() } }
                assertTrue(b.seen.toString(), b.seen.isEmpty())
                // With the key entered for B, it goes to B.
                assertEquals(listOf("fixture"), LocalHttpBackend.fetchModels(b.base, "secret-b", b.origin))
                assertTrue(b.seen.single().contains("auth=Bearer secret-b"))
            }
        }
    }

    @Test fun redirectsAreNotFollowedWithKeysOrPrompts() = runBlocking {
        Recorder { tags }.use { b ->
            Recorder(redirectTo(b.base)).use { a ->
                assertThrows(Exception::class.java) { runBlocking { LocalHttpBackend.fetchModels(a.base, "secret-a", a.origin) } }
                val backend = LocalHttpBackend({ AiSettings(localBaseUrl = a.base, localModelName = "m", localApiKey = "secret-a", localApiKeyOrigin = a.origin) })
                val error = assertThrows(Exception::class.java) { runBlocking { backend.streamComplete(CompletionRequest("s", "episode text")).toList() } }
                assertTrue(error.message!!.contains("307"))
                assertTrue(error.message!!, !error.message!!.contains("secret-a"))
                assertTrue(a.seen.isNotEmpty())
                assertTrue(b.seen.toString(), b.seen.isEmpty())
            }
        }
    }

    @Test fun aJobStopsWhenTheProviderChangesAndBGetsNothing() = runBlocking {
        Recorder { sse("part") }.use { a ->
            Recorder { sse("part") }.use { b ->
                var settings = AiSettings(localBaseUrl = a.base, localModelName = "m")
                var generation = 0
                val live = LocalHttpBackend({ settings })
                val session = AiSession(live.pinned(), stillCurrent = { generation == 0 })
                assertEquals("part", session.complete("s", "chunk 1"))
                // The user switches to server B between two parts of one summary.
                settings = settings.copy(localBaseUrl = b.base); generation++
                assertThrows(AiSettingsChanged::class.java) { runBlocking { session.complete("s", "chunk 2") } }
                assertThrows(AiSettingsChanged::class.java) { runBlocking { session.streamComplete(CompletionRequest("s", "merge")).toList() } }
                assertEquals(1, a.seen.size)
                assertTrue(b.seen.toString(), b.seen.isEmpty())
            }
        }
    }

    @Test fun aPinnedBackendKeepsItsDestination() = runBlocking {
        Recorder { sse("a") }.use { a ->
            Recorder { sse("b") }.use { b ->
                var settings = AiSettings(localBaseUrl = a.base, localModelName = "m")
                val pinned = LocalHttpBackend({ settings }).pinned()
                settings = settings.copy(localBaseUrl = b.base)
                assertEquals(listOf("a"), pinned.streamComplete(CompletionRequest("s", "p")).toList())
                assertTrue(b.seen.isEmpty())
            }
        }
    }
}
