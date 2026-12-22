package app.recall.pods.ai

import android.os.SystemClock
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Zero-download system AI backend backed by Android AICore (Google Gemini Nano via ML Kit GenAI).
 * Safely reports [BackendStatus.Unavailable] on phones/emulators without AICore.
 */
class MlKitGenAiBackend(
    private val onStats: (InferenceStats) -> Unit = {},
) : LlmBackend {

    override val id: String = ModelCatalog.GEMINI_NANO_ID
    override val displayName: String = "Gemini Nano (System AI)"
    override val contextTokens: Int = 4096
    override val activeAcceleratorLabel: String = "Android AICore"

    private val lock = Mutex()
    private var client: GenerativeModel? = null

    private fun clientLocked(): GenerativeModel = client ?: Generation.getClient().also { client = it }

    override suspend fun status(): BackendStatus = lock.withLock {
        runCatching {
            when (clientLocked().checkStatus()) {
                FeatureStatus.AVAILABLE -> BackendStatus.Ready
                FeatureStatus.DOWNLOADABLE, FeatureStatus.DOWNLOADING -> BackendStatus.NeedsDownload(0L)
                else -> BackendStatus.Unavailable("Android AICore / Gemini Nano is not supported on this device.")
            }
        }.getOrElse { e ->
            BackendStatus.Unavailable("System AI unavailable: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    /**
     * Follows ML Kit's download until it ends. The lock is held only to get the client: the download can
     * stay open for hours while Android waits for wifi, charging and an idle phone, and [status] must
     * still answer meanwhile.
     */
    suspend fun downloadSystemModel(onProgress: (Long) -> Unit = {}): Boolean {
        val model = lock.withLock { clientLocked() }
        var ok = false
        model.download().collect { st ->
            when (st) {
                is DownloadStatus.DownloadProgress -> onProgress(st.totalBytesDownloaded)
                is DownloadStatus.DownloadCompleted -> ok = true
                is DownloadStatus.DownloadFailed -> throw IllegalStateException("System AI download failed: ${st.e.message}", st.e)
                else -> {}
            }
        }
        return ok
    }

    override fun streamComplete(req: CompletionRequest): Flow<String> = flow {
        lock.withLock {
            val model = clientLocked()
            val status = model.checkStatus()
            check(status == FeatureStatus.AVAILABLE) {
                "Gemini Nano (System AI) is not ready on this device (status=$status)."
            }
            val combined = if (req.system.isBlank()) req.prompt else "${req.system}\n\n${req.prompt}"
            val request = generateContentRequest(TextPart(combined)) {
                temperature = req.temperature.toFloat().coerceIn(0f, 1f)
                topK = 32
                candidateCount = 1
            }
            val startMs = SystemClock.elapsedRealtime()
            val raw = StringBuilder()
            model.generateContentStream(request).collect { chunk ->
                val text = chunk.candidates.firstOrNull()?.text.orEmpty()
                if (text.isNotEmpty()) {
                    raw.append(text)
                    val cleaned = cleanModelOutput(raw.toString())
                    if (cleaned.isNotEmpty()) emit(cleaned)
                }
            }
            val finalText = cleanModelOutput(raw.toString())
            val elapsed = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
            onStats(InferenceStats(activeAcceleratorLabel, finalText.length * 1000.0 / elapsed, elapsed))
        }
    }.flowOn(Dispatchers.Default)

    companion object {
        /** How often the model's status is checked while Android sets it up. */
        const val READY_CHECK_MS = 30_000L
    }

    override suspend fun unload() {
        lock.withLock {
            runCatching { client?.close() }
            client = null
        }
    }
}
