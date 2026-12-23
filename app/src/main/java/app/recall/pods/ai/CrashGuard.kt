package app.recall.pods.ai

import android.content.Context

/** Creates its value at the first [get] and returns that same value for the rest of the process. */
class OncePerProcess<T : Any> {
    @Volatile private var value: T? = null
    fun get(create: () -> T): T = value ?: synchronized(this) { value ?: create().also { value = it } }
}

/** Persistence hook for [CrashGuard]; pure interface so JVM unit tests need no Android runtime. */
interface CrashGuardStore {
    fun getInProgress(): String?
    fun setInProgressSync(key: String?)
    fun getFailed(): Set<String>
    fun setFailedSync(keys: Set<String>)
    fun getScope(): String?
    fun setScopeSync(scope: String)
}

class PrefsCrashGuardStore(context: Context) : CrashGuardStore {
    private val prefs = context.getSharedPreferences("ai-crash-guard", Context.MODE_PRIVATE)
    override fun getInProgress(): String? = prefs.getString("in_progress", null)
    override fun setInProgressSync(key: String?) {
        prefs.edit().apply { if (key == null) remove("in_progress") else putString("in_progress", key) }.commit()
    }
    override fun getFailed(): Set<String> = prefs.getStringSet("failed", emptySet()).orEmpty()
    override fun setFailedSync(keys: Set<String>) { prefs.edit().putStringSet("failed", keys).commit() }
    override fun getScope(): String? = prefs.getString("scope", null)
    override fun setScopeSync(scope: String) { prefs.edit().putString("scope", scope).commit() }
}

/**
 * Protects against native SIGSEGV / driver crashes while a model starts, across diverse Android OEMs
 * and emulators. Before starting we synchronously commit a sentinel; if the process then crashes, the
 * next run demotes that accelerator, or, for a start on CPU, marks that model file as unopenable.
 * [lastExitWasCrash] tells a crash apart from the app being closed or killed for memory mid-start.
 */
class CrashGuard(
    private val store: CrashGuardStore,
    private val scopeVersion: String,
    private val lastExitWasCrash: () -> Boolean = { true },
) {
    init {
        if (store.getScope() != scopeVersion) {
            store.setScopeSync(scopeVersion)
            store.setInProgressSync(null)
            store.setFailedSync(emptySet())
        } else {
            recoverFromPriorCrash()
        }
    }

    /** If a previous run crashed mid-init, record that key as failed. Returns the key it recorded. */
    fun recoverFromPriorCrash(): String? {
        val crashed = store.getInProgress() ?: return null
        val wasCrash = lastExitWasCrash()
        if (wasCrash) store.setFailedSync(store.getFailed() + crashed)
        store.setInProgressSync(null)
        return crashed.takeIf { wasCrash }
    }

    fun isFailed(key: String): Boolean = key in store.getFailed()

    fun failedKeys(): Set<String> = store.getFailed()

    fun beginInit(key: String) {
        store.setInProgressSync(key)
    }

    /** The start ended (it worked, or failed without crashing); nothing is recorded. */
    fun markSuccess(key: String) {
        if (store.getInProgress() == key) store.setInProgressSync(null)
    }

    fun markFailed(key: String) {
        store.setFailedSync(store.getFailed() + key)
        if (store.getInProgress() == key) store.setInProgressSync(null)
    }

    fun reset() {
        store.setInProgressSync(null)
        store.setFailedSync(emptySet())
    }

    /**
     * Ordered candidate accelerators to try for [modelId], excluding any that previously crashed
     * natively on this device+version unless the user explicitly forced one.
     */
    fun candidateOrder(
        modelId: String,
        preferred: Accelerator,
        isEmulator: Boolean,
        debugOverride: Accelerator? = null,
    ): List<Accelerator> {
        val effective = debugOverride ?: preferred
        val raw = when (effective) {
            Accelerator.CPU -> listOf(Accelerator.CPU)
            Accelerator.GPU -> listOf(Accelerator.GPU, Accelerator.CPU)
            Accelerator.NPU -> listOf(Accelerator.NPU, Accelerator.GPU, Accelerator.CPU)
            Accelerator.AUTO -> if (isEmulator) {
                // Emulator GPU delegates frequently SIGSEGV in native code; CPU is reliable on x86_64.
                listOf(Accelerator.CPU)
            } else {
                listOf(Accelerator.GPU, Accelerator.CPU)
            }
        }
        val filtered = raw.filter { acc -> acc == Accelerator.CPU || !isFailed(keyFor(modelId, acc)) }
        return filtered.ifEmpty { listOf(Accelerator.CPU) }
    }

    fun keyFor(modelId: String, acc: Accelerator): String = "$modelId:${acc.name}"

    /**
     * The key for opening one exact model file on CPU. [fileStamp] changes when the file is replaced, so
     * importing it again gives it a fresh try.
     */
    fun openKey(modelId: String, fileStamp: String): String = "$OPEN$modelId@$fileStamp"

    companion object {
        const val OPEN = "open:"
    }
}

/** A model that LiteRT-LM could not open or start. The message is written for the listener. */
class ModelOpenFailed(message: String, cause: Throwable? = null) : IllegalStateException(message, cause)

/**
 * Why a model that is on the phone cannot be used. A file that was never checked may be damaged or not a
 * LiteRT-LM model; a checked download points to the phone instead.
 */
internal fun openFailureMessage(spec: ModelSpec, verified: Boolean): String =
    if (!verified && spec.downloadUrl != null)
        "This model file could not be opened. It may be damaged or not a LiteRT-LM model. Delete it and download it again, or choose another model."
    else if (!verified)
        "This model file could not be opened. It may be damaged or not a LiteRT-LM model. Import it again, or choose another model."
    else
        "${spec.displayName} closed the app while starting, so it is turned off on this phone. Choose another model, or allow it again under Accelerator in AI models."

/** How a crash guard key reads on screen, such as "Gemma 4 E2B on GPU" or "opening fake". */
internal fun crashGuardLabel(key: String, nameOf: (String) -> String): String =
    if (key.startsWith(CrashGuard.OPEN)) "opening ${nameOf(key.removePrefix(CrashGuard.OPEN).substringBeforeLast('@'))}"
    else "${nameOf(key.substringBeforeLast(':'))} on ${key.substringAfterLast(':')}"
