package app.recall.pods

import app.recall.pods.ai.BackendStatus
import app.recall.pods.ai.Compatibility
import app.recall.pods.ai.ModelSpec
import app.recall.pods.ai.RuntimeKind
import app.recall.pods.ai.awaitSystemModel
import app.recall.pods.ui.ModelAction
import app.recall.pods.ui.ModelState
import app.recall.pods.ui.modelUi
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gemini Nano's setup must end when the model is ready, even if ML Kit's download never says so. */
class SystemModelWaitTest {
    @Test fun aDownloadThatNeverReportsBackEndsWhenTheModelIsReady() = runBlocking {
        val checks = AtomicInteger()
        var downloadCancelled = false
        val ready = withTimeout(5_000) {
            awaitSystemModel(
                download = {
                    try { awaitCancellation() } catch (e: CancellationException) { downloadCancelled = true; throw e }
                },
                isReady = { checks.incrementAndGet() >= 3 },
                everyMs = 10,
            )
        }
        assertTrue(ready)
        assertEquals(3, checks.get())
        assertTrue("the waiting download is stopped", downloadCancelled)
    }

    @Test fun aDownloadThatFinishesIsReadyAtOnce() = runBlocking {
        val checks = AtomicInteger()
        assertTrue(awaitSystemModel(download = { true }, isReady = { checks.incrementAndGet(); false }, everyMs = 60_000))
        assertEquals(0, checks.get())
    }

    @Test fun aDownloadThatEndsWithoutCompletingStillCountsAReadyModel() = runBlocking {
        assertTrue(awaitSystemModel(download = { false }, isReady = { true }, everyMs = 60_000))
        assertFalse(awaitSystemModel(download = { false }, isReady = { false }, everyMs = 60_000))
    }

    @Test fun aFailedDownloadStillFails() {
        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                awaitSystemModel(
                    download = { delay(20); throw IllegalStateException("System AI download failed: no space") },
                    isReady = { false },
                    everyMs = 5,
                )
            }
        }
    }

    @Test fun aReadyModelIsNotShownAsSettingUp() {
        val system = ModelSpec("system", "System AI", "Test", RuntimeKind.MLKIT_GENAI)
        fun ui(status: BackendStatus) = modelUi(ModelState(system, true, false, Compatibility.COMPATIBLE, status, null, systemDownloading = true))
        val waiting = ui(BackendStatus.NeedsDownload(0L))
        assertTrue(waiting.progress)
        assertEquals("Android is setting this up. It continues in the background.", waiting.note)
        val ready = ui(BackendStatus.Ready)
        assertFalse(ready.progress)
        assertEquals("Selected · ready", ready.label)
        assertFalse(ready.primary == ModelAction.SETUP_SYSTEM)
    }
}
