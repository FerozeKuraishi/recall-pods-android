package app.recall.pods.ai

import android.os.SystemClock
import app.recall.pods.feed.Net
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Local OpenAI-compatible HTTP backend (e.g. `http://127.0.0.1:11434` for Ollama via `adb reverse`,
 * Termux running a PrismML Bonsai `llama-server`, LM Studio, or any local/LAN inference daemon).
 */
class LocalHttpBackend(
    private val settingsProvider: () -> AiSettings,
    private val onStats: (InferenceStats) -> Unit = {},
) : LlmBackend {

    override val id: String = ModelCatalog.LOCAL_HTTP_ID
    override val displayName: String
        get() = settingsProvider().localModelName.ifBlank { "Local Server" }.let { "Ollama / Local ($it)" }
    override val contextTokens: Int = 8192
    override val activeAcceleratorLabel: String
        get() = settingsProvider().localBaseUrl

    private val client = Net.client.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .build()

    override suspend fun status(): BackendStatus {
        val s = settingsProvider()
        if (s.localBaseUrl.isBlank()) return BackendStatus.Unavailable("Set a local server URL (e.g. http://127.0.0.1:11434).")
        if (s.localModelName.isBlank()) return BackendStatus.Unavailable("Pick or enter a model served by Ollama / local server.")
        return BackendStatus.Ready
    }

    override fun streamComplete(req: CompletionRequest): Flow<String> = flow {
        val s = settingsProvider()
        val base = s.localBaseUrl.trim().trimEnd('/')
        val chosenModel = if (req.fast && s.localFastModelName.isNotBlank()) s.localFastModelName else s.localModelName
        check(base.isNotBlank() && chosenModel.isNotBlank()) { "Configure Local Server URL and model name first." }

        val messages = JSONArray().apply {
            if (req.system.isNotBlank()) put(JSONObject().put("role", "system").put("content", req.system))
            put(JSONObject().put("role", "user").put("content", req.prompt))
        }
        val payload = JSONObject()
            .put("model", chosenModel)
            .put("messages", messages)
            .put("temperature", req.temperature)
            .put("stream", true)
            .apply { req.maxOutputTokens?.let { put("max_tokens", it) } }

        val httpReq = Request.Builder()
            .url("$base/v1/chat/completions")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .apply { if (s.localApiKey.isNotBlank()) header("Authorization", "Bearer ${s.localApiKey}") }
            .build()

        val startMs = SystemClock.elapsedRealtime()
        val raw = StringBuilder()
        var lastEmitted = ""

        client.newCall(httpReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = runCatching { resp.body.string().take(300) }.getOrDefault("")
                throw IOException("Local server HTTP ${resp.code}: $errBody")
            }
            val contentType = resp.header("Content-Type").orEmpty()
            if (contentType.contains("text/event-stream", ignoreCase = true)) {
                resp.body.charStream().buffered().useLines { lines ->
                    for (line in lines) {
                        val trimmed = line.trim()
                        if (!trimmed.startsWith("data:")) continue
                        val data = trimmed.removePrefix("data:").trim()
                        if (data == "[DONE]") break
                        val piece = parseSseDelta(data)
                        if (piece.isNotEmpty()) {
                            raw.append(piece)
                            val cleaned = cleanModelOutput(raw.toString())
                            if (cleaned != lastEmitted && cleaned.isNotEmpty()) {
                                lastEmitted = cleaned
                                emit(cleaned)
                            }
                        }
                    }
                }
            } else {
                val body = resp.body.string()
                val text = parseNonStreamingContent(body)
                raw.append(text)
            }
        }

        val finalText = cleanModelOutput(raw.toString())
        if (finalText != lastEmitted) emit(finalText)
        val elapsed = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
        onStats(InferenceStats("Local HTTP ($chosenModel)", finalText.length * 1000.0 / elapsed, elapsed))
    }.flowOn(Dispatchers.IO)

    override suspend fun unload() { /* Stateless HTTP client; nothing held in RAM. */ }

    companion object {
        private val probeClient = Net.client.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()

        /**
         * Probes an Ollama (`/api/tags`) or OpenAI-compatible (`/v1/models`) server and returns
         * available chat models (filtering pure embedding models out of the chat picker).
         */
        suspend fun fetchModels(baseUrl: String, apiKey: String = ""): List<String> = withContext(Dispatchers.IO) {
            val base = baseUrl.trim().trimEnd('/')
            check(base.isNotBlank()) { "Enter a server URL first." }
            val ollamaReq = Request.Builder().url("$base/api/tags")
                .apply { if (apiKey.isNotBlank()) header("Authorization", "Bearer ${apiKey.trim()}") }
                .build()
            runCatching {
                probeClient.newCall(ollamaReq).execute().use { r ->
                    if (r.isSuccessful) parseOllamaTags(r.body.string()) else emptyList()
                }
            }.getOrDefault(emptyList()).ifEmpty {
                val oaiReq = Request.Builder().url("$base/v1/models")
                    .apply { if (apiKey.isNotBlank()) header("Authorization", "Bearer ${apiKey.trim()}") }
                    .build()
                probeClient.newCall(oaiReq).execute().use { r ->
                    if (!r.isSuccessful) throw IOException("Server returned HTTP ${r.code}")
                    parseOpenAiModels(r.body.string())
                }
            }
        }

        internal fun parseOllamaTags(json: String): List<String> = runCatching {
            val arr = JSONObject(json).optJSONArray("models") ?: return emptyList()
            (0 until arr.length())
                .mapNotNull { arr.optJSONObject(it)?.optString("name")?.takeIf(String::isNotBlank) }
                .filterNot { isEmbeddingModelName(it) }
                .distinct()
        }.getOrDefault(emptyList())

        internal fun parseOpenAiModels(json: String): List<String> = runCatching {
            val arr = JSONObject(json).optJSONArray("data") ?: return emptyList()
            (0 until arr.length())
                .mapNotNull { arr.optJSONObject(it)?.optString("id")?.takeIf(String::isNotBlank) }
                .filterNot { isEmbeddingModelName(it) }
                .distinct()
        }.getOrDefault(emptyList())

        private fun isEmbeddingModelName(name: String): Boolean {
            val lower = name.lowercase()
            return lower.contains("embed") || lower.contains("bge-") || lower.contains("e5-")
        }

        internal fun parseSseDelta(json: String): String = runCatching {
            val choices = JSONObject(json).optJSONArray("choices") ?: return ""
            if (choices.length() == 0) return ""
            val choice = choices.getJSONObject(0)
            choice.optJSONObject("delta")?.optString("content").orEmpty()
                .ifEmpty { choice.optJSONObject("message")?.optString("content").orEmpty() }
        }.getOrDefault("")

        internal fun parseNonStreamingContent(json: String): String = runCatching {
            val choices = JSONObject(json).optJSONArray("choices") ?: return ""
            if (choices.length() == 0) return ""
            choices.getJSONObject(0).optJSONObject("message")?.optString("content").orEmpty()
        }.getOrDefault("")
    }
}
