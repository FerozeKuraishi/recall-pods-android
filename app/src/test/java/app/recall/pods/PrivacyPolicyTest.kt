package app.recall.pods

import app.recall.pods.ai.ModelCatalog
import app.recall.pods.work.ModelDownloadWorker
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The bundled and published privacy policy must describe what the app does. */
class PrivacyPolicyTest {
    private val policy = listOf(File("../docs/legal/privacy-policy.md"), File("docs/legal/privacy-policy.md"))
        .first { it.isFile }.readText().replace(Regex("\\s+"), " ")

    @Test fun `the policy says logs hold error codes and not error messages`() {
        assertFalse(policy.contains("recent error messages"))
        assertTrue(policy.contains("recent error codes"))
        assertTrue(policy.contains("does not hold the text of error messages"))
    }

    @Test fun `the policy says a saved token is not sent while no model needs one`() {
        val sent = ModelCatalog.builtIn.filter { ModelDownloadWorker.downloadToken(it, "hf_saved") != null }
        assertTrue("These models now send a token, so the policy must say so: ${sent.map { it.id }}", sent.isEmpty())
        assertFalse(policy.contains("it is sent with the download"))
        assertTrue(policy.contains("A Hugging Face token you save is not sent"))
    }
}
