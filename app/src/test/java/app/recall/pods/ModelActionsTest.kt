package app.recall.pods

import app.recall.pods.ai.BackendStatus
import app.recall.pods.ai.Compatibility
import app.recall.pods.ai.ModelCatalog
import app.recall.pods.ai.ModelSpec
import app.recall.pods.ai.RuntimeKind
import app.recall.pods.ui.ModelAction
import app.recall.pods.ui.ModelState
import app.recall.pods.ui.modelUi
import app.recall.pods.ui.switchAfterDownload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelActionsTest {
    private val file = ModelSpec("file", "File model", "Test", RuntimeKind.LITERT_LM, fileName = "m.litertlm",
        downloadUrl = "https://example.com/m", sizeBytes = 1000)
    private val system = ModelSpec("system", "System AI", "Test", RuntimeKind.MLKIT_GENAI)
    private val http = ModelSpec("http", "Server", "Test", RuntimeKind.LOCAL_HTTP)

    private fun state(
        spec: ModelSpec = file, selected: Boolean = false, installed: Boolean = false,
        compatibility: Compatibility = Compatibility.COMPATIBLE, status: BackendStatus? = null,
        download: String? = null, systemDownloading: Boolean = false,
    ) = modelUi(ModelState(spec, selected, installed, compatibility, status, download, systemDownloading))

    @Test fun `only the downloading model shows progress and pause`() {
        val own = state(download = "file")
        assertTrue(own.progress)
        assertEquals(ModelAction.PAUSE, own.primary)

        val other = state(selected = true, download = "other")
        assertFalse(other.progress)
        assertNull(other.primary)
        assertTrue(other.note!!.contains("Another model is downloading"))
    }

    @Test fun `switching away mid-download leaves an installed model usable`() {
        val ui = state(installed = true, download = "other")
        assertEquals(ModelAction.USE, ui.primary)
        assertFalse(ui.progress)
    }

    @Test fun `system download shows progress without pause`() {
        val ui = state(system, systemDownloading = true)
        assertTrue(ui.progress)
        assertNull(ui.primary)
        assertFalse(state(file, systemDownloading = true).progress)
        assertFalse(state(system, download = "file").progress)
    }

    @Test fun `unsupported gives a reason and no use or download`() {
        val ui = state(system, compatibility = Compatibility.UNSUPPORTED, status = BackendStatus.Unavailable("No system AI here."))
        assertEquals("No system AI here. Choose another provider.", ui.note)
        assertNull(ui.primary)
        assertNull(ui.secondary)
        assertEquals(ModelAction.DELETE, state(installed = true, compatibility = Compatibility.UNSUPPORTED).secondary)
    }

    @Test fun `tight memory warns before download and before use`() {
        val missing = state(compatibility = Compatibility.LOW_RAM)
        assertEquals(ModelAction.DOWNLOAD, missing.primary)
        assertTrue(missing.note!!.contains("not have enough memory"))
        assertTrue(state(installed = true, compatibility = Compatibility.LOW_RAM).note!!.contains("not have enough memory"))
    }

    @Test fun `missing file downloads or imports`() {
        assertEquals(ModelAction.DOWNLOAD, state().primary)
        assertEquals(ModelAction.IMPORT, state(file.copy(downloadUrl = null)).primary)
        assertEquals(ModelAction.IMPORT, state(file.copy(downloadUrl = null), download = "other").primary)
    }

    @Test fun `a server is configured and never ready`() {
        val chosen = state(http, selected = true, status = BackendStatus.Ready)
        assertEquals("Selected · configured", chosen.label)
        assertEquals(ModelAction.CONFIGURE, chosen.primary)
        assertEquals(ModelAction.CONFIGURE, state(http).primary)
        assertEquals("Selected", state(http, selected = true, status = BackendStatus.Unavailable("Pick a model.")).label)
    }

    @Test fun `system ai follows its real status`() {
        assertEquals(ModelAction.USE, state(system, status = BackendStatus.Ready).primary)
        assertNull(state(system, selected = true, status = BackendStatus.Ready).primary)
        assertEquals(ModelAction.SETUP_SYSTEM, state(system, status = BackendStatus.NeedsDownload(0)).primary)
    }

    @Test fun `installed file can be used or deleted`() {
        val idle = state(installed = true)
        assertNull(idle.label)
        assertEquals(ModelAction.USE, idle.primary)
        assertEquals(ModelAction.DELETE, idle.secondary)

        val chosen = state(selected = true, installed = true, status = BackendStatus.Ready)
        assertEquals("Selected · ready", chosen.label)
        assertNull(chosen.primary)
        assertEquals(ModelAction.DELETE, chosen.secondary)
    }

    @Test fun `a selected file that is missing is never called ready`() {
        val ui = state(selected = true, status = BackendStatus.NeedsDownload(1000))
        assertEquals("Selected", ui.label)
        assertEquals(ModelAction.DOWNLOAD, ui.primary)
    }

    @Test fun `queued with WAIT_FOR_WIFI shows wifi note and settings action`() {
        val ui = modelUi(ModelState(file, false, false, Compatibility.COMPATIBLE, null, "file", false,
            downloadQueued = true, network = app.recall.pods.policy.NetworkDecision.WAIT_FOR_WIFI))
        assertTrue(ui.note!!.startsWith("Waiting for unmetered Wi-Fi"))
        assertEquals(ModelAction.PAUSE, ui.primary)
        assertEquals(ModelAction.DOWNLOAD_SETTINGS, ui.secondary)
        assertFalse(ui.progress)
    }

    @Test fun `queued with WAIT_FOR_CONNECTION shows offline note and no secondary`() {
        val ui = modelUi(ModelState(file, false, false, Compatibility.COMPATIBLE, null, "file", false,
            downloadQueued = true, network = app.recall.pods.policy.NetworkDecision.WAIT_FOR_CONNECTION))
        assertTrue(ui.note!!.startsWith("Offline"))
        assertEquals(ModelAction.PAUSE, ui.primary)
        assertNull(ui.secondary)
    }

    @Test fun `queued with ALLOWED shows queued note and progress`() {
        val ui = modelUi(ModelState(file, false, false, Compatibility.COMPATIBLE, null, "file", false,
            downloadQueued = true, network = app.recall.pods.policy.NetworkDecision.ALLOWED))
        assertTrue(ui.note!!.startsWith("Queued"))
        assertEquals(ModelAction.PAUSE, ui.primary)
        assertTrue(ui.progress)
    }

    @Test fun `running download shows downloading note`() {
        val ui = modelUi(ModelState(file, false, false, Compatibility.COMPATIBLE, null, "file", false,
            downloadQueued = false, network = app.recall.pods.policy.NetworkDecision.ALLOWED))
        assertTrue(ui.note!!.contains("Downloading"))
        assertEquals(ModelAction.PAUSE, ui.primary)
        assertTrue(ui.progress)
    }

    @Test fun `partial bytes on not-installed model shows paused note and download action`() {
        val ui = modelUi(ModelState(file, false, false, Compatibility.COMPATIBLE, null, null, false,
            downloadQueued = false, network = app.recall.pods.policy.NetworkDecision.ALLOWED, partialBytes = 1_000_000))
        assertEquals(ModelAction.DOWNLOAD, ui.primary)
        assertTrue(ui.note!!.contains("Paused at"))
    }

    @Test fun `a download being checked shows progress and offers no pause`() {
        val verifying = modelUi(ModelState(file, false, false, Compatibility.COMPATIBLE, null, "file", false, verifying = true))
        assertTrue(verifying.progress)
        assertNull(verifying.primary)
        assertTrue(verifying.note!!.contains("Checking the download"))

        val otherVerifying = modelUi(ModelState(file, false, false, Compatibility.COMPATIBLE, null, "other", false, verifying = true))
        assertTrue(otherVerifying.note!!.contains("Another model is downloading"))
    }

    @Test fun `the 350M row offers Download then Use`() {
        val spec = ModelCatalog.builtIn.first { it.id == ModelCatalog.GRANITE_4_350M_ID }
        assertEquals(ModelAction.DOWNLOAD, state(spec).primary)

        val installed = state(spec, installed = true)
        assertEquals(ModelAction.USE, installed.primary)
        assertEquals(ModelAction.DELETE, installed.secondary)

        val chosen = state(spec, selected = true, installed = true, status = BackendStatus.Ready)
        assertEquals("Selected · ready", chosen.label)
        assertNull(chosen.primary)
    }

    @Test fun `the 1B row stays import-only`() {
        val spec = ModelCatalog.builtIn.first { it.id == ModelCatalog.GRANITE_4_1B_ID }
        assertEquals(ModelAction.IMPORT, state(spec).primary)
        assertEquals(ModelAction.IMPORT, state(spec, download = ModelCatalog.GRANITE_4_350M_ID).primary)
    }

    @Test fun `another active download blocks a second one`() {
        val spec = ModelCatalog.builtIn.first { it.id == ModelCatalog.GRANITE_4_350M_ID }
        val ui = state(spec, download = ModelCatalog.GEMMA_4_E2B_ID)
        assertNull(ui.primary)
        assertFalse(ui.progress)
        assertTrue(ui.note!!.contains("Another model is downloading"))
    }

    @Test fun `an unavailable runtime offers neither download nor use`() {
        val spec = ModelCatalog.builtIn.first { it.id == ModelCatalog.GRANITE_4_350M_ID }
        val ui = state(spec, compatibility = Compatibility.UNSUPPORTED, status = BackendStatus.Unavailable("No LiteRT-LM on this phone."))
        assertNull(ui.primary)
        assertTrue(ui.note!!.contains("No LiteRT-LM on this phone."))
    }

    @Test fun `an imported file can be used or deleted and never downloaded`() {
        val imported = ModelSpec("imported:x.litertlm", "x", "Imported · LiteRT-LM", RuntimeKind.LITERT_LM,
            fileName = "x.litertlm", sizeBytes = 50_000_000)
        val installed = state(imported, installed = true)
        assertEquals(ModelAction.USE, installed.primary)
        assertEquals(ModelAction.DELETE, installed.secondary)
        assertEquals(ModelAction.IMPORT, state(imported).primary)
    }

    @Test fun `a working model is never replaced after a download`() {
        assertFalse(switchAfterDownload(activeReady = true, downloadedVerified = true))
        assertTrue(switchAfterDownload(activeReady = false, downloadedVerified = true))
        assertFalse(switchAfterDownload(activeReady = false, downloadedVerified = false))
        assertFalse(switchAfterDownload(activeReady = true, downloadedVerified = false))
    }
}
