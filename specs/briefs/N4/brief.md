# Ticket N4 · Reconcile queued model downloads without duplicates

Recall Pods downloads large AI model files with WorkManager (unique work name `"model-download"`,
`ModelDownloadWorker`). Today:
- Changing the "Wi-Fi only" setting calls `ModelDownloadWorker.enqueue(app, downloadingModelId)`, which
  uses `ExistingWorkPolicy.REPLACE`. That cancels a RUNNING transfer and starts a second worker on the
  same `.part` file (two writers), and it relies on `downloadingModelId`, a screen field that is empty
  after process death, so a queued job keeps its old network constraint.
- A job that returned `Result.retry()` while the network was not allowed sits in exponential backoff
  (up to 5 hours) even after Wi-Fi comes back.
- `observeModelDownloads` uses `infos.firstOrNull()`, which can be an old finished record.
- `RefreshWorker.schedule` uses KEEP at app start, so a constraint that drifted from the saved setting is
  never corrected.

Paths are relative to the repo root; Kotlin sources live in `app/src/main/java/app/recall/pods/`.
Use EDIT blocks for `ui/AppViewModel.kt` (you only see excerpts). You may rewrite
`work/ModelDownloadWorker.kt` and `work/RefreshWorker.kt` with FILE blocks (keep everything not named here).

## 1. `work/ModelDownloadWorker.kt`
a. One writer per model file, in this process:
   ```kotlin
   private val writers = java.util.concurrent.ConcurrentHashMap<String, Mutex>()
   internal fun writerLock(modelId: String): Mutex = writers.computeIfAbsent(modelId) { Mutex() }
   ```
   (in the companion; import `kotlinx.coroutines.sync.Mutex` and `kotlinx.coroutines.sync.withLock`,
   and `java.util.concurrent.ConcurrentHashMap`). In `doWork`, wrap ONLY the existing
   `try { Net.download(...) ... } catch ...` expression: `return@withContext writerLock(spec.id).withLock { try { ... } catch ... }`.
   Everything inside stays the same (gate check in onProgress, failure counter, results).
b. In the companion, a request builder used by every enqueue path:
   ```kotlin
   internal fun buildRequest(modelId: String, wifiOnly: Boolean, id: UUID? = null): OneTimeWorkRequest
   ```
   Same input data, constraint (`DownloadPolicy.requiredNetworkType(wifiOnly)`) and tag
   (`MODEL_TAG + modelId`) as the current `enqueue`; if `id != null` call `setId(id)` on the builder.
c. Pure helpers in the companion (unit tested):
   ```kotlin
   /** The job the screen should follow: the unfinished one, else the one it already followed. */
   internal fun pickCurrentWork(infos: List<WorkInfo>, followingId: UUID?): WorkInfo? =
       infos.firstOrNull { !it.state.isFinished } ?: followingId?.let { id -> infos.firstOrNull { it.id == id } }

   /** A queued job that already ran at least once is sleeping in retry backoff. */
   internal fun shouldWake(state: WorkInfo.State, runAttemptCount: Int): Boolean =
       state == WorkInfo.State.ENQUEUED && runAttemptCount > 0
   ```
d. A private helper `private fun unfinished(context: Context): List<WorkInfo>` =
   `runCatching { WorkManager.getInstance(context).getWorkInfosForUniqueWork(WORK_NAME).get() }.getOrDefault(emptyList()).filter { !it.state.isFinished }`.
e. `fun enqueue(context: Context, modelId: String)` (call it off the main thread; it blocks briefly):
   if `unfinished(context)` has a job whose `modelIdOf(it) == modelId`, update that job in place with
   `WorkManager.getInstance(context).updateWork(buildRequest(modelId, DownloadPolicy.wifiOnly(context), it.id))`
   and return (never a second job for the same model). Otherwise
   `enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, buildRequest(modelId, DownloadPolicy.wifiOnly(context)))`
   (a different model replaces the old job, as today).
f. `fun reconcile(context: Context): Int` (off the main thread): for every job in `unfinished(context)`
   with a model id, `runCatching { updateWork(buildRequest(modelId, wifiOnly, info.id)).get() }`;
   return how many succeeded. It never enqueues, never cancels, never revives a cancelled (paused) job.
   `updateWork` on a RUNNING job only affects its next run, so it never interrupts a transfer.
