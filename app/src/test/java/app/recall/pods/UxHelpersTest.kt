package app.recall.pods

import app.recall.pods.ai.AiReport
import app.recall.pods.ai.AiReports
import app.recall.pods.ai.Discover
import app.recall.pods.ai.ReportReason
import app.recall.pods.ai.RuntimeKind
import app.recall.pods.data.CleanupFile
import app.recall.pods.model.Episode
import app.recall.pods.play.positionToSave
import app.recall.pods.policy.Retention
import app.recall.pods.ui.PolicyLine
import app.recall.pods.ui.aiCopy
import app.recall.pods.ui.episodeSelectionPreview
import app.recall.pods.ui.excerpt
import app.recall.pods.ui.parsePolicy
import app.recall.pods.ui.resumePositionMs
import app.recall.pods.ui.safeServerLabel
import app.recall.pods.ui.selectedCleanup
import app.recall.pods.ui.startPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

class UxHelpersTest {

    @Test fun `server label never shows credentials paths or queries`() {
        assertEquals("127.0.0.1:11434", safeServerLabel("http://127.0.0.1:11434"))
        assertEquals("192.168.1.20:8080", safeServerLabel("http://user:secret@192.168.1.20:8080/v1/chat?token=abc"))
        assertEquals("models.example.com", safeServerLabel("https://models.example.com"))
        for (bad in listOf("not a url %%", "ftp://host", "", "http://")) assertNull(bad, safeServerLabel(bad))
    }

    @Test fun `ai copy says where the text goes`() {
        for (local in listOf(RuntimeKind.LITERT_LM, RuntimeKind.MLKIT_GENAI)) {
            val copy = aiCopy(local, "http://example.com")
            assertEquals("On this device", copy.place)
            assertTrue(copy.askDisclosure.contains("stay on this phone"))
        }
        // A loopback address can still be a tunnel, so it gets no special promise.
        val server = aiCopy(RuntimeKind.LOCAL_HTTP, "http://127.0.0.1:11434")
        assertEquals("Configured server · 127.0.0.1:11434", server.place)
        for (text in listOf(server.askDisclosure, server.summaryDisclosure, server.summarize)) assertFalse(text, text.contains("phone"))
        assertEquals("Configured server", aiCopy(RuntimeKind.LOCAL_HTTP, "bad url").place)
    }

    @Test fun `resume position boundaries`() {
        val ep = episode(positionMs = 25_000)
        assertEquals(25_000L, resumePositionMs(ep, currentId = null, livePositionMs = 0))
        assertEquals(25_000L, resumePositionMs(ep, currentId = 2, livePositionMs = 40_000))
        assertEquals(40_000L, resumePositionMs(ep, currentId = 1, livePositionMs = 40_000))
        assertNull(resumePositionMs(episode(positionMs = 0), null, 0))
        assertNull(resumePositionMs(episode(positionMs = 999), null, 0))
        assertEquals(1000L, resumePositionMs(episode(positionMs = 1000), null, 0))
        assertEquals(84_999L, resumePositionMs(episode(positionMs = 84_999), null, 0))
        // The feed says 90 seconds, but inserted ads can make the real audio longer.
        assertEquals(85_000L, resumePositionMs(episode(positionMs = 85_000), null, 0))
        assertEquals(500_000L, resumePositionMs(episode(positionMs = 500_000), null, 0))
        assertNull(resumePositionMs(episode(positionMs = 25_000, played = true), null, 0))
        assertEquals(25_000L, resumePositionMs(episode(positionMs = 25_000, durationS = 0), null, 0))
    }

    @Test fun `a finished episode starts over`() {
        assertEquals(25_000L, startPosition(episode(positionMs = 25_000)))
        assertEquals(25_000L, startPosition(episode(positionMs = 25_000, played = true)))
        assertEquals(0L, startPosition(episode(positionMs = 90_000, played = true)))
        assertEquals(0L, startPosition(episode(positionMs = -1)))
        assertEquals(500_000L, startPosition(episode(positionMs = 500_000, durationS = 0)))
    }

    @Test fun `audio longer than the feed says keeps its place`() {
        // 26:28 in the feed, 31:42 in the file.
        val real = 1_902_000L
        assertEquals(1_700_000L, startPosition(episode(positionMs = positionToSave(1_700_000, real), durationS = 1588)))
        assertEquals(1_896_999L, positionToSave(1_896_999, real))
        assertEquals(0L, positionToSave(1_897_000, real))
        assertEquals(0L, positionToSave(1_700_000, real, ended = true))
        assertEquals(1_700_000L, positionToSave(1_700_000, durationMs = Long.MIN_VALUE + 1)) // Length not known yet.
        assertEquals(0L, positionToSave(-1, real))
    }

    @Test fun `unticked files are left out and nothing is added`() {
        val a = CleanupFile(1, "a", "/a", 100, 1, false)
        val b = CleanupFile(2, "b", "/b", 250, 1, false)
        assertEquals(350L, selectedCleanup(listOf(a, b), emptySet()).sumOf { it.bytes })
        val one = selectedCleanup(listOf(a, b), setOf("/a"))
        assertSame(b, one.single())
        assertEquals(250L, one.sumOf { it.bytes })
        assertTrue(selectedCleanup(listOf(a, b), setOf("/a", "/b")).isEmpty())
        assertEquals(2, selectedCleanup(listOf(a, b), setOf("/unknown")).size)
    }

