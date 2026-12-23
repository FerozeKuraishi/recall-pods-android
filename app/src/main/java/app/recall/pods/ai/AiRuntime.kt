package app.recall.pods.ai

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.recall.pods.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong

/**
 * Coordinates the active provider-agnostic [LlmBackend], device capability profiling,
 * crash-guard recovery, and local `.litertlm` model import/deletion.
 */
object AiRuntime {
    private val lock = Mutex()
    private var activeId: String? = null
    private var activeBackend: LlmBackend? = null
    private var mlKitBackend: MlKitGenAiBackend? = null

    @Volatile
    var lastStats: InferenceStats? = null
        private set

    private val guard = OncePerProcess<CrashGuard>()

    /**
     * The one guard for this process. Its prior-crash check runs once, at the first call. A second
     * guard created while a GPU or NPU is still starting would read that start as a crash.
     */
    fun crashGuard(context: Context): CrashGuard = guard.get {
        val app = context.applicationContext
        CrashGuard(PrefsCrashGuardStore(app), "${BuildConfig.VERSION_NAME}-${BuildConfig.VERSION_CODE}") { lastExitWasCrash(app) }
    }

    /**
     * Whether this app's previous process ended in a crash or freeze, rather than being closed or killed
     * for memory. Unknown counts as a crash, which only costs an accelerator or a model file a retry.
     */
    private fun lastExitWasCrash(context: Context): Boolean = runCatching {
        val am = context.getSystemService(ActivityManager::class.java)
        val last = am.getHistoricalProcessExitReasons(context.packageName, 0, 1).firstOrNull()
        last == null || last.reason in setOf(
            ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_ANR,
        )
    }.getOrDefault(true)

    fun settings(context: Context): AiSettings = AiPreferences(context.applicationContext).read()

    /** Goes up on every settings save, so a job started under older settings knows to stop. */
    private val generation = AtomicLong()

    fun saveSettings(context: Context, settings: AiSettings) {
        AiPreferences(context.applicationContext).save(settings)
        generation.incrementAndGet()
    }

    /**
     * The backend for one job (an answer, a summary, one search rewrite), fixed when the job starts.
     * A model server's address and key are copied, and the job stops if the settings change.
     */
    suspend fun session(context: Context): AiSession {
        val started = generation.get()
        val b = backend(context)
        return AiSession(if (b is LocalHttpBackend) b.pinned() else b) { generation.get() == started }
    }

    fun activeSpec(context: Context): ModelSpec =
        ModelCatalog.findById(context.applicationContext, settings(context).selectedModelId)

    suspend fun backend(context: Context): LlmBackend = lock.withLock {
        val appCtx = context.applicationContext
        val spec = activeSpec(appCtx)
        val existing = activeBackend
        if (existing != null && activeId == spec.id) return existing
        existing?.unload()
        val created: LlmBackend = when (spec.runtime) {
            RuntimeKind.MLKIT_GENAI -> mlKitBackend ?: MlKitGenAiBackend { lastStats = it }.also { mlKitBackend = it }
            RuntimeKind.LITERT_LM -> LiteRtLmBackend(
                context = appCtx,
                spec = spec,
                preferredAccelerator = { AiPreferences(appCtx).read().accelerator },
                crashGuard = crashGuard(appCtx),
                onStats = { lastStats = it },
            )
            RuntimeKind.LOCAL_HTTP -> LocalHttpBackend(
                settingsProvider = { AiPreferences(appCtx).read() },
                onStats = { lastStats = it },
            )
        }
        activeId = spec.id
        activeBackend = created
        created
    }

    suspend fun status(context: Context): BackendStatus = backend(context).status()

    suspend fun isReady(context: Context): Boolean = status(context) is BackendStatus.Ready

    suspend fun aiCoreStatus(context: Context): BackendStatus {
        val ml = lock.withLock { mlKitBackend ?: MlKitGenAiBackend { lastStats = it }.also { mlKitBackend = it } }
        return ml.status()
    }

    suspend fun isAiCoreAvailable(context: Context): Boolean = aiCoreStatus(context) is BackendStatus.Ready