g. `fun wake(context: Context): Boolean` (off the main thread): return false unless
   `DownloadPolicy.decision(context) == NetworkDecision.ALLOWED`. Find the first job in
   `unfinished(context)` with `shouldWake(it.state, it.runAttemptCount)` and a model id; if none,
   return false. Otherwise `enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, buildRequest(modelId, DownloadPolicy.wifiOnly(context)))`
   and return true. (If it started running in the meantime, the writer lock makes the new job wait until
   the cancelled one has released the file. The failure counter lives in prefs, so it is kept.)
h. `cancel` stays as is.

## 2. `work/RefreshWorker.kt`
`schedule(context: Context)` loses the `replace` parameter and always uses
`ExistingPeriodicWorkPolicy.UPDATE` (it keeps one periodic job, keeps its schedule and run count, and
corrects the network constraint to the saved setting). Keep the rest.

## 3. `ui/AppViewModel.kt` (EDIT blocks)
a. `updateWifiOnlyDownloads`: `RefreshWorker.schedule(app, replace = true)` → `RefreshWorker.schedule(app)`,
   and replace `downloadingModelId?.let { ModelDownloadWorker.enqueue(app, it) }` with
   `viewModelScope.launch(Dispatchers.IO) { ModelDownloadWorker.reconcile(app); ModelDownloadWorker.wake(app) }`.
b. `downloadModel`: replace `ModelDownloadWorker.enqueue(app, spec.id)` with
   `viewModelScope.launch(Dispatchers.IO) { ModelDownloadWorker.enqueue(app, spec.id) }`. Keep the lines
   around it.
c. `init`: add, after the existing calls,
   `viewModelScope.launch(Dispatchers.IO) { ModelDownloadWorker.reconcile(app); ModelDownloadWorker.wake(app) }`
   so a job left from before a process restart matches the saved setting and is not stuck in backoff.
d. Network callback: add
   ```kotlin
   private fun onNetworkChanged() {
       viewModelScope.launch(Dispatchers.Main) {
           val before = networkDecision
           networkDecision = DownloadPolicy.decision(app)
           if (before != NetworkDecision.ALLOWED && networkDecision == NetworkDecision.ALLOWED) {
               launch(Dispatchers.IO) { ModelDownloadWorker.wake(app) }
           }
       }
   }
   ```
   and make `onAvailable`, `onLost` and `onCapabilitiesChanged` each call `onNetworkChanged()`
   instead of their current body. (The callback object is declared before `init`; a private fun of the
   class can be called from it.)
e. `observeModelDownloads`: add `private var followedWorkId: UUID? = null` next to
   `lastObservedWorkState` (import `java.util.UUID`). Replace `val info = infos.firstOrNull()` with
   `val info = ModelDownloadWorker.pickCurrentWork(infos, followedWorkId)`. In the `info == null` branch
   also set `followedWorkId = null` and `lastObservedWorkState = null`. In both the SUCCEEDED and FAILED
   branches the `wasRunning` condition becomes
   `info.id == followedWorkId && (lastObservedWorkState == WorkInfo.State.RUNNING || lastObservedWorkState == WorkInfo.State.ENQUEUED)`.
   At the end, next to `lastObservedWorkState = info.state`, set `followedWorkId = info.id`.
   `lastObservedWorkState` must be nullable (`WorkInfo.State?`); it already is.

## 4. `MainActivity.kt`
No change needed (`RefreshWorker.schedule(this)` already matches the new signature). Do not edit it.

## 5. Tests: new file `app/src/test/java/app/recall/pods/ModelJobsTest.kt` (JUnit 4, JVM only)
Build `WorkInfo` with its public constructor using named arguments, e.g.
`WorkInfo(id = UUID.randomUUID(), state = WorkInfo.State.SUCCEEDED, tags = setOf("model:a"), runAttemptCount = 0)`.
- `pickCurrentWork`: [SUCCEEDED a, ENQUEUED b] → b, whatever `followingId` is; [SUCCEEDED a, CANCELLED b]
  following a → a; following null → null; following an id not in the list → null; empty list → null.
- `shouldWake`: ENQUEUED/1 → true; ENQUEUED/0 → false; RUNNING/3 → false; BLOCKED/2 → false;
  CANCELLED/4 → false.
- `writerLock("a")` returns the same instance twice; `writerLock("a")` and `writerLock("b")` differ.
- `modelIdOf` on a WorkInfo tagged `"model:gemma"` gives `"gemma"`; with no model tag gives null.
Do not test `buildRequest`, `enqueue`, `reconcile` or `wake` here (they need Android).

Do not change any other behavior, text or file. Do not add dependencies.
