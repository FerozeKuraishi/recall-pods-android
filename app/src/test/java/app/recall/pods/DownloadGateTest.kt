package app.recall.pods

import app.recall.pods.policy.DownloadGate
import app.recall.pods.policy.NetworkDecision
import app.recall.pods.policy.WifiOnlyBlocked
import app.recall.pods.work.ModelDownloadWorker
import org.junit.Assert.*
import org.junit.Test

class DownloadGateTest {

    @Test
    fun `checkNow throws WifiOnlyBlocked with wifi message for WAIT_FOR_WIFI`() {
        val gate = DownloadGate(decide = { NetworkDecision.WAIT_FOR_WIFI })
        try {
            gate.checkNow()
            fail("Expected WifiOnlyBlocked")
        } catch (e: WifiOnlyBlocked) {
            assertEquals("Downloads are set to Wi-Fi only. Connect to Wi-Fi or allow mobile data in Storage.", e.message)
        }
    }

    @Test
    fun `checkNow throws WifiOnlyBlocked with connection message for WAIT_FOR_CONNECTION`() {
        val gate = DownloadGate(decide = { NetworkDecision.WAIT_FOR_CONNECTION })
        try {
            gate.checkNow()
            fail("Expected WifiOnlyBlocked")
        } catch (e: WifiOnlyBlocked) {
            assertEquals("No usable internet connection right now. Downloads can start once you're online.", e.message)
        }
    }

    @Test
    fun `checkNow does nothing for ALLOWED`() {
        val gate = DownloadGate(decide = { NetworkDecision.ALLOWED })
        gate.checkNow() // should not throw
    }

    @Test
    fun `check is throttled with fake clock`() {
        var currentTime = 0L
        var decideCalls = 0
        var decision = NetworkDecision.ALLOWED

        val gate = DownloadGate(
            decide = { decideCalls++; decision },
            now = { currentTime },
            everyMs = 1_000,
        )

        // First check always calls decide.
        gate.check()
        assertEquals(1, decideCalls)

        // Advance 500ms — should be throttled, no additional decide call.
        currentTime = 500
        gate.check()
        assertEquals(1, decideCalls)

        // Flip to WAIT_FOR_WIFI but don't advance clock past everyMs.
        decision = NetworkDecision.WAIT_FOR_WIFI
        currentTime = 999
        gate.check()
        assertEquals(1, decideCalls) // still throttled

        // Advance past everyMs — now it should check and throw.
        currentTime = 1_000
        try {
            gate.check()
            fail("Expected WifiOnlyBlocked")
        } catch (e: WifiOnlyBlocked) {
            // expected
        }
        assertEquals(2, decideCalls)
    }

    @Test
    fun `tightening mid-transfer is detected after clock advances`() {
        var currentTime = 0L
        var decision = NetworkDecision.ALLOWED

        val gate = DownloadGate(
            decide = { decision },
            now = { currentTime },
            everyMs = 1_000,
        )

        // First check passes.
        gate.check()

        // Flip to WAIT_FOR_WIFI.
        decision = NetworkDecision.WAIT_FOR_WIFI

        // Still within throttle window — no throw.
        currentTime = 500
        gate.check() // should not throw

        // Past throttle window — throws.
        currentTime = 1_000
        try {
            gate.check()
            fail("Expected WifiOnlyBlocked")
        } catch (e: WifiOnlyBlocked) {
            // expected
        }
    }

    @Test
    fun `worker budget shouldGiveUp and nextFailureCount`() {
        assertTrue(ModelDownloadWorker.shouldGiveUp(0, rejected = true))
        assertFalse(ModelDownloadWorker.shouldGiveUp(ModelDownloadWorker.MAX_ATTEMPTS - 1, false))
        assertTrue(ModelDownloadWorker.shouldGiveUp(ModelDownloadWorker.MAX_ATTEMPTS, false))
        assertEquals(4, ModelDownloadWorker.nextFailureCount(3))
    }

    @Test
    fun `WifiOnlyBlocked reason matches the decision`() {
        val gate = DownloadGate(decide = { NetworkDecision.WAIT_FOR_WIFI })
        try { gate.checkNow(); fail("Expected") } catch (e: WifiOnlyBlocked) {
            assertEquals(NetworkDecision.WAIT_FOR_WIFI, e.reason)
        }
        val gate2 = DownloadGate(decide = { NetworkDecision.WAIT_FOR_CONNECTION })
        try { gate2.checkNow(); fail("Expected") } catch (e: WifiOnlyBlocked) {
            assertEquals(NetworkDecision.WAIT_FOR_CONNECTION, e.reason)
        }
    }

    @Test
    fun `waitingNote returns empty for zero skipped`() {
        assertEquals("", app.recall.pods.policy.DownloadPolicy.waitingNote(0, null))
    }

    @Test
    fun `waitingNote for WAIT_FOR_CONNECTION mentions online`() {
        val note = app.recall.pods.policy.DownloadPolicy.waitingNote(1, NetworkDecision.WAIT_FOR_CONNECTION)
        assertTrue(note.startsWith("1 episode will download"))
        assertTrue(note.contains("online"))
    }

    @Test
    fun `waitingNote for WAIT_FOR_WIFI mentions unmetered`() {
        val note = app.recall.pods.policy.DownloadPolicy.waitingNote(3, NetworkDecision.WAIT_FOR_WIFI)
        assertTrue(note.startsWith("3 episodes"))
        assertTrue(note.contains("unmetered Wi-Fi"))
    }

    @Test
    fun `usesDataPlan detects cellular with wifiOnly false`() {
        val facts = app.recall.pods.policy.NetworkFacts(
            internet = true, validated = true, captivePortal = false,
            wifi = false, cellular = true, ethernet = false,
            otherTransport = false, vpn = false, notMetered = true,
        )
        assertTrue(app.recall.pods.policy.DownloadPolicy.usesDataPlan(facts, wifiOnly = false))
    }

    @Test
    fun `usesDataPlan detects metered wifi with wifiOnly false`() {
        val facts = app.recall.pods.policy.NetworkFacts(
            internet = true, validated = true, captivePortal = false,
            wifi = true, cellular = false, ethernet = false,
            otherTransport = false, vpn = false, notMetered = false,
        )
        assertTrue(app.recall.pods.policy.DownloadPolicy.usesDataPlan(facts, wifiOnly = false))
    }

    @Test
    fun `usesDataPlan returns false for unmetered wifi`() {
        val facts = app.recall.pods.policy.NetworkFacts(
            internet = true, validated = true, captivePortal = false,
            wifi = true, cellular = false, ethernet = false,
            otherTransport = false, vpn = false, notMetered = true,
        )
        assertFalse(app.recall.pods.policy.DownloadPolicy.usesDataPlan(facts, wifiOnly = false))
    }

    @Test
    fun `usesDataPlan returns false when wifiOnly is true`() {
        val facts = app.recall.pods.policy.NetworkFacts(
            internet = true, validated = true, captivePortal = false,
            wifi = false, cellular = true, ethernet = false,
            otherTransport = false, vpn = false, notMetered = true,
        )
        assertFalse(app.recall.pods.policy.DownloadPolicy.usesDataPlan(facts, wifiOnly = true))
    }

    @Test
    fun `usesDataPlan returns false when offline`() {
        val facts = app.recall.pods.policy.NetworkFacts(
            internet = false, validated = false, captivePortal = false,
            wifi = false, cellular = false, ethernet = false,
            otherTransport = false, vpn = false, notMetered = false,
        )
        assertFalse(app.recall.pods.policy.DownloadPolicy.usesDataPlan(facts, wifiOnly = false))
    }
}