    suspend fun downloadAiCoreModel(context: Context, onProgress: (Long) -> Unit = {}): Boolean {
        val ml = lock.withLock { mlKitBackend ?: MlKitGenAiBackend { lastStats = it }.also { mlKitBackend = it } }
        return awaitSystemModel(
            download = { ml.downloadSystemModel(onProgress) },
            isReady = { ml.status() is BackendStatus.Ready },
            everyMs = MlKitGenAiBackend.READY_CHECK_MS,
        )
    }

    fun streamComplete(context: Context, req: CompletionRequest): Flow<String> = kotlinx.coroutines.flow.flow {
        val b = backend(context)
        b.streamComplete(req).collect { emit(it) }
    }

    suspend fun complete(
        context: Context,
        system: String,
        prompt: String,
        temperature: Double = 0.3,
        fast: Boolean = false,
    ): String = backend(context).complete(CompletionRequest(system, prompt, temperature, fast = fast))

    suspend fun contextTokens(context: Context): Int = backend(context).contextTokens

    suspend fun unload() {
        val current = lock.withLock { activeBackend }
        current?.unload()
    }

    suspend fun switchModel(context: Context, modelId: String) {
        val appCtx = context.applicationContext
        val current = settings(appCtx)
        saveSettings(appCtx, current.copy(selectedModelId = modelId))
        lock.withLock {
            activeBackend?.unload()
            activeBackend = null
            activeId = null
        }
    }

    suspend fun deleteModelFile(context: Context, spec: ModelSpec): Boolean = withContext(Dispatchers.IO) {
        val file = ModelCatalog.fileFor(context, spec) ?: return@withContext false
        if (activeId == spec.id) unload()
        ModelCatalog.clearVerified(file)
        val part = File(file.path + ".part")
        if (part.exists()) part.delete()
        if (file.exists()) file.delete() else true
    }

    /** Copies a user-picked `.litertlm` file into private app storage and returns its [ModelSpec]. */
    suspend fun importModelUri(
        context: Context,
        uri: Uri,
        onProgress: (Long, Long) -> Unit = { _, _ -> },
    ): ModelSpec = withContext(Dispatchers.IO) {
        val cr = context.contentResolver
        var rawName = "imported-model.litertlm"
        var total = -1L
        cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                if (nIdx >= 0 && !c.isNull(nIdx)) rawName = c.getString(nIdx)
                if (sIdx >= 0 && !c.isNull(sIdx)) total = c.getLong(sIdx)
            }
        }
        val safeName = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_").let {
            if (it.endsWith(".litertlm", ignoreCase = true)) it else "$it.litertlm"
        }
        val dest = File(ModelCatalog.modelsDir(context), safeName)
        val part = File(dest.path + ".part")
        cr.openInputStream(uri)?.use { input ->
            part.outputStream().use { out ->
                val buf = ByteArray(128 * 1024)
                var copied = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    copied += n
                    onProgress(copied, total)
                }
            }
        } ?: throw IllegalStateException("Could not open selected model file.")
        ModelCatalog.clearVerified(dest)
        if (!part.renameTo(dest)) {
            part.copyTo(dest, overwrite = true)
            part.delete()
        }
        ModelCatalog.all(context).first { it.fileName == safeName }
    }
}

/** The AI settings changed while a job was running, so it stopped instead of switching destination. */
class AiSettingsChanged : IOException("The AI settings changed, so this was stopped. Try again.")

/** One job's backend. Every call first checks that the settings it started under still apply. */
class AiSession internal constructor(private val backend: LlmBackend, private val stillCurrent: () -> Boolean) {
    val contextTokens: Int get() = backend.contextTokens

    suspend fun isReady(): Boolean = backend.status() is BackendStatus.Ready

    fun streamComplete(req: CompletionRequest): Flow<String> = kotlinx.coroutines.flow.flow {
        ensureCurrent()
        backend.streamComplete(req).collect { ensureCurrent(); emit(it) }
    }

    suspend fun complete(system: String, prompt: String, temperature: Double = 0.3, fast: Boolean = false): String {
        ensureCurrent()
        return backend.complete(CompletionRequest(system, prompt, temperature, fast = fast)).also { ensureCurrent() }
    }

    private fun ensureCurrent() { if (!stillCurrent()) throw AiSettingsChanged() }
}
