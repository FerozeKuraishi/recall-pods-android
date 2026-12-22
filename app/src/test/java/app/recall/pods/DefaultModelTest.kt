package app.recall.pods

import app.recall.pods.ai.AiSettings
import app.recall.pods.ai.ModelCatalog
import app.recall.pods.ai.shouldDefaultToSystemAi
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A phone with Gemini Nano ready starts with it, without overriding anyone's choice or download. */
class DefaultModelTest {
    private val fresh = AiSettings()

    private fun decide(
        settings: AiSettings = fresh, ready: Boolean = true, installed: Boolean = false, downloading: Boolean = false,
    ) = shouldDefaultToSystemAi(settings, ready, installed, downloading)

    @Test fun aNewInstallWithGeminiNanoReadyStartsWithIt() = assertTrue(decide())

    @Test fun geminiNanoThatIsNotReadyLeavesTheDefault() = assertFalse(decide(ready = false))

    @Test fun aSavedChoiceIsNeverChanged() {
        assertFalse(decide(fresh.copy(modelChosen = true)))
        assertFalse(decide(fresh.copy(selectedModelId = ModelCatalog.LOCAL_HTTP_ID, modelChosen = true)))
    }

    @Test fun aDownloadedOrDownloadingDefaultIsKept() {
        assertFalse(decide(installed = true))
        assertFalse(decide(downloading = true))
    }

    @Test fun onlyTheBuiltInDefaultIsReplaced() {
        assertFalse(decide(fresh.copy(selectedModelId = ModelCatalog.GEMMA_4_E4B_ID)))
        assertFalse(decide(fresh.copy(selectedModelId = ModelCatalog.GEMINI_NANO_ID)))
    }
}
