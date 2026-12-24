package app.recall.pods.ui

import app.recall.pods.ai.BackendStatus
import app.recall.pods.ai.Compatibility
import app.recall.pods.ai.ModelSpec
import app.recall.pods.ai.RuntimeKind
import app.recall.pods.policy.NetworkDecision

internal enum class ModelAction { DOWNLOAD, PAUSE, IMPORT, SETUP_SYSTEM, CONFIGURE, USE, DELETE, DOWNLOAD_SETTINGS }

/** What is known about one catalog entry. [status] is null when it has not been checked. */
internal data class ModelState(
    val spec: ModelSpec,
    val selected: Boolean,
    val installed: Boolean,
    val compatibility: Compatibility,
    val status: BackendStatus?,
    /** The model file being downloaded now, which may belong to another entry. */
    val fileDownloadId: String?,
    val systemDownloading: Boolean,
    val downloadQueued: Boolean = false,
    val network: NetworkDecision = NetworkDecision.ALLOWED,
    val partialBytes: Long = 0L,
    /** The download of [fileDownloadId] has every byte and its checksum is being checked. */
    val verifying: Boolean = false,
)

internal data class ModelUi(
    val label: String?,
    val note: String? = null,
    val primary: ModelAction? = null,
    val secondary: ModelAction? = null,
    val progress: Boolean = false,
)

/**
 * Whether a model that just finished downloading should take over by itself. A working model is never
 * replaced; the person taps Use instead. A file that failed its checksum is never switched to.
 */
internal fun switchAfterDownload(activeReady: Boolean, downloadedVerified: Boolean): Boolean =
    !activeReady && downloadedVerified

/** The one place that decides what Ask and the model list offer. The first matching rule wins. */
internal fun modelUi(s: ModelState): ModelUi {
    val spec = s.spec
    val ready = s.status is BackendStatus.Ready
    val selected = if (s.selected) "Selected" else null
    val lowRam = "This phone may not have enough memory for it. The app could slow down or close."
        .takeIf { s.compatibility == Compatibility.LOW_RAM }
    fun note(text: String?) = listOfNotNull(lowRam, text).joinToString(" ").ifBlank { null }
    val delete = ModelAction.DELETE.takeIf { spec.isFileBacked && s.installed }

    return when {
        spec.isFileBacked && s.fileDownloadId == spec.id && s.downloadQueued && s.network == NetworkDecision.WAIT_FOR_WIFI ->
            ModelUi(selected, note("Waiting for unmetered Wi-Fi. It starts by itself, or allow mobile data in download settings."), ModelAction.PAUSE, ModelAction.DOWNLOAD_SETTINGS)

        spec.isFileBacked && s.fileDownloadId == spec.id && s.downloadQueued && s.network == NetworkDecision.WAIT_FOR_CONNECTION ->
            ModelUi(selected, note("Offline. The download starts by itself when you're back online."), ModelAction.PAUSE)

        spec.isFileBacked && s.fileDownloadId == spec.id && s.downloadQueued ->
            ModelUi(selected, note("Queued. It starts in a moment."), ModelAction.PAUSE, progress = true)

        spec.isFileBacked && s.fileDownloadId == spec.id && s.verifying ->
            ModelUi(selected, note("Checking the download. This takes a few seconds."), progress = true)

        spec.isFileBacked && s.fileDownloadId == spec.id ->
            ModelUi(selected, note("Downloading. You can pause and resume later."), ModelAction.PAUSE, progress = true)

        // A fresh check that finds the model ready wins over a download that has not reported back yet.
        spec.runtime == RuntimeKind.MLKIT_GENAI && s.systemDownloading && !ready ->
            ModelUi(selected, "Android is setting this up. It continues in the background.", progress = true)

        s.compatibility == Compatibility.UNSUPPORTED -> {
            val reason = (s.status as? BackendStatus.Unavailable)?.reason ?: "Not supported on this phone."
            ModelUi(selected, "$reason Choose another provider.", secondary = delete)
        }

        spec.runtime == RuntimeKind.LOCAL_HTTP -> ModelUi(
            // A saved address says nothing about whether the server answers, so this is never called ready.
            if (s.selected && ready) "Selected · configured" else selected,
            (s.status as? BackendStatus.Unavailable)?.reason, ModelAction.CONFIGURE,
        )

        spec.runtime == RuntimeKind.MLKIT_GENAI -> when (s.status) {
            is BackendStatus.Ready -> ModelUi(if (s.selected) "Selected · ready" else null, primary = ModelAction.USE.takeUnless { s.selected })
            is BackendStatus.Unavailable -> ModelUi(selected, s.status.reason)
            else -> ModelUi(selected, "Android downloads this model for you.", ModelAction.SETUP_SYSTEM)
        }

        s.installed -> ModelUi(
            if (s.selected && ready) "Selected · ready" else selected,
            note((s.status as? BackendStatus.Unavailable)?.reason), ModelAction.USE.takeUnless { s.selected }, delete,
        )

        spec.downloadUrl == null -> ModelUi(selected, note("Import its .litertlm file from this phone."), ModelAction.IMPORT)

        s.fileDownloadId != null -> ModelUi(selected, note("Another model is downloading. Pause it or let it finish first."))

        s.partialBytes > 0L -> ModelUi(selected, note("Paused at ${formatBytes(s.partialBytes)}" + (if (spec.sizeBytes > 0L) " of ${formatBytes(spec.sizeBytes)}" else "") + ". Downloading continues from there."), ModelAction.DOWNLOAD)

        else -> ModelUi(selected, note(null), ModelAction.DOWNLOAD)
    }
}
