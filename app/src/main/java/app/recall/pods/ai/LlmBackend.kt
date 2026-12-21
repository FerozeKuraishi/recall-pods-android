package app.recall.pods.ai

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.lastOrNull

enum class RuntimeKind(val label: String) {
    MLKIT_GENAI("Android AICore"),
    LITERT_LM("LiteRT-LM"),
    LOCAL_HTTP("Local Server"),
}

enum class Accelerator(val label: String) {
    AUTO("Auto"),
    NPU("NPU / TPU"),
    GPU("GPU"),
    CPU("CPU"),
}

enum class Compatibility(val label: String) {
    RECOMMENDED("Recommended"),
    COMPATIBLE("Compatible"),
    LOW_RAM("Tight on RAM"),
    UNSUPPORTED("Unsupported"),
}

/** Provider-neutral description of a local model or system/local-endpoint backend. */
data class ModelSpec(
    val id: String,
    val displayName: String,
    val provider: String,
    val runtime: RuntimeKind,
    val fileName: String? = null,
    val downloadUrl: String? = null,
    val sizeBytes: Long = 0L,
    val minRamMb: Int = 0,
    val contextTokens: Int = 4096,
    val licenseName: String = "",
    val licenseUrl: String = "",
    val sha256: String? = null,
    val notes: String = "",
    val requiresToken: Boolean = false,
) {
    val isFileBacked: Boolean get() = runtime == RuntimeKind.LITERT_LM && !fileName.isNullOrBlank()
}

data class CompletionRequest(
    val system: String,
    val prompt: String,
    val temperature: Double = 0.3,
    val maxOutputTokens: Int? = null,
    /** Hint that a smaller/faster local model can handle this step (e.g. query rewrite, map chunk). */
    val fast: Boolean = false,
)

sealed interface BackendStatus {
    data object Ready : BackendStatus
    data class NeedsDownload(val bytes: Long) : BackendStatus
    data class Unavailable(val reason: String) : BackendStatus
}

data class InferenceStats(
    val backendLabel: String,
    val charsPerSecond: Double,
    val elapsedMs: Long,
)

/**
 * Provider-agnostic local inference interface. App features (Discover, Summarizer, Ask) talk
 * only to this contract so Google, IBM, PrismML, or local-server runtimes are interchangeable.
 */
interface LlmBackend {
    val id: String
    val displayName: String
    val contextTokens: Int
    val activeAcceleratorLabel: String

    suspend fun status(): BackendStatus

    /** Emits cumulative cleaned text snapshots as generation progresses. */
    fun streamComplete(req: CompletionRequest): Flow<String>

    suspend fun unload()
}

suspend fun LlmBackend.complete(req: CompletionRequest): String =
    streamComplete(req).lastOrNull().orEmpty()

/**
 * Strips chain-of-thought blocks emitted by reasoning models across families
 * (Gemma, Qwen, DeepSeek, Granite, Bonsai). Safe to call on partial streaming buffers.
 */
fun cleanModelOutput(raw: String): String {
    val withoutClosed = raw
        .replace(Regex("(?is)<think>.*?</think>"), "")
        .replace(Regex("(?is)<thought>.*?</thought>"), "")
        .replace(Regex("(?is)^.*?</think>"), "")
        .replace(Regex("(?is)^.*?</thought>"), "")
    // While streaming, hide an open unclosed thinking block until the closing tag arrives.
    val openIdx = listOf(
        withoutClosed.indexOf("<think>", ignoreCase = true),
        withoutClosed.indexOf("<thought>", ignoreCase = true),
    ).filter { it >= 0 }.minOrNull()
    val visible = if (openIdx != null) withoutClosed.substring(0, openIdx) else withoutClosed
    return visible.trim()
}
