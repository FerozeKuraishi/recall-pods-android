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
 * Protects against native SIGSEGV / driver crashes during GPU or NPU engine initialization across
 * diverse Android OEMs and emulators. Before initializing an accelerator we synchronously commit
 * a sentinel; if the process dies natively, the next run automatically demotes that accelerator.
 */
class CrashGuard(private val store: CrashGuardStore, private val scopeVersion: String) {
    init {
        if (store.getScope() != scopeVersion) {
            store.setScopeSync(scopeVersion)
            store.setInProgressSync(null)
            store.setFailedSync(emptySet())
        } else {
            recoverFromPriorCrash()
        }
    }

    /** If a previous run died mid-init, record that accelerator key as failed. */
    fun recoverFromPriorCrash(): String? {
        val crashed = store.getInProgress() ?: return null
        store.setFailedSync(store.getFailed() + crashed)
        store.setInProgressSync(null)
        return crashed
    }

    fun isFailed(key: String): Boolean = key in store.getFailed()

    fun failedKeys(): Set<String> = store.getFailed()

    fun beginInit(key: String) {
        store.setInProgressSync(key)
    }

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
}
