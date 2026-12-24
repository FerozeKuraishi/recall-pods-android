package app.recall.pods

import androidx.work.NetworkType
import app.recall.pods.diag.AppLogs
import app.recall.pods.policy.DownloadPolicy
import app.recall.pods.policy.NetworkDecision
import app.recall.pods.policy.NetworkFacts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class DownloadAndLogsTest {
    @Test fun `download policy maps wifi only setting to work network type`() {
        assertEquals(NetworkType.UNMETERED, DownloadPolicy.requiredNetworkType(wifiOnly = true))
        assertEquals(NetworkType.CONNECTED, DownloadPolicy.requiredNetworkType(wifiOnly = false))
    }

    private fun net(
        wifi: Boolean = false,
        cellular: Boolean = false,
        ethernet: Boolean = false,
        vpn: Boolean = false,
        notMetered: Boolean = true,
        validated: Boolean = true,
        captive: Boolean = false,
        internet: Boolean = true,
        other: Boolean = false,
    ) = NetworkFacts(
        internet = internet,
        validated = validated,
        captivePortal = captive,
        wifi = wifi,
        cellular = cellular,
        ethernet = ethernet,
        otherTransport = other,
        vpn = vpn,
        notMetered = notMetered,
    )

    @Test fun `decide - usable unmetered wifi allows both settings`() {
        assertEquals(NetworkDecision.ALLOWED, DownloadPolicy.decide(net(wifi = true), wifiOnly = true))
        assertEquals(NetworkDecision.ALLOWED, DownloadPolicy.decide(net(wifi = true), wifiOnly = false))
    }

    @Test fun `decide - metered wifi waits when wifi only on`() {
        assertEquals(NetworkDecision.WAIT_FOR_WIFI, DownloadPolicy.decide(net(wifi = true, notMetered = false), wifiOnly = true))
        assertEquals(NetworkDecision.ALLOWED, DownloadPolicy.decide(net(wifi = true, notMetered = false), wifiOnly = false))
    }

    @Test fun `decide - cellular even unmetered waits when wifi only on`() {
        assertEquals(NetworkDecision.WAIT_FOR_WIFI, DownloadPolicy.decide(net(cellular = true, notMetered = true), wifiOnly = true))
        assertEquals(NetworkDecision.ALLOWED, DownloadPolicy.decide(net(cellular = true, notMetered = true), wifiOnly = false))
    }

    @Test fun `decide - ethernet waits when wifi only on`() {
        assertEquals(NetworkDecision.WAIT_FOR_WIFI, DownloadPolicy.decide(net(ethernet = true), wifiOnly = true))
        assertEquals(NetworkDecision.ALLOWED, DownloadPolicy.decide(net(ethernet = true), wifiOnly = false))
    }

    @Test fun `decide - vpn over wifi only unmetered allows`() {
        assertEquals(NetworkDecision.ALLOWED, DownloadPolicy.decide(net(wifi = true, vpn = true), wifiOnly = true))
        assertEquals(NetworkDecision.ALLOWED, DownloadPolicy.decide(net(wifi = true, vpn = true), wifiOnly = false))
    }

    @Test fun `decide - vpn over cellular or wifi plus cellular waits`() {
        assertEquals(NetworkDecision.WAIT_FOR_WIFI, DownloadPolicy.decide(net(cellular = true, vpn = true), wifiOnly = true))
        assertEquals(NetworkDecision.WAIT_FOR_WIFI, DownloadPolicy.decide(net(wifi = true, cellular = true, vpn = true), wifiOnly = true))
        assertEquals(NetworkDecision.ALLOWED, DownloadPolicy.decide(net(cellular = true, vpn = true), wifiOnly = false))
        assertEquals(NetworkDecision.ALLOWED, DownloadPolicy.decide(net(wifi = true, cellular = true, vpn = true), wifiOnly = false))
    }

    @Test fun `decide - null facts is wait for connection`() {
        assertEquals(NetworkDecision.WAIT_FOR_CONNECTION, DownloadPolicy.decide(null, wifiOnly = true))
        assertEquals(NetworkDecision.WAIT_FOR_CONNECTION, DownloadPolicy.decide(null, wifiOnly = false))
    }

    @Test fun `decide - all false offline facts is wait for connection`() {
        val offline = NetworkFacts(
            internet = false, validated = false, captivePortal = false,
            wifi = false, cellular = false, ethernet = false,
            otherTransport = false, vpn = false, notMetered = false,
        )
        assertEquals(NetworkDecision.WAIT_FOR_CONNECTION, DownloadPolicy.decide(offline, wifiOnly = true))
        assertEquals(NetworkDecision.WAIT_FOR_CONNECTION, DownloadPolicy.decide(offline, wifiOnly = false))
    }

    @Test fun `decide - wifi not validated is wait for connection`() {
        assertEquals(NetworkDecision.WAIT_FOR_CONNECTION, DownloadPolicy.decide(net(wifi = true, validated = false), wifiOnly = true))
        assertEquals(NetworkDecision.WAIT_FOR_CONNECTION, DownloadPolicy.decide(net(wifi = true, validated = false), wifiOnly = false))
    }

    @Test fun `decide - captive portal wifi is wait for connection`() {
        assertEquals(NetworkDecision.WAIT_FOR_CONNECTION, DownloadPolicy.decide(net(wifi = true, captive = true), wifiOnly = true))
        assertEquals(NetworkDecision.WAIT_FOR_CONNECTION, DownloadPolicy.decide(net(wifi = true, captive = true), wifiOnly = false))
    }

    @Test fun `decide - other transport waits when wifi only on`() {
        assertEquals(NetworkDecision.WAIT_FOR_WIFI, DownloadPolicy.decide(net(wifi = true, other = true), wifiOnly = true))
        assertEquals(NetworkDecision.ALLOWED, DownloadPolicy.decide(net(wifi = true, other = true), wifiOnly = false))
    }

    @Test fun `waitingMessage returns correct strings`() {
        assertEquals("Downloads are set to Wi-Fi only. Connect to Wi-Fi or allow mobile data in Storage.", DownloadPolicy.waitingMessage(NetworkDecision.WAIT_FOR_WIFI))
        assertEquals("No usable internet connection right now. Downloads can start once you're online.", DownloadPolicy.waitingMessage(NetworkDecision.WAIT_FOR_CONNECTION))
        assertEquals("", DownloadPolicy.waitingMessage(NetworkDecision.ALLOWED))
    }

    @Test fun `log scrubber redacts tokens headers url credentials and query fragments`() {
        val raw = listOf(
            "token hf_abc123456 failed",
            "key sk-abcdef123456 rejected",
            "Bearer secret123",
            "Authorization: token123",
            "https://user:pass@example.com/feed",
            "https://example.com/feed?token=abc123&x=1",
            "https://example.com/page#section",
            "at app.recall.pods.data.Sync.download(Sync.kt:64)",
        ).joinToString("\n")

        val scrubbed = AppLogs.scrub(raw)
        assertFalse(scrubbed.contains("hf_abc123456"))
        assertFalse(scrubbed.contains("sk-abcdef123456"))
        assertFalse(scrubbed.contains("secret123"))
        assertFalse(scrubbed.contains("token123"))
        assertFalse(scrubbed.contains("user:pass"))
        assertTrue(scrubbed.contains("https://[redacted]@example.com/feed"))
        assertTrue(scrubbed.contains("at app.recall.pods.data.Sync.download(Sync.kt:64)"))
        // Query and fragment are redacted
        assertFalse(scrubbed.contains("token=abc123"))
        assertFalse(scrubbed.contains("#section"))
        assertTrue(scrubbed.contains("https://example.com/feed?[redacted]"))
        assertTrue(scrubbed.contains("https://example.com/page?[redacted]"))
    }

    @Test fun `trimToTail keeps newest lines within byte cap`() {
        val lines = (1..20).joinToString("\n") { "entry-$it-payload-line" }
        val trimmed = AppLogs.trimToTail(lines, maxBytes = 80)
        assertTrue(trimmed.toByteArray(Charsets.UTF_8).size <= 80)
        assertTrue(trimmed.endsWith("entry-20-payload-line"))
        assertFalse(trimmed.contains("entry-1-payload-line"))
    }

    @Test fun `email body includes sections scrubs secrets and caps total length`() {
        val body = AppLogs.buildEmailBody(
            deviceInfo = "App: Recall Pods 0.1.1 | Device: Pixel",
            userNote = "Tried summarizing with Bearer mysecret",
            lastCrash = "Type: Uncaught exception\nhf_supersecret123",
            recentEvents = "2026-12-22 12:00:00Z [Sync] failed sk-topsecret999",
        )
        assertTrue(body.contains("Note:\nTried summarizing with Bearer [redacted]"))
        assertTrue(body.contains("Device & app:"))
        assertTrue(body.contains("Last crash:"))
        assertTrue(body.contains("Recent errors:"))
        assertFalse(body.contains("mysecret"))
        assertFalse(body.contains("hf_supersecret123"))
        assertFalse(body.contains("sk-topsecret999"))

        val huge = AppLogs.buildEmailBody(
            deviceInfo = "Device",
            userNote = "note",
            lastCrash = "x".repeat(AppLogs.MAX_EMAIL_CHARS),
            recentEvents = "y".repeat(AppLogs.MAX_EMAIL_CHARS),
        )
        assertTrue(huge.length <= AppLogs.MAX_EMAIL_CHARS)
        assertTrue(huge.endsWith("(truncated)"))
    }

    @Test fun `formatEvent leaves out every private sentinel`() {
        val cause = IOException("Bearer abc.def Authorization: Basic dXNlcjpwYXNz query=where did the lander land prompt=Summarize this")
        val e = IllegalStateException(
            "open https://feeds.example.com/private/feed.xml?token=SIGNED123 for My Secret Show",
            cause,
        )
        val output = AppLogs.formatEvent("2026-12-23 10:00:00Z", "Search", "search_failed", e, 404)
        assertTrue(output.contains("[Search] search_failed"))
        assertTrue(output.contains("error=java.lang.IllegalStateException"))
        assertTrue(output.contains("status=404"))
        assertTrue(output.contains("caused by java.io.IOException"))
        assertTrue(output.contains("at app.recall.pods."))
        assertFalse(output.contains("feeds.example.com"))
        assertFalse(output.contains("SIGNED123"))
        assertFalse(output.contains("My Secret Show"))
        assertFalse(output.contains("abc.def"))
        assertFalse(output.contains("dXNlcjpwYXNz"))
        assertFalse(output.contains("lander"))
        assertFalse(output.contains("Summarize this"))
        assertFalse(output.contains("token="))
    }

    @Test fun `free text is never accepted as an event code`() {
        assertEquals("invalid_event", AppLogs.safeCode("Search failed for 'my query'", "invalid_event"))
        assertEquals("search_failed", AppLogs.safeCode("search_failed", "invalid_event"))
        assertEquals("Sync", AppLogs.safeComponent("Sync"))
        assertEquals("App", AppLogs.safeComponent("http://x"))
    }

    @Test fun `a log line never holds free text`() {
        val line = AppLogs.formatEvent("now", "http://x", "Search failed for 'my query'", null, null)
        assertEquals("now [App] invalid_event\n", line)
    }

    @Test fun `frames are limited to the app and capped`() {
        val e = RuntimeException("should not appear")
        e.stackTrace = Array(100) { StackTraceElement("app.recall.pods.X", "m$it", "X.kt", it) } +
            arrayOf(
                StackTraceElement("java.lang.Thread", "run", "Thread.java", 1),
                StackTraceElement("java.lang.Thread", "call", "Thread.java", 2),
            )
        val frames = AppLogs.safeFrames(e)
        assertTrue(frames.size <= AppLogs.MAX_STACK_LINES)
        assertTrue(frames.none { it.contains("java.lang.Thread") })
    }

    @Test(timeout = 2_000) fun `cause cycles do not loop`() {
        val a = RuntimeException("a")
        val b = RuntimeException("b")
        a.initCause(b)
        b.initCause(a)
        val frames = AppLogs.safeFrames(a)
        assertEquals(1, frames.count { it.startsWith("caused by") })
    }

    @Test fun `trimToTail keeps a long multibyte line within the cap`() {
        val content = "é".repeat(40_000)
        val trimmed = AppLogs.trimToTail(content, AppLogs.MAX_LOG_BYTES)
        assertTrue(trimmed.toByteArray(Charsets.UTF_8).size <= AppLogs.MAX_LOG_BYTES)
        assertFalse(trimmed.contains('\uFFFD'))
    }

    @Test fun `email body never exceeds the limit or splits an emoji`() {
        val body = AppLogs.buildEmailBody(
            deviceInfo = "Device",
            userNote = "😀".repeat(15_000),
            lastCrash = null,
            recentEvents = "",
        )
        assertTrue(body.length <= AppLogs.MAX_EMAIL_CHARS)
        // No lone surrogates: every high surrogate must be followed by a low surrogate
        val noLoneSurrogates = body.none { it.isSurrogate() } ||
            body.indices.filter { body[it].isHighSurrogate() }.all { it + 1 < body.length && body[it + 1].isLowSurrogate() }
        assertTrue(noLoneSurrogates)
    }
}
