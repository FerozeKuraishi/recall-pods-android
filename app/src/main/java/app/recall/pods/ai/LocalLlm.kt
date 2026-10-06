package app.recall.pods.ai

import android.content.Context
import app.recall.pods.feed.Net
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The on-device language model (Gemma 4 E2B through LiteRT-LM). Nothing leaves the phone:
 * the model file is downloaded once from Hugging Face, then every call runs locally.
 */
object LocalLlm {
    const val MODEL_URL = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm"
    const val MODEL_NAME = "gemma-4-E2B-it.litertlm"
    private const val MAX_TOKENS = 8192

    private var engine: Engine? = null

    fun modelFile(context: Context) = File(File(context.filesDir, "models"), MODEL_NAME)
    fun isReady(context: Context) = modelFile(context).let { it.exists() && it.length() > 1_000_000_000L }

    suspend fun downloadModel(context: Context, onProgress: (Long, Long) -> Unit) = withContext(Dispatchers.IO) {
        Net.download(MODEL_URL, modelFile(context), onProgress)
    }

    @Synchronized
    private fun engine(context: Context): Engine {
        engine?.let { return it }
        val cache = File(context.cacheDir, "litertlm").apply { mkdirs() }.absolutePath
        val path = modelFile(context).absolutePath
        // GPU first; CPU is the safe fallback on any device where the GPU path is unavailable.
        val created = try {
            Engine(EngineConfig(modelPath = path, backend = Backend.GPU(), maxNumTokens = MAX_TOKENS, cacheDir = cache))
                .also { it.initialize() }
        } catch (_: Throwable) {
            Engine(EngineConfig(modelPath = path, backend = Backend.CPU(), maxNumTokens = MAX_TOKENS, cacheDir = cache))
                .also { it.initialize() }
        }
        engine = created
        return created
    }

    /** One stateless request: a fresh conversation each time so calls never leak into each other. */
    suspend fun complete(context: Context, system: String, prompt: String, temperature: Double = 0.3): String =
        withContext(Dispatchers.Default) {
            check(isReady(context)) { "The on-device model has not been downloaded yet" }
            val eng = engine(context)
            synchronized(eng) {
                eng.createConversation(
                    ConversationConfig(
                        systemInstruction = Contents.of(system),
                        samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = temperature),
                    ),
                ).use { conversation -> clean(conversation.sendMessage(prompt).toString()) }
            }
        }

    /** Removes any chain-of-thought block a reasoning model may emit. */
    fun clean(raw: String): String =
        raw.replace(Regex("(?s)<think>.*?</think>"), "").replace(Regex("(?s)^.*?</think>"), "").trim()
}
