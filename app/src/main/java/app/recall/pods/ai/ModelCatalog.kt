package app.recall.pods.ai

import android.content.Context
import app.recall.pods.feed.Net
import java.io.File

/** The model's name for a log report. An imported file's own name stays private. */
internal fun logLabel(spec: ModelSpec): String =
    if (spec.id.startsWith("imported:")) "Imported model (${spec.runtime.name})"
    else "${spec.displayName} (${spec.runtime.name})"

/** Curated, vendor-neutral local model catalog plus user-imported `.litertlm` files. */
object ModelCatalog {
    const val GEMINI_NANO_ID = "google-gemini-nano-aicore"
    const val GEMMA_4_E2B_ID = "google-gemma-4-e2b"
    const val GEMMA_4_E4B_ID = "google-gemma-4-e4b"
    const val GRANITE_4_1B_ID = "ibm-granite-4-1b"
    const val GRANITE_4_350M_ID = "ibm-granite-4-350m"
    const val LOCAL_HTTP_ID = "local-openai-http"

    /**
     * Downloads point at a fixed revision, not a branch, so the published file always matches its checksum.
     * To update a model, change the revision, `sizeBytes` and `sha256` together.
     */
    val builtIn: List<ModelSpec> = listOf(
        ModelSpec(
            id = GEMINI_NANO_ID,
            displayName = "Gemini Nano (System AI)",
            provider = "Google · Android AICore",
            runtime = RuntimeKind.MLKIT_GENAI,
            sizeBytes = 0L,
            minRamMb = 6000,
            contextTokens = 4096,
            licenseName = "Google Play Services / AICore",
            notes = "Zero app storage when your phone supports Android AICore.",
        ),
        ModelSpec(
            id = GEMMA_4_E2B_ID,
            displayName = "Gemma 4 E2B",
            provider = "Google · LiteRT-LM",
            runtime = RuntimeKind.LITERT_LM,
            fileName = "gemma-4-E2B-it.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/c6a1202a829ddd234650c1adaebfa7215c935c8b/gemma-4-E2B-it.litertlm",
            sizeBytes = 2_481_831_936L,
            sha256 = "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415",
            minRamMb = 6000,
            contextTokens = 8192,
            licenseName = "Apache-2.0",
            licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            notes = "Balanced on-device quality and speed for 6-16 GB Android phones.",
        ),
        ModelSpec(
            id = GEMMA_4_E4B_ID,
            displayName = "Gemma 4 E4B",
            provider = "Google · LiteRT-LM",
            runtime = RuntimeKind.LITERT_LM,
            fileName = "gemma-4-E4B-it.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/b36a48015f01c40eb6f973fc4dd3b7e67d1f734e/gemma-4-E4B-it.litertlm",
            sizeBytes = 3_486_040_064L,
            sha256 = "5fe10535721076d52470ace26f54952b1648fbbaf5e56f707e5432a74dc5bd1d",
            minRamMb = 10_500,
            contextTokens = 8192,
            licenseName = "Apache-2.0",
            licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            notes = "Higher reasoning quality for 12-16 GB flagship phones.",
        ),
        ModelSpec(
            id = GRANITE_4_1B_ID,
            displayName = "IBM Granite 4.0 1B",
            provider = "IBM · LiteRT-LM",
            runtime = RuntimeKind.LITERT_LM,
            fileName = "granite-4.0-1b.litertlm",
            downloadUrl = null, // Import .litertlm locally or configure URL once published
            sizeBytes = 1_000_000_000L,
            minRamMb = 4000,
            contextTokens = 4096,
            licenseName = "Apache-2.0",
            licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            notes = "Compact Apache-2.0 model for mid-range phones.",
        ),
        ModelSpec(
            id = GRANITE_4_350M_ID,
            displayName = "IBM Granite 4.0 350M",
            provider = "IBM · LiteRT-LM (litert-community)",
            runtime = RuntimeKind.LITERT_LM,
            fileName = "granite-4.0-350m.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/granite-4.0-350m-litert-lm/resolve/6f1e9bce89b174930a79de82d0dcdede708f8c34/granite-4.0-350m_q8_ekv1280.litertlm",
            sizeBytes = 468_209_584L,
            sha256 = "c8e9a29493f62b7c44461fb36980987c4c1454c75e95f57ba0539a8edc9dce76",
            minRamMb = 3000,
            contextTokens = 1280,
            licenseName = "Apache-2.0",
            licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            notes = "Ultra-light model for entry-level phones. IBM's Apache-2.0 model, converted to LiteRT-LM by litert-community on Hugging Face. It reads short passages (1,280 tokens).",
        ),
        ModelSpec(
            id = LOCAL_HTTP_ID,
            displayName = "Your own model server",
            provider = "Ollama · LM Studio · Termux · PrismML",
            runtime = RuntimeKind.LOCAL_HTTP,
            sizeBytes = 0L,
            minRamMb = 0,
            contextTokens = 8192,
            licenseName = "Provider-defined",
            notes = "Connect to 127.0.0.1 (e.g. Termux PrismML Bonsai / llama-server, or host Ollama via adb reverse).",
        ),
    )

