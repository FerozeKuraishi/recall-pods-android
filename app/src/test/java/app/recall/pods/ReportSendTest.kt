package app.recall.pods

import app.recall.pods.ai.AiReport
import app.recall.pods.ai.AiReports
import app.recall.pods.ai.ReportNotAccepted
import app.recall.pods.ai.ReportReason
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Submits reports to fake receivers on this computer, the way the app does. */
class ReportSendTest {
    private class Received(val requestLine: String, val headers: Map<String, String>, val body: String)

    /** A raw HTTP server that records every request and answers with [respond]. */
    private class Receiver(private val respond: (Received) -> String?) : AutoCloseable {
        val requests: MutableList<Received> = Collections.synchronizedList(mutableListOf())
        private val socket = ServerSocket(0, 10, InetAddress.getLoopbackAddress())
        val url = "http://127.0.0.1:${socket.localPort}/report"
        private val held = Collections.synchronizedList(mutableListOf<Socket>())

        init {
            thread(isDaemon = true) {
                runCatching {
                    while (true) {
                        val s = socket.accept()
                        val reader = s.getInputStream().bufferedReader()
                        val first = reader.readLine().orEmpty()
                        val headers = mutableMapOf<String, String>()
                        while (true) {
                            val line = reader.readLine()
                            if (line.isNullOrEmpty()) break
                            headers[line.substringBefore(':').trim().lowercase()] = line.substringAfter(':').trim()
                        }
                        val length = headers["content-length"]?.toInt() ?: 0
                        val body = CharArray(length).also { var n = 0; while (n < length) { val r = reader.read(it, n, length - n); if (r < 0) break; n += r } }
                        val got = Received(first, headers, String(body))
                        requests += got
                        val reply = respond(got)
                        if (reply == null) held += s // never answers: a timeout
                        else s.use { it.getOutputStream().apply { write(reply.toByteArray()); flush() } }
                    }
                }
            }
        }

        override fun close() { held.forEach { runCatching { it.close() } }; socket.close() }
    }

    private fun status(code: Int, reason: String, extra: String = "") =
        "HTTP/1.1 $code $reason\r\n${extra}Content-Length: 0\r\nConnection: close\r\n\r\n"

    private val client = OkHttpClient.Builder().connectTimeout(2, TimeUnit.SECONDS).readTimeout(2, TimeUnit.SECONDS).build()
    private val report = AiReport("answer", ReportReason.INACCURATE, "Wrong date", "The flood was in 1990 [1].", "fixture", "0.1.0")

    private fun send(url: String, id: String = "report-1") = runBlocking { AiReports.send(report, id, url, AiReports.noRedirects(client)) }

    @Test fun anAcceptedReportCarriesOnlyItsSixFields() = Receiver { status(202, "Accepted") }.use { r ->
        send(r.url)
        assertEquals(1, r.requests.size)
        val got = r.requests.single()
        assertTrue(got.requestLine, got.requestLine.startsWith("POST /report "))
        assertTrue(got.headers["content-type"].orEmpty().startsWith("application/json"))
        assertEquals("report-1", got.headers["idempotency-key"])
        assertFalse("no credentials", got.headers.containsKey("authorization") || got.headers.containsKey("cookie"))
        val json = JSONObject(got.body)
        val keys = json.keys().asSequence().toSet()
        assertEquals(setOf("kind", "reason", "note", "output", "model", "appVersion"), keys)
        assertEquals(report.fields(), keys.associateWith { json.getString(it) })
    }

    @Test fun onlyA2xxCountsAsDelivered() = Receiver { status(500, "Server Error") }.use { r ->
        try { send(r.url); fail("a 500 must not count as sent") }
        catch (e: ReportNotAccepted) { assertEquals(500, e.code) }
        assertTrue(AiReports.failureMessage(ReportNotAccepted(500)).contains("500"))
    }

    @Test fun aRedirectIsNotFollowedAndItsTargetGetsNothing() = Receiver { status(204, "No Content") }.use { other ->
        Receiver { status(307, "Temporary Redirect", "Location: ${other.url}\r\n") }.use { r ->
            try { send(r.url); fail("a redirect must not count as sent") }
            catch (e: ReportNotAccepted) { assertEquals(307, e.code) }
            assertEquals(1, r.requests.size)
            assertEquals(0, other.requests.size)
        }
    }

    @Test fun offlineAndTimeoutFailWithAPlainReason() {
        val closedPort = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { it.localPort }
        val offline = runCatching { send("http://127.0.0.1:$closedPort/report") }.exceptionOrNull()
        assertTrue("$offline", offline is IOException)
        assertTrue(AiReports.failureMessage(offline!!), AiReports.failureMessage(offline).contains("connection"))

        Receiver { null }.use { r ->
            val timeout = runCatching { send(r.url) }.exceptionOrNull()
            assertTrue("$timeout", timeout is IOException)
            assertTrue(AiReports.failureMessage(timeout!!), AiReports.failureMessage(timeout).contains("didn't answer"))
        }
    }

    @Test fun aRetryKeepsTheSameIdSoTheReceiverCanDropDuplicates() {
        var calls = 0
        Receiver { if (++calls == 1) status(503, "Unavailable") else status(201, "Created") }.use { r ->
            runCatching { send(r.url, "same-id") }
            send(r.url, "same-id")
            assertEquals(listOf("same-id", "same-id"), r.requests.map { it.headers["idempotency-key"] })
        }
    }

    @Test fun anInvalidEndpointSendsNothing() {
        val e = runCatching { send("https://user:pw@example.com/report") }.exceptionOrNull()
        assertTrue("$e", e is IllegalStateException)
    }
}
