package app.recall.pods

import app.recall.pods.ai.ModelCatalog
import app.recall.pods.ai.ModelSpec
import app.recall.pods.ai.RuntimeKind
import app.recall.pods.ai.logLabel
import app.recall.pods.diag.AppLogs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LogReviewTest {

    @Test
    fun `same source and note give identical subject and body twice`() {
        val source = AppLogs.LogSource(device = "dev", lastCrash = null, events = "2024-01-01 [App] test_error\n")
        val note = "hello"
        val first = AppLogs.composeReport(source, note)
        val second = AppLogs.composeReport(source, note)
        assertEquals(first.first, second.first)
        assertEquals(first.second, second.second)
    }

    @Test
    fun `subject contains crash when source has a crash`() {
        val withCrash = AppLogs.LogSource(device = "dev", lastCrash = "stack trace here", events = "")
        val subject = AppLogs.composeReport(withCrash, "").first
        assertTrue(subject.contains("crash"))

        val withoutCrash = AppLogs.LogSource(device = "dev", lastCrash = null, events = "")
        val subject2 = AppLogs.composeReport(withoutCrash, "").first
        assertFalse(subject2.contains("crash"))
    }

    @Test
    fun `note appears in body and is truncated to MAX_NOTE_CHARS`() {
        val source = AppLogs.LogSource(device = "dev", lastCrash = null, events = "")
        val longNote = "x".repeat(5000)
        val body = AppLogs.composeReport(source, longNote).second
        assertTrue(body.contains("x".repeat(AppLogs.MAX_NOTE_CHARS)))
        assertFalse(body.contains("x".repeat(AppLogs.MAX_NOTE_CHARS + 1)))
    }

    @Test
    fun `token in note is redacted in body`() {
        val source = AppLogs.LogSource(device = "dev", lastCrash = null, events = "")
        val note = "my key hf_abcdefghijkl"
        val body = AppLogs.composeReport(source, note).second
        assertFalse(body.contains("hf_abcdefghijkl"))
    }

    @Test
    fun `empty source isEmpty is true and body contains none recorded`() {
        val empty = AppLogs.LogSource(device = "dev", lastCrash = null, events = "")
        assertTrue(empty.isEmpty)
        val body = AppLogs.composeReport(empty, "").second
        assertTrue(body.contains("(none recorded)"))

        val nonEmpty = AppLogs.LogSource(device = "dev", lastCrash = null, events = "2024-01-01 [App] test\n")
        assertFalse(nonEmpty.isEmpty)
    }

    @Test
    fun `an imported model never shows its file name in the log label`() {
        val imported = ModelSpec(
            id = "imported:My private model.litertlm",
            displayName = "My private model",
            provider = "Imported · LiteRT-LM",
            runtime = RuntimeKind.LITERT_LM,
            fileName = "My private model.litertlm",
            sizeBytes = 1_000_000_000L,
            minRamMb = 4000,
            contextTokens = 4096,
            licenseName = "User-provided model",
            notes = "Imported local LiteRT-LM bundle.",
        )
        assertEquals("Imported model (LITERT_LM)", logLabel(imported))

        val builtIn = ModelSpec(
            id = ModelCatalog.GEMMA_4_E2B_ID,
            displayName = "Gemma 4 E2B",
            provider = "Google · LiteRT-LM",
            runtime = RuntimeKind.LITERT_LM,
            fileName = "gemma-4-E2B-it.litertlm",
            sizeBytes = 2_481_831_936L,
            minRamMb = 6000,
            contextTokens = 8192,
            licenseName = "Apache-2.0",
            notes = "Balanced on-device quality and speed for 6-16 GB Android phones.",
        )
        assertEquals("Gemma 4 E2B (LITERT_LM)", logLabel(builtIn))
    }

    @Test
    fun `snapshot is frozen - new events do not change a previously composed report`() {
        val source1 = AppLogs.LogSource(device = "dev", lastCrash = null, events = "2024-01-01 [App] first_event\n")
        val report1 = AppLogs.composeReport(source1, "")

        val source2 = AppLogs.LogSource(device = "dev", lastCrash = null, events = "2024-01-01 [App] first_event\n2024-01-02 [App] second_event\n")
        val report2 = AppLogs.composeReport(source2, "")

        // The first report is unchanged when we compose it again from the same source
        val report1Again = AppLogs.composeReport(source1, "")
        assertEquals(report1.first, report1Again.first)
        assertEquals(report1.second, report1Again.second)

        // The first report does not contain the new event line
        assertFalse(report1.second.contains("second_event"))
        // The second report does contain it
        assertTrue(report2.second.contains("second_event"))
    }
}
