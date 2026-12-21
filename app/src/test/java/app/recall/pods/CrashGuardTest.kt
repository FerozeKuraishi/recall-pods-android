package app.recall.pods

import app.recall.pods.ai.Accelerator
import app.recall.pods.ai.CrashGuard
import app.recall.pods.ai.CrashGuardStore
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
