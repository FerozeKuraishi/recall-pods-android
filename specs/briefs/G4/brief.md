# Ticket G4 · Finish the model picker: Download → progress → Verify → Use, without switching models behind the person's back

Today, tapping **Download** on a model row in the model list also selects that model at once
(`vm.selectModel(spec.id); vm.downloadModel(spec)` in `ui/AiModelsDialog.kt`). If the person already had a
working model, Ask and Summarize stop working until the new file has finished downloading. That is the bug.
The new flow: Download → Waiting or progress → **Checking the download** (SHA-256) → **Use**. Only switch
by itself when the current model does not work anyway and the new file passed its checksum.

Also: public model files must download anonymously. `ModelSpec.requiresToken` exists (default false) but the
worker sends the saved Hugging Face token for every download. Send it only when `spec.requiresToken` is true.

Paths are relative to the repo root; Kotlin sources live in `app/src/main/java/app/recall/pods/`.
Use EDIT blocks only, for these five files: `feed/Net.kt`, `work/ModelDownloadWorker.kt`, `ui/ModelActions.kt`,
`ui/AppViewModel.kt`, `ui/AiModelsDialog.kt`. Implement every function body yourself; leave nothing for later.
(A separate step writes the tests; do not write tests.)

KOTLIN RULE: never start a continuation line with `+`, `-`, `&&` or `||` after a complete expression; Kotlin
reads that as a new statement. Keep such expressions on one line or wrap the whole expression in parentheses.

## 1. `feed/Net.kt` · `download`
Add a last parameter `onVerifying: () -> Unit = {}`. Call it exactly once, right before `sha256Hex(part)`,
only when `expectedSha256` is not blank. Pass it through in the recursive 416 call. Update the KDoc to mention it
("[onVerifying] runs once when every byte has arrived and the checksum check starts."). Nothing else changes.

## 2. `work/ModelDownloadWorker.kt`
a. Companion: add
   ```kotlin
   const val KEY_PHASE = "phase"
   const val PHASE_VERIFYING = "verifying"

   /** Public files download without a token. A saved token goes only to a model that needs one. */
   internal fun downloadToken(spec: ModelSpec, savedToken: String): String? =
       savedToken.trim().takeIf { spec.requiresToken && it.isNotEmpty() }

   /** Room for the rest of the file plus a 256 MB margin. */
   internal fun hasRoom(sizeBytes: Long, partBytes: Long, freeBytes: Long): Boolean {
       val remaining = (sizeBytes - partBytes).coerceAtLeast(0L)
       return remaining == 0L || freeBytes >= remaining + 256L * 1024 * 1024
   }
   ```
   (`ModelSpec` is `app.recall.pods.ai.ModelSpec`; add the import.)
b. `doWork`: replace the inline free-space check with
   `if (!hasRoom(spec.sizeBytes, if (part.isFile) part.length() else 0L, freeBytes)) return@withContext Result.failure(errorData(ERR_NO_SPACE))`
   (keep computing `part` and `freeBytes` as now).
c. `doWork`: `val token = downloadToken(spec, AiRuntime.settings(applicationContext).hfToken)`.
d. `Net.download(...)`: add `onVerifying = { setProgressAsync(Data.Builder().putString(KEY_MODEL_ID, spec.id).putString(KEY_PHASE, PHASE_VERIFYING).putLong(KEY_DONE, spec.sizeBytes).putLong(KEY_TOTAL, spec.sizeBytes).putInt(KEY_PERCENT, 100).build()) }`.
   Do not check `isStopped` inside it. Nothing else changes in the worker.

## 3. `ui/ModelActions.kt`
a. `ModelState`: add `val verifying: Boolean = false` as the last field, with the doc comment
   "The download of [fileDownloadId] has every byte and its checksum is being checked."
b. In `modelUi`, add a rule directly before the plain "Downloading" rule (the one that is
   `spec.isFileBacked && s.fileDownloadId == spec.id ->`), after the three `downloadQueued` rules:
   ```kotlin
   spec.isFileBacked && s.fileDownloadId == spec.id && s.verifying ->
       ModelUi(selected, note("Checking the download. This takes a few seconds."), progress = true)
   ```
   (No primary action: pausing cannot stop the check.)
