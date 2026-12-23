package app.recall.pods

import androidx.work.NetworkType
import app.recall.pods.diag.AppLogs
import app.recall.pods.policy.DownloadPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadAndLogsTest {
    @Test fun `download policy maps wifi only setting to work network type`() {
        assertEquals(NetworkType.UNMETERED, DownloadPolicy.requiredNetworkType(wifiOnly = true))
        assertEquals(NetworkType.CONNECTED, DownloadPolicy.requiredNetworkType(wifiOnly = false))
    }

    @Test fun `download policy allows metered networks only when wifi only is off`() {
        assertTrue(DownloadPolicy.allowsDownload(wifiOnly = true, isMetered = false))
        assertFalse(DownloadPolicy.allowsDownload(wifiOnly = true, isMetered = true))
        assertTrue(DownloadPolicy.allowsDownload(wifiOnly = false, isMetered = false))
        assertTrue(DownloadPolicy.allowsDownload(wifiOnly = false, isMetered = true))
    }

    @Test fun `log scrubber redacts tokens headers and url credentials`() {
        val raw = listOf(
            "token hf_abc123456 failed",
            "key sk-abcdef123456 rejected",
            "Bearer secret123",
            "Authorization: token123",
            "https://user:pass@example.com/feed",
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
}
