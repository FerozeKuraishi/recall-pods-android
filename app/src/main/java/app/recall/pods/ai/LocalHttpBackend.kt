package app.recall.pods.ai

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

    private val client = noRedirects(Net.client.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS))

    override suspend fun status(): BackendStatus {
        val s = settingsProvider()
        if (s.localBaseUrl.isBlank()) return BackendStatus.Unavailable("Set a local server URL (e.g. http://127.0.0.1:11434).")
        // A saved address or key that the rules refuse is explained, never silently rewritten.
        ServerPolicy.problem(s.localBaseUrl, s.localApiKey, s.localApiKeyOrigin)?.let { return BackendStatus.Unavailable(it) }
        if (s.localModelName.isBlank()) return BackendStatus.Unavailable("Pick or enter a model served by Ollama / local server.")
        return BackendStatus.Ready
    }

    /** A copy fixed to the current settings, so every part of one job goes to the same server. */
    fun pinned(): LocalHttpBackend {
        val fixed = settingsProvider()
        return LocalHttpBackend({ fixed }, onStats)
    }

    override fun streamComplete(req: CompletionRequest): Flow<String> = flow {
        val s = settingsProvider()
        val target = ServerPolicy.target(s.localBaseUrl, s.localApiKey, s.localApiKeyOrigin)
        val base = target.baseUrl
        val chosenModel = if (req.fast && s.localFastModelName.isNotBlank()) s.localFastModelName else s.localModelName
        check(chosenModel.isNotBlank()) { "Configure Local Server URL and model name first." }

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
            .apply { target.apiKey?.let { header("Authorization", "Bearer $it") } }
            .build()

        val startMs = System.nanoTime() / 1_000_000
        val raw = StringBuilder()
        var lastEmitted = ""

        client.newCall(httpReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = runCatching { resp.body.string().take(300) }.getOrDefault("")
                throw IOException("Local server HTTP ${resp.code}: ${withoutKey(errBody, target.apiKey)}")
            }
            val contentType = resp.header("Content-Type").orEmpty()
            if (contentType.contains("text/event-stream", ignoreCase = true)) {
                val reader = SseReader()
                resp.body.charStream().buffered().useLines { lines ->
                    for (line in lines) {
                        val piece = reader.read(line)
                        if (piece.isNotEmpty()) {
                            raw.append(piece)
                            val cleaned = cleanModelOutput(raw.toString())
                            if (cleaned != lastEmitted && cleaned.isNotEmpty()) {
                                lastEmitted = cleaned
                                emit(cleaned)
                            }
                        }
                        if (reader.finished) break
                    }
                }
                // A connection that closes mid-answer must not pass for a finished one.
                if (!reader.finished) throw IOException("The server stopped before the answer was finished.")
            } else {
                val body = resp.body.string()
                val text = parseNonStreamingContent(body)
                raw.append(text)
            }
        }

        val finalText = cleanModelOutput(raw.toString())
        if (finalText != lastEmitted) emit(finalText)
        val elapsed = (System.nanoTime() / 1_000_000 - startMs).coerceAtLeast(1L)
        onStats(InferenceStats("Local HTTP ($chosenModel)", finalText.length * 1000.0 / elapsed, elapsed))
    }.flowOn(Dispatchers.IO)

    override suspend fun unload() { /* Stateless HTTP client; nothing held in RAM. */ }

    /** Reads OpenAI-style SSE lines and records whether the server said the answer was complete. */
    internal class SseReader {
        var finished = false
            private set

        /** The text in [line], or "" for comments, keep-alives and anything after the end. */
        fun read(line: String): String {
            if (finished) return ""
            val trimmed = line.trim()
            if (!trimmed.startsWith("data:")) return ""
            val data = trimmed.removePrefix("data:").trim()
            if (data == "[DONE]") { finished = true; return "" }
            if (hasFinishReason(data)) finished = true
            return parseSseDelta(data)
        }
    }

    companion object {
        private val probeClient = noRedirects(Net.client.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS))

        /**
         * Model traffic never follows redirects: a redirect could carry the key or the episode text
         * to another server, or from https to http. The server's own address must be entered.
         */
        private fun noRedirects(b: okhttp3.OkHttpClient.Builder) = b.followRedirects(false).followSslRedirects(false).build()

        private fun withoutKey(text: String, key: String?) = if (key.isNullOrEmpty()) text else text.replace(key, "•••")

        /**
         * Probes an Ollama (`/api/tags`) or OpenAI-compatible (`/v1/models`) server and returns
         * available chat models (filtering pure embedding models out of the chat picker).
         */
        suspend fun fetchModels(baseUrl: String, apiKey: String, keyOrigin: String): List<String> = withContext(Dispatchers.IO) {
            val target = ServerPolicy.target(baseUrl, apiKey, keyOrigin)
            val base = target.baseUrl
            val ollamaReq = Request.Builder().url("$base/api/tags")
                .apply { target.apiKey?.let { header("Authorization", "Bearer $it") } }
                .build()
            runCatching {
                probeClient.newCall(ollamaReq).execute().use { r ->
                    if (r.isSuccessful) parseOllamaTags(r.body.string()) else emptyList()
                }
            }.getOrDefault(emptyList()).ifEmpty {
                val oaiReq = Request.Builder().url("$base/v1/models")
                    .apply { target.apiKey?.let { header("Authorization", "Bearer $it") } }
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

        /** True when an SSE chunk carries a finish_reason, which ends the answer as [DONE] does. */
        internal fun hasFinishReason(json: String): Boolean = runCatching {
            val choice = JSONObject(json).optJSONArray("choices")?.optJSONObject(0) ?: return false
            choice.has("finish_reason") && !choice.isNull("finish_reason") && choice.optString("finish_reason").isNotBlank()
        }.getOrDefault(false)

        internal fun parseNonStreamingContent(json: String): String = runCatching {
            val choices = JSONObject(json).optJSONArray("choices") ?: return ""
            if (choices.length() == 0) return ""
            choices.getJSONObject(0).optJSONObject("message")?.optString("content").orEmpty()
        }.getOrDefault("")
    }
}
