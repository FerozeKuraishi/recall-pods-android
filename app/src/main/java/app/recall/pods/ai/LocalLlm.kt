package app.recall.pods.ai

import android.content.Context
import java.io.File

/**
 * Compatibility facade over [AiRuntime] kept for existing references and scripts.
 */
object LocalLlm {
    const val MODEL_NAME = "gemma-4-E2B-it.litertlm"

    fun modelFile(context: Context): File = File(ModelCatalog.modelsDir(context), MODEL_NAME)

    suspend fun isReady(context: Context): Boolean = AiRuntime.isReady(context)

    suspend fun complete(context: Context, system: String, prompt: String, temperature: Double = 0.3): String =
        AiRuntime.complete(context, system, prompt, temperature)

    fun clean(raw: String): String = cleanModelOutput(raw)
}
