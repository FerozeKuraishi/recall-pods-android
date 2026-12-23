package app.recall.pods.ai

import android.content.Context
import android.os.SystemClock
import app.recall.pods.BuildConfig
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * LiteRT-LM backend supporting any `.litertlm` bundle (Google Gemma 4, IBM Granite, Qwen, imported).
 * Uses [CrashGuard] for safe native accelerator fallback, streams tokens, and unloads after idle time.
 */
class LiteRtLmBackend(
    private val context: Context,
    private val spec: ModelSpec,
    private val preferredAccelerator: () -> Accelerator,
    private val crashGuard: CrashGuard,
    private val onStats: (InferenceStats) -> Unit = {},
) : LlmBackend {

    override val id: String = spec.id
    override val displayName: String = spec.displayName
    override val contextTokens: Int
        get() = DeviceProfiler.contextBudget(DeviceProfiler.inspect(context), spec)

    @Volatile
    override var activeAcceleratorLabel: String = "Not loaded"
        private set

    private val lock = Mutex()
    private val idleScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var engine: Engine? = null
    private var loadedModelPath: String? = null
    private var loadedAccelerator: Accelerator? = null
    private var idleJob: Job? = null

    override suspend fun status(): BackendStatus {
        val facts = DeviceProfiler.inspect(context)
        if (!facts.supportsLiteRtLm) {
            return BackendStatus.Unavailable("LiteRT-LM requires a 64-bit device (arm64-v8a or x86_64); this device is ${facts.primaryAbi}.")
        }
        return if (ModelCatalog.isDownloaded(context, spec)) {
            val file = ModelCatalog.fileFor(context, spec)
            if (file != null && crashGuard.isFailed(openKey(file))) BackendStatus.Unavailable(openFailureMessage(spec, ModelCatalog.isVerified(file, spec)))
            else BackendStatus.Ready
        } else if (spec.downloadUrl != null) {
            BackendStatus.NeedsDownload(spec.sizeBytes)
        } else {
            BackendStatus.Unavailable("Import ${spec.fileName ?: "a .litertlm file"} from storage to use ${spec.displayName}.")
        }
    }

    override fun streamComplete(req: CompletionRequest): Flow<String> = flow {
        val file = ModelCatalog.fileFor(context, spec)
        check(file != null && ModelCatalog.isDownloaded(context, spec)) {
            "${spec.displayName} is not downloaded yet."
        }
        idleJob?.cancel()
        lock.withLock {
            val eng = ensureEngineLocked(file)
            val startMs = SystemClock.elapsedRealtime()
            val raw = StringBuilder()
            var lastEmitted = ""
            eng.createConversation(
                ConversationConfig(
                    systemInstruction = Contents.of(req.system),
                    samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = req.temperature),
                ),
            ).use { conversation ->
                conversation.sendMessageAsync(req.prompt).collect { chunk ->
                    raw.append(chunk.toString())
                    val cleaned = cleanModelOutput(raw.toString())
                    if (cleaned != lastEmitted && cleaned.isNotEmpty()) {
                        lastEmitted = cleaned
                        emit(cleaned)
                    }
                }
            }
            val finalText = cleanModelOutput(raw.toString())
            if (finalText != lastEmitted) emit(finalText)
            val elapsed = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
            onStats(InferenceStats(activeAcceleratorLabel, finalText.length * 1000.0 / elapsed, elapsed))
        }
        scheduleIdleUnload()
    }.flowOn(Dispatchers.Default)

    override suspend fun unload() {
        idleJob?.cancel()
        idleJob = null
        lock.withLock {
            runCatching { engine?.close() }
            engine = null
            loadedModelPath = null
            loadedAccelerator = null
            activeAcceleratorLabel = "Unloaded"
        }
    }

    private fun scheduleIdleUnload() {
        idleJob?.cancel()
        idleJob = idleScope.launch {
            delay(IDLE_UNLOAD_MS)
            unload()
        }
    }

    private fun ensureEngineLocked(file: File): Engine {
        val facts = DeviceProfiler.inspect(context)
        val debugOverride = readDebugBackendOverride()
        val candidates = crashGuard.candidateOrder(spec.id, preferredAccelerator(), facts.isEmulator, debugOverride)
        val existing = engine
        if (existing != null && loadedModelPath == file.absolutePath && loadedAccelerator in candidates) {
            return existing
        }
        runCatching { existing?.close() }
        engine = null

        val open = openKey(file)
        var verified = ModelCatalog.isVerified(file, spec)
        if (crashGuard.isFailed(open)) throw ModelOpenFailed(openFailureMessage(spec, verified))
        val cache = File(context.cacheDir, "litertlm").apply { mkdirs() }.absolutePath
        val maxTokens = DeviceProfiler.contextBudget(facts, spec)
        var lastError: Throwable? = null

        for (acc in candidates) {
            // CPU is the last resort, so a crash there means this file cannot be opened on this phone.
            val key = if (acc == Accelerator.CPU) open else crashGuard.keyFor(spec.id, acc)
            crashGuard.beginInit(key)
            val created = runCatching {
                val backend = when (acc) {
                    Accelerator.NPU -> Backend.NPU(context.applicationInfo.nativeLibraryDir)
                    Accelerator.GPU -> Backend.GPU()
                    Accelerator.CPU, Accelerator.AUTO -> Backend.CPU()
                }
                Engine(
                    EngineConfig(
                        modelPath = file.absolutePath,
                        backend = backend,
                        maxNumTokens = maxTokens,
                        cacheDir = cache,
                    ),
                ).also { it.initialize() }
            }
            if (created.isSuccess) {
                crashGuard.markSuccess(key)
                val eng = created.getOrThrow()
                engine = eng
                loadedModelPath = file.absolutePath
                loadedAccelerator = acc
                activeAcceleratorLabel = "LiteRT-LM (${acc.label})"
                return eng
            } else {
                lastError = created.exceptionOrNull()
                // A file nobody checked is the likely cause when even CPU fails, so that failure is remembered.
                if (acc == Accelerator.CPU && !verified) verified = ModelCatalog.verifyNow(file, spec)
                if (acc != Accelerator.CPU || !verified) crashGuard.markFailed(key) else crashGuard.markSuccess(key)
            }
        }
        throw ModelOpenFailed(
            if (!verified) openFailureMessage(spec, false)
            else "${spec.displayName} could not be started on this phone. Try again, or choose another model.",
            lastError,
        )
    }

    private fun openKey(file: File): String = crashGuard.openKey(spec.id, "${file.length()}-${file.lastModified()}")

    private fun readDebugBackendOverride(): Accelerator? {
        if (!BuildConfig.DEBUG) return null
        val prop = runCatching {
            val cls = Class.forName("android.os.SystemProperties")
            val get = cls.getMethod("get", String::class.java, String::class.java)
            (get.invoke(null, "debug.recall.backend", "") as? String).orEmpty().trim().lowercase()
        }.getOrDefault("")
        return when (prop) {
            "cpu" -> Accelerator.CPU
            "gpu" -> Accelerator.GPU
            "npu" -> Accelerator.NPU
            "auto" -> Accelerator.AUTO
            else -> null
        }
    }

    companion object {
        private const val IDLE_UNLOAD_MS = 150_000L
    }
}