    fun modelsDir(context: Context): File = File(context.filesDir, "models").apply { mkdirs() }

    fun fileFor(context: Context, spec: ModelSpec): File? =
        spec.fileName?.let { File(modelsDir(context), it) }

    fun isDownloaded(context: Context, spec: ModelSpec): Boolean {
        val file = fileFor(context, spec) ?: return false
        val minSize = if (spec.sizeBytes > 0L) (spec.sizeBytes * 0.25).toLong().coerceAtLeast(10_000_000L) else 10_000_000L
        return file.isFile && file.length() >= minSize
    }

    /** Discovers built-in specs plus any custom `.litertlm` files sideloaded or imported into `files/models/`. */
    fun all(context: Context): List<ModelSpec> {
        val knownNames = builtIn.mapNotNull { it.fileName }.toSet()
        val imported = modelsDir(context).listFiles().orEmpty()
            .filter { it.isFile && it.name.endsWith(".litertlm", ignoreCase = true) && it.name !in knownNames }
            .sortedBy { it.name.lowercase() }
            .map { file ->
                ModelSpec(
                    id = "imported:${file.name}",
                    displayName = file.name.removeSuffix(".litertlm"),
                    provider = "Imported · LiteRT-LM",
                    runtime = RuntimeKind.LITERT_LM,
                    fileName = file.name,
                    sizeBytes = file.length(),
                    minRamMb = 4000,
                    contextTokens = 4096,
                    licenseName = "User-provided model",
                    notes = "Imported local LiteRT-LM bundle.",
                )
            }
        return builtIn + imported
    }

    fun findById(context: Context, id: String): ModelSpec =
        all(context).firstOrNull { it.id == id } ?: builtIn.first { it.id == GEMMA_4_E2B_ID }

    /** The marker the download worker leaves next to a file whose checksum it checked. */
    internal fun verifiedMarker(file: File): File = File(file.path + ".verified")

    /** Records that [file] matched [sha256] just now. The marker names the file's size and time, so any change voids it. */
    fun markVerified(file: File, sha256: String) {
        verifiedMarker(file).writeText("${sha256.trim().lowercase()} ${file.length()} ${file.lastModified()}")
    }

    fun clearVerified(file: File) {
        verifiedMarker(file).delete()
    }

    /**
     * Whether [file] is the published file for [spec]: the download worker checked its checksum and the file
     * has not changed since. A same-name file the person imported has no marker, so it never counts, whatever its size.
     */
    fun isVerified(file: File, spec: ModelSpec): Boolean {
        if (spec.sha256 == null) return false
        if (!file.isFile) return false
        if (file.length() != spec.sizeBytes) return false
        return runCatching {
            verifiedMarker(file).readText().trim() == "${spec.sha256.trim().lowercase()} ${file.length()} ${file.lastModified()}"
        }.getOrDefault(false)
    }

