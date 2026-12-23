package app.recall.pods

import android.app.ApplicationExitInfo
import app.recall.pods.diag.AppLogs
import app.recall.pods.ui.UiMessageIds
import app.recall.pods.ui.afterConsuming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryTest {

    @Test
    fun `next gives different ids for same text`() {
        val ids = UiMessageIds()
        val a = ids.next("Same text", true)
        val b = ids.next("Same text", true)
        assertNotEquals(a.id, b.id)
        assertEquals(a.text, b.text)
    }

    @Test
    fun `afterConsuming current id gives null`() {
        val ids = UiMessageIds()
        val msg = ids.next("hello", false)
        assertNull(msg.afterConsuming(msg.id))
    }

    @Test
    fun `afterConsuming older id keeps newer message`() {
        val ids = UiMessageIds()
        val a = ids.next("first", false)
        val b = ids.next("second", false)
        // Consuming a's id should keep b (the current message)
        assertEquals(b, b.afterConsuming(a.id))
    }

    @Test
    fun `afterConsuming null stays null`() {
        val msg = null.afterConsuming(1L)
        assertNull(msg)
    }

    @Test
    fun `sequence post A post B consume A keeps B`() {
        val ids = UiMessageIds()
        val a = ids.next("A", false)
        val b = ids.next("B", false)
        // Simulate: uiMessage is b, consume a's id → b is still pending
        val current = b
        val after = current.afterConsuming(a.id)
        assertNotNull(after)
        assertEquals(b.id, after!!.id)
    }

    @Test
    fun `classifyExit crash native`() {
        assertEquals(AppLogs.ExitKind.CRASH, AppLogs.classifyExit(ApplicationExitInfo.REASON_CRASH_NATIVE))
    }

    @Test
    fun `classifyExit ANR`() {
        assertEquals(AppLogs.ExitKind.CRASH, AppLogs.classifyExit(ApplicationExitInfo.REASON_ANR))
    }

    @Test
    fun `classifyExit low memory`() {
        assertEquals(AppLogs.ExitKind.LOW_MEMORY, AppLogs.classifyExit(ApplicationExitInfo.REASON_LOW_MEMORY))
    }

    @Test
    fun `classifyExit exit self is IGNORE`() {
        assertEquals(AppLogs.ExitKind.IGNORE, AppLogs.classifyExit(ApplicationExitInfo.REASON_EXIT_SELF))
    }

    @Test
    fun `classifyExit user requested is IGNORE`() {
        assertEquals(AppLogs.ExitKind.IGNORE, AppLogs.classifyExit(ApplicationExitInfo.REASON_USER_REQUESTED))
    }

    @Test
    fun `classifyExit crash is IGNORE`() {
        assertEquals(AppLogs.ExitKind.IGNORE, AppLogs.classifyExit(ApplicationExitInfo.REASON_CRASH))
    }

    @Test
    fun `exitReport ANR contains expected fields`() {
        val report = AppLogs.exitReport(ApplicationExitInfo.REASON_ANR, 0, "2026-01-01 00:00:00Z", "dev")
        assertTrue(report.contains("Type: App not responding (ANR)"))
        assertTrue(report.contains("Device: dev"))
    }

    @Test
    fun `exitReport native crash contains expected fields`() {
        val report = AppLogs.exitReport(ApplicationExitInfo.REASON_CRASH_NATIVE, 0, "2026-01-01 00:00:00Z", "dev")
        assertTrue(report.contains("Type: Native crash"))
    }
}