c. Add, below `modelUi`:
   ```kotlin
   /**
    * Whether a model that just finished downloading should take over by itself. A working model is never
    * replaced; the person taps Use instead. A file that failed its checksum is never switched to.
    */
   internal fun switchAfterDownload(activeReady: Boolean, downloadedVerified: Boolean): Boolean =
       !activeReady && downloadedVerified
   ```

## 4. `ui/AppViewModel.kt`
a. Next to `modelDownloadQueued`, add `var modelVerifying by mutableStateOf(false); private set`.
b. `modelUi(spec)`: pass `verifying = modelVerifying` to `ModelState`.
c. `observeModelDownloads`:
   - In every branch that sets `modelDownloadQueued = false` (the `info == null` branch, SUCCEEDED, FAILED,
     CANCELLED), also set `modelVerifying = false`.
   - ENQUEUED/RUNNING: `modelVerifying = info.state == WorkInfo.State.RUNNING && info.progress.getString(ModelDownloadWorker.KEY_PHASE) == ModelDownloadWorker.PHASE_VERIFYING`.
   - SUCCEEDED, inside `if (wasRunning)`: replace `postInfo("Model downloaded and ready on device.")` with a call to a
     new private function `onModelDownloaded(info.outputData.getString(ModelDownloadWorker.KEY_MODEL_ID) ?: ModelDownloadWorker.modelIdOf(info))`
     and keep `reloadStorage()` after it. Remove the `refreshAiState()` there (the new function refreshes).
d. Add:
   ```kotlin
   /** A model file finished downloading and passed its checksum. It replaces the current model only if that one does not work. */
   private fun onModelDownloaded(modelId: String?) {
       viewModelScope.launch {
           val spec = modelId?.let { id -> catalog.firstOrNull { it.id == id } }
           val verified = spec != null && withContext(Dispatchers.IO) {
               ModelCatalog.fileFor(app, spec)?.let { ModelCatalog.isVerified(it, spec) } ?: false
           }
           val activeReady = backendStatus is BackendStatus.Ready && activeModel.id != spec?.id
           if (spec != null && spec.id != activeModel.id && switchAfterDownload(activeReady, verified)) {
               withContext(Dispatchers.IO) { AiRuntime.switchModel(app, spec.id) }
               postInfo("${spec.displayName} is downloaded and checked. Ask and Summarize use it now.")
           } else if (spec != null && spec.id != activeModel.id) {
               postInfo("${spec.displayName} is downloaded and checked. Tap Use to switch to it.")
           } else {
               postInfo("${spec?.displayName ?: "The model"} is downloaded and ready on this phone.")
           }
           refreshAiState()
       }
   }
   ```
   (Import `app.recall.pods.ai.ModelCatalog` and `app.recall.pods.ai.BackendStatus` only if they are not imported
   yet. `switchAfterDownload` is in the same package.)
e. `downloadModel`: after the `spec.downloadUrl == null` early return and before the data-plan prompt, add a
   storage check:
   ```kotlin
   val dest = ModelCatalog.fileFor(app, spec)
   val partBytes = dest?.let { File(it.path + ".part").length() } ?: 0L
   val freeBytes = runCatching { StatFs(app.filesDir.path).availableBytes }.getOrDefault(Long.MAX_VALUE)
   if (!ModelDownloadWorker.hasRoom(spec.sizeBytes, partBytes, freeBytes)) {
       postNotice(ModelDownloadWorker.failureText(ModelDownloadWorker.ERR_NO_SPACE, 0, spec.displayName), isError = true)
       return
   }
   ```
   (Import `android.os.StatFs` and `java.io.File` if missing.) Do not change who is selected anywhere in `downloadModel`.
f. `cancelModelDownload`: also set `modelVerifying = false`.

## 5. `ui/AiModelsDialog.kt` · `ModelActions`
- `ModelAction.DOWNLOAD` button: onClick becomes `{ vm.downloadModel(spec) }` (no `selectModel`).
- `ModelAction.SETUP_SYSTEM` button: onClick becomes `{ vm.downloadModel(spec) }` (no `selectModel`).
Nothing else in this file changes.

Do not change any other behavior, text or file. Do not add dependencies.