    /**
     * Checks [file] against [spec]'s checksum now, for a file downloaded before markers existed. Hashing a large
     * file is slow, so this runs only when a model fails to start. A match is recorded.
     */
    fun verifyNow(file: File, spec: ModelSpec): Boolean {
        if (isVerified(file, spec)) return true
        if (spec.sha256 == null) return false
        if (!file.isFile) return false
        if (file.length() != spec.sizeBytes) return false
        val ok = runCatching { Net.sha256Hex(file).equals(spec.sha256.trim(), ignoreCase = true) }.getOrDefault(false)
        if (ok) runCatching { markVerified(file, spec.sha256) }
        return ok
    }
}

data class AiSettings(
    val selectedModelId: String = ModelCatalog.GEMMA_4_E2B_ID,
    val accelerator: Accelerator = Accelerator.AUTO,
    val hfToken: String = "",
    val localBaseUrl: String = "http://127.0.0.1:11434",
    val localModelName: String = "granite4.2:8b",
    val localFastModelName: String = "",
    val localApiKey: String = "",
    /** The origin ([ServerOrigin]) the key was entered for. A key with no origin is never sent. */
    val localApiKeyOrigin: String = "",
    /** Whether a model has been saved, as opposed to [selectedModelId] being the built-in default. */
    val modelChosen: Boolean = false,
)

/**
 * A phone where Gemini Nano is already ready starts with it instead of a 2.5 GB download. This applies
 * only while no model has been saved, and never takes over from a default model whose file is on the
 * phone or downloading.
 */
internal fun shouldDefaultToSystemAi(
    settings: AiSettings,
    systemAiReady: Boolean,
    defaultInstalled: Boolean,
    defaultDownloading: Boolean,
): Boolean = !settings.modelChosen && systemAiReady &&
    settings.selectedModelId == ModelCatalog.GEMMA_4_E2B_ID && !defaultInstalled && !defaultDownloading

class AiPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("ai-settings", Context.MODE_PRIVATE)

    fun read(): AiSettings {
        val accName = prefs.getString("accelerator", Accelerator.AUTO.name) ?: Accelerator.AUTO.name
        val acc = runCatching { Accelerator.valueOf(accName) }.getOrDefault(Accelerator.AUTO)
        return AiSettings(
            selectedModelId = prefs.getString("selected_model", ModelCatalog.GEMMA_4_E2B_ID) ?: ModelCatalog.GEMMA_4_E2B_ID,
            accelerator = acc,
            hfToken = prefs.getString("hf_token", "").orEmpty(),
            localBaseUrl = prefs.getString("local_base_url", "http://127.0.0.1:11434").orEmpty().ifBlank { "http://127.0.0.1:11434" },
            localModelName = prefs.getString("local_model_name", "granite4.2:8b").orEmpty(),
            localFastModelName = prefs.getString("local_fast_model_name", "").orEmpty(),
            localApiKey = prefs.getString("local_api_key", "").orEmpty(),
            localApiKeyOrigin = prefs.getString("local_api_key_origin", "").orEmpty(),
            modelChosen = prefs.contains("selected_model"),
        )
    }

    fun save(settings: AiSettings) {
        prefs.edit()
            .putString("selected_model", settings.selectedModelId)
            .putString("accelerator", settings.accelerator.name)
            .putString("hf_token", settings.hfToken.trim())
            .putString("local_base_url", settings.localBaseUrl.trim().trimEnd('/'))
            .putString("local_model_name", settings.localModelName.trim())
            .putString("local_fast_model_name", settings.localFastModelName.trim())
            .putString("local_api_key", settings.localApiKey.trim())
            .putString("local_api_key_origin", if (settings.localApiKey.isBlank()) "" else settings.localApiKeyOrigin)
            .apply()
    }
}
