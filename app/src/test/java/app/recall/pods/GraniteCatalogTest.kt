package app.recall.pods

import app.recall.pods.ai.BackendStatus
import app.recall.pods.ai.Compatibility
import app.recall.pods.ai.ModelCatalog
import app.recall.pods.ai.ModelSpec
import app.recall.pods.ai.RuntimeKind
import app.recall.pods.ai.openFailureMessage
import app.recall.pods.feed.Net
import app.recall.pods.ui.ModelAction
import app.recall.pods.ui.ModelState
import app.recall.pods.ui.modelUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.file.Files
import kotlin.concurrent.thread

class GraniteCatalogTest {

    private val spec350m: ModelSpec = ModelCatalog.builtIn.first { it.id == ModelCatalog.GRANITE_4_350M_ID }
    private val spec1b: ModelSpec = ModelCatalog.builtIn.first { it.id == ModelCatalog.GRANITE_4_1B_ID }

    @Test fun granite350mEntryHasCorrectMetadata() {
        assertEquals("ibm-granite-4-350m", spec350m.id)
        assertEquals("granite-4.0-350m.litertlm", spec350m.fileName)
        assertEquals(
            "https://huggingface.co/litert-community/granite-4.0-350m-litert-lm/resolve/6f1e9bce89b174930a79de82d0dcdede708f8c34/granite-4.0-350m_q8_ekv1280.litertlm",
            spec350m.downloadUrl,
        )
        assertEquals(468_209_584L, spec350m.sizeBytes)
        assertEquals("c8e9a29493f62b7c44461fb36980987c4c1454c75e95f57ba0539a8edc9dce76", spec350m.sha256)
        assertEquals(1280, spec350m.contextTokens)
        assertEquals("Apache-2.0", spec350m.licenseName)
        assertTrue(spec350m.notes.contains("litert-community"))
    }

    @Test fun granite1bEntryHasNoDownloadUrl() {
        assertNull(spec1b.downloadUrl)
    }

    @Test fun modelUiOffersDownloadForUninstalled350m() {
        val state = ModelState(
            spec = spec350m,
            selected = false,
            installed = false,
            compatibility = Compatibility.RECOMMENDED,
            status = null,
            fileDownloadId = null,
            systemDownloading = false,
        )
        assertEquals(ModelAction.DOWNLOAD, modelUi(state).primary)
    }

    @Test fun modelUiOffersUseAndDeleteForInstalled350m() {
        val state = ModelState(
            spec = spec350m,
            selected = false,
            installed = true,
            compatibility = Compatibility.RECOMMENDED,
            status = BackendStatus.Ready,
            fileDownloadId = null,
            systemDownloading = false,
        )
        val ui = modelUi(state)
        assertEquals(ModelAction.USE, ui.primary)
        assertEquals(ModelAction.DELETE, ui.secondary)
        assertFalse("No DOWNLOAD should be offered", ui.primary == ModelAction.DOWNLOAD || ui.secondary == ModelAction.DOWNLOAD)
    }

    @Test fun markersTrackFileChanges() {
        val dir = Files.createTempDirectory("recall-markers").toFile()
        try {
            val spec = spec350m.copy(sizeBytes = 3, sha256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
            val file = File(dir, "model.litertlm")
            file.writeText("abc")

            // No marker yet → not verified
            assertFalse(ModelCatalog.isVerified(file, spec))

            // After markVerified → verified
            ModelCatalog.markVerified(file, spec.sha256!!)
            assertTrue(ModelCatalog.isVerified(file, spec))

            // Changing lastModified voids the marker
            file.setLastModified(file.lastModified() - 10_000)
            assertFalse(ModelCatalog.isVerified(file, spec))

            // Re-mark, then change content (length changes) → not verified
            ModelCatalog.markVerified(file, spec.sha256!!)
            file.writeText("abcd")
            assertFalse(ModelCatalog.isVerified(file, spec))

            // A spec with sha256 = null is never verified
            val noShaSpec = spec.copy(sha256 = null)
            ModelCatalog.markVerified(file, spec.sha256!!)
            assertFalse(ModelCatalog.isVerified(file, noShaSpec))

            // clearVerified removes the marker
            assertTrue(ModelCatalog.verifiedMarker(file).exists())
            ModelCatalog.clearVerified(file)
            assertFalse(ModelCatalog.verifiedMarker(file).exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun verifyNowChecksContentAndSize() {
        val dir = Files.createTempDirectory("recall-verify").toFile()
        try {
            val spec = spec350m.copy(sizeBytes = 3, sha256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")

            // Correct content, no marker → verifyNow returns true and leaves a marker
            val good = File(dir, "good.litertlm")
            good.writeText("abc")
            assertTrue(ModelCatalog.verifyNow(good, spec))
            assertTrue(ModelCatalog.isVerified(good, spec))

            // Right size, wrong content → verifyNow returns false, no marker
            val wrongContent = File(dir, "wrong.litertlm")
            wrongContent.writeText("abd")
            assertFalse(ModelCatalog.verifyNow(wrongContent, spec))
            assertFalse(ModelCatalog.isVerified(wrongContent, spec))

            // Wrong size → verifyNow returns false
            val wrongSize = File(dir, "short.litertlm")
            wrongSize.writeText("ab")
            assertFalse(ModelCatalog.verifyNow(wrongSize, spec))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun openFailureMessageVariesByVerifiedAndDownloadUrl() {
        // Not verified, has downloadUrl → "download it again"
        val msg1 = openFailureMessage(spec350m, verified = false)
        assertTrue(msg1, msg1.contains("download it again"))

        // Not verified, no downloadUrl (imported) → "Import it again"
        val imported = spec350m.copy(downloadUrl = null)
        val msg2 = openFailureMessage(imported, verified = false)
        assertTrue(msg2, msg2.contains("Import it again"))

        // Verified → starts with display name and "closed the app"
        val msg3 = openFailureMessage(spec350m, verified = true)
        assertTrue(msg3, msg3.startsWith("IBM Granite 4.0 350M closed the app"))
    }

    @Test fun truncatedDownloadThrowsIOExceptionAndLeavesNoFile() {
        val dir = Files.createTempDirectory("recall-truncated").toFile()
        ServerSocket(0, 5, InetAddress.getLoopbackAddress()).use { server ->
            thread(isDaemon = true) {
                runCatching {
                    server.accept().use { socket ->
                        val request = socket.getInputStream().bufferedReader()
                        while (!request.readLine().isNullOrEmpty()) { /* skip headers */ }
                        socket.getOutputStream().apply {
                            write("HTTP/1.1 200 OK\r\nContent-Length: 3\r\nConnection: close\r\n\r\nab".toByteArray())
                            flush()
                        }
                    }
                }
            }
            try {
                val url = "http://127.0.0.1:${server.localPort}/model"
                val dest = File(dir, "model.litertlm")
                assertThrows(IOException::class.java) {
                    Net.download(url, dest, expectedSha256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
                }
                assertFalse(dest.exists())
            } finally {
                dir.deleteRecursively()
            }
        }
    }
}