    @Test fun `episode choice preview`() {
        assertEquals("Enter a whole number greater than 0.", episodeSelectionPreview(null))
        assertEquals("The newest episode now, plus future releases.", episodeSelectionPreview(1))
        assertEquals("Up to 11 newest episodes now, plus future releases.", episodeSelectionPreview(11))
        assertEquals("Every episode in the feed now, plus future releases.", episodeSelectionPreview(Retention.ALL_EPISODES))
    }

    @Test fun `excerpts only get an ellipsis when cut`() {
        assertEquals("Short.", excerpt(" Short. "))
        assertEquals("x".repeat(280), excerpt("x".repeat(280)))
        assertEquals("x".repeat(280) + "…", excerpt("x".repeat(281)))
    }

    @Test fun `search uses the first hits and reports only a final failure`() {
        val down = Result.failure<List<String>>(IOException("down"))
        val none = Result.success(emptyList<String>())
        val hit = Result.success(listOf("show"))
        assertEquals(listOf("show"), Discover.firstHits(hit))
        assertEquals(emptyList<String>(), Discover.firstHits(none))
        assertThrows(IOException::class.java) { Discover.firstHits(down) }
        assertEquals(listOf("show"), Discover.firstHits(down, hit))
        assertEquals(listOf("show"), Discover.firstHits(none, hit))
        assertEquals(emptyList<String>(), Discover.firstHits(down, none))
        assertThrows(IOException::class.java) { Discover.firstHits(none, down) }
    }

    @Test fun `reports only go to an https address or a valid support email`() {
        for (good in listOf("https://example.com/report", "https://reports.example.com:8443/v1/ai?app=pods")) {
            assertTrue(good, AiReports.isValidEndpoint(good, allowLoopbackHttp = false))
        }
        for (bad in listOf("", "https://", "http://example.com", "https://user:pass@example.com/report",
            "https://token@example.com/report", "ftp://example.com/report", "https:///report", "https://exa mple.com/",
            "https://example.com/report#frag", "http://127.0.0.1:18767/report")) {
            assertFalse(bad, AiReports.isValidEndpoint(bad, allowLoopbackHttp = false))
        }
        // Debug builds may post to a fake receiver on this device, and nowhere else over http.
        assertTrue(AiReports.isValidEndpoint("http://127.0.0.1:18767/report", allowLoopbackHttp = true))
        assertTrue(AiReports.isValidEndpoint("http://localhost:18767/report", allowLoopbackHttp = true))
        assertFalse(AiReports.isValidEndpoint("http://192.168.1.20/report", allowLoopbackHttp = true))
        assertTrue(AiReports.isValidEmail("support@recallpods.app"))
        assertTrue(AiReports.isValidEmail("recallpods.app@gmail.com"))
        for (bad in listOf("", "CONTACT_EMAIL_HERE", "plainaddress", "a@b", "a@b.", "a@.com", "a b@example.com")) {
            assertFalse(bad, AiReports.isValidEmail(bad))
        }
    }

    @Test fun `a report is limited to its stated fields`() {
        val report = AiReport("answer", ReportReason.OFFENSIVE, " note ", "text", "model", "1.0")
        val json = report.fields()
        assertEquals(setOf("kind", "reason", "note", "output", "model", "appVersion"), json.keys)
        assertEquals("OFFENSIVE", json["reason"])
        assertEquals("note", json["note"])
        assertTrue(report.toEmailSubject().contains("answer"))
        val body = report.toEmailBody()
        assertTrue(body.contains("Reason: Offensive or hateful (OFFENSIVE)"))
        assertTrue(body.contains("Note:\nnote"))
        assertTrue(body.contains("AI response:\ntext"))
        val long = AiReport("summary", ReportReason.OTHER, "a".repeat(1200), "b".repeat(5000), "model", "1.0").fields()
        assertEquals(1000, long.getValue("note").length)
        assertEquals(4000, long.getValue("output").length)
    }

    @Test fun `policy markdown becomes headings bullets and paragraphs`() {
        assertEquals(
            listOf(PolicyLine.Heading("A", 1), PolicyLine.Paragraph("one two"), PolicyLine.Paragraph("three"),
                PolicyLine.Heading("B", 2), PolicyLine.Bullet("c"), PolicyLine.Bullet("d")),
            parsePolicy("# A\r\n\r\none\ntwo\n\nthree\n## B\n- c\n- d\n"),
        )
        assertTrue(parsePolicy("").isEmpty())
    }

    @Test fun `the bundled policy has no markup the app cannot show`() {
        val file = listOf(File("../docs/legal/privacy-policy.md"), File("docs/legal/privacy-policy.md")).first { it.isFile }
        val raw = file.readText()
        assertFalse("Placeholder contact email must be replaced", raw.contains("CONTACT_EMAIL_HERE"))
        val lines = parsePolicy(raw)
        assertEquals(PolicyLine.Heading("Privacy policy for Recall Pods", 1), lines.first())
        val text = lines.joinToString("\n")
        for (markup in listOf("**", "](", "`", "###")) assertFalse(markup, text.contains(markup))
    }

    private fun episode(positionMs: Long, durationS: Int = 90, played: Boolean = false) = Episode(
        id = 1, showId = 1, guid = "g", title = "Test", pubTs = 0, audioUrl = "https://example.com/a.mp3",
        durationS = durationS, description = "", artUrl = null, filePath = null, played = played, playedAt = null,
        kept = false, positionMs = positionMs, transcriptUrl = null, hasTranscript = false, summary = null,
    )
}
