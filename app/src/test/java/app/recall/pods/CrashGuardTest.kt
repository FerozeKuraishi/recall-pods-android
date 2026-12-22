package app.recall.pods

import app.recall.pods.ai.Accelerator
import app.recall.pods.ai.CrashGuard
import app.recall.pods.ai.CrashGuardStore
import app.recall.pods.ai.OncePerProcess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashGuardTest {
    private class MemoryStore : CrashGuardStore {
        private var inProgress: String? = null
        private var failed: Set<String> = emptySet()
        private var scope: String? = null
        override fun getInProgress() = inProgress
        override fun setInProgressSync(key: String?) { inProgress = key }
        override fun getFailed() = failed
        override fun setFailedSync(keys: Set<String>) { failed = keys }
        override fun getScope() = scope
        override fun setScopeSync(scope: String) { this.scope = scope }
    }

    @Test fun demotesAcceleratorAfterNativeCrash() {
        val store = MemoryStore()
        val firstRun = CrashGuard(store, "0.1.0-1")
        val key = firstRun.keyFor("gemma-4-e2b", Accelerator.GPU)
        firstRun.beginInit(key)
        // Simulate process SIGSEGV before markSuccess() runs.

        val secondRun = CrashGuard(store, "0.1.0-1")
        assertTrue(secondRun.isFailed(key))
        assertEquals(
            listOf(Accelerator.CPU),
            secondRun.candidateOrder("gemma-4-e2b", Accelerator.AUTO, isEmulator = false),
        )
    }

    /** Coming back to the app while the GPU is still starting must not count as a crash. */
    @Test fun aScreenAskingDuringGpuStartDoesNotDemoteIt() {
        val store = MemoryStore()
        val process = OncePerProcess<CrashGuard>()
        val guard = { process.get { CrashGuard(store, "0.1.0-1") } }
        val key = guard().keyFor("gemma-4-e2b", Accelerator.GPU)
        guard().beginInit(key)
        // The models screen refreshes and asks for failed accelerators mid-start.
        assertFalse(key in guard().failedKeys())
        assertTrue(guard() === guard())
        guard().markSuccess(key)
        assertFalse(guard().isFailed(key))

        // A real crash is still caught by the next process.
        guard().beginInit(key)
        val nextProcess = OncePerProcess<CrashGuard>()
        assertTrue(nextProcess.get { CrashGuard(store, "0.1.0-1") }.isFailed(key))
    }

    @Test fun clearsSentinelOnSuccessAndResetsOnNewAppVersion() {
        val store = MemoryStore()
        val guard = CrashGuard(store, "0.1.0-1")
        val key = guard.keyFor("gemma-4-e2b", Accelerator.GPU)
        guard.beginInit(key)
        guard.markSuccess(key)
        assertFalse(guard.isFailed(key))

        guard.markFailed(key)
        assertTrue(guard.isFailed(key))

        // App upgrade clears stale failures so improved drivers/runtimes are retried.
        val upgraded = CrashGuard(store, "0.2.0-2")
        assertFalse(upgraded.isFailed(key))
    }

    @Test fun emulatorDefaultsToCpuAndDebugOverrideWins() {
        val guard = CrashGuard(MemoryStore(), "0.1.0-1")
        assertEquals(
            listOf(Accelerator.CPU),
            guard.candidateOrder("m", Accelerator.AUTO, isEmulator = true),
        )
        assertEquals(
            listOf(Accelerator.GPU, Accelerator.CPU),
            guard.candidateOrder("m", Accelerator.AUTO, isEmulator = false),
        )
        assertEquals(
            listOf(Accelerator.NPU, Accelerator.GPU, Accelerator.CPU),
            guard.candidateOrder("m", Accelerator.AUTO, isEmulator = false, debugOverride = Accelerator.NPU),
        )
    }
}
