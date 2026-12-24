# Ticket L4 · Make error messages and crash recovery reliable

Recall Pods (Kotlin, Jetpack Compose M3) shows short messages in a snackbar. Today NO snackbar ever
appears: in `MainActivity.kt` the effect `LaunchedEffect(vm.message) { ...; vm.clearMessage(); snackbar.showSnackbar(...) }`
clears its own key, which cancels the effect while `showSnackbar` is still suspended. The same text
posted twice is also lost, because the key does not change. The crash banner disappears as soon as
"Email logs" is tapped, even when the person then cancels. The crash recorder does disk work on the
main thread at app start, the crash path calls heavy code, and a low-memory kill is shown as a crash.

Paths below are relative to the repo root; Kotlin sources live in `app/src/main/java/app/recall/pods/`.
Use EDIT blocks for `AppViewModel.kt` (you only see excerpts) and for other existing files unless told
to write the whole file. New files use FILE blocks.

## 1. New file `app/src/main/java/app/recall/pods/ui/UiMessage.kt`
```kotlin
package app.recall.pods.ui

/** One message for the snackbar. Every post gets a new [id], so the same text posted twice shows twice. */
data class UiMessage(val id: Long, val text: String, val isError: Boolean)

/** Hands out increasing ids. Not thread-safe by itself; the view model only calls it from the main thread or under its own lock. */
internal class UiMessageIds {
    private var last = 0L
    fun next(text: String, isError: Boolean): UiMessage = UiMessage(++last, text, isError)
}

/** The message left after the snackbar for [id] has been handled: a newer message is kept. */
internal fun UiMessage?.afterConsuming(id: Long): UiMessage? = if (this?.id == id) null else this
```
Write it exactly like that (you may improve wording of comments only). `UiMessageIds.next` must be
`@Synchronized` (the view model posts from IO coroutines too).

## 2. `ui/AppViewModel.kt` (EDIT blocks only)
a. Replace
   `var message by mutableStateOf<String?>(null)` and `var messageIsError by mutableStateOf(false)` with
   `var uiMessage by mutableStateOf<UiMessage?>(null); private set` and `private val messageIds = UiMessageIds()`.
b. `postInfo(text)` sets `uiMessage = messageIds.next(text, isError = false)`.
   `postError(tag, event, text, error)` keeps `AppLogs.record(tag, event, error)` and sets
   `uiMessage = messageIds.next(text, isError = true)`.
   Add `private fun postNotice(text: String, isError: Boolean) { uiMessage = messageIds.next(text, isError) }`
   and make `postInfo` call it.
c. Replace `fun clearMessage()` with `fun consumeMessage(id: Long) { uiMessage = uiMessage.afterConsuming(id) }`.
d. Every remaining direct assignment `message = <expr>` becomes `postInfo(<expr>)` (keep the
   expression unchanged, including `if (ok) ... else ...`). They are in: `cleanStorage` (the
   "removed · freed" text), the "no longer in your library" branch, `downloadModel` (Import ...),
   `cancelModelDownload`, the system AI download result, the model removal result, the import result,
   the crash guard reset, the engine unload, `debugRunRefreshWorker`, `debugRunCleanupWorker`.
   In the summary catch block, replace `{ messageIsError = true; message = text }` with
   `postNotice(text, isError = true)` (it is already recorded just above, so do NOT call postError there).
   When the original was `else message = ...` write `else postInfo(...)`.
e. Crash banner off the main thread. Change
   `var pendingCrashBanner by mutableStateOf(AppLogs.hasPendingCrash(app)); private set` to
   `var pendingCrashBanner by mutableStateOf(false); private set`. In `init`, after the existing calls,
   add:
   ```kotlin
   viewModelScope.launch {
       val pending = withContext(Dispatchers.IO) { AppLogs.awaitStartup(); AppLogs.hasPendingCrash(app) }
       pendingCrashBanner = pending
   }
   ```
   In `reload()`, the line `pendingCrashBanner = AppLogs.hasPendingCrash(app)` runs on Main. Move the
   check into the existing `withContext(Dispatchers.IO) { ... }` block: compute
   `val pendingCrash = AppLogs.hasPendingCrash(app)` inside the IO block (return it together with the
   snapshot, e.g. change the block to return `snapshot to pendingCrash`, or add a local `var` assigned
   inside the IO block before the Triple) and assign `pendingCrashBanner = pendingCrash` where the old
   line was. Keep everything else in `reload()` unchanged.
f. `dismissCrashBanner()` must not do disk work on Main:
   `fun dismissCrashBanner() { pendingCrashBanner = false; viewModelScope.launch(Dispatchers.IO) { AppLogs.dismissPendingCrash(app) } }`.

## 3. `MainActivity.kt`
a. Replace the whole `LaunchedEffect(vm.message) { ... }` block with:
   ```kotlin
   val pendingMessage = vm.uiMessage
   LaunchedEffect(pendingMessage?.id) {
       val msg = pendingMessage ?: return@LaunchedEffect
       val result = snackbar.showSnackbar(
           message = msg.text,
           actionLabel = if (msg.isError) "Email logs" else null,
           withDismissAction = msg.isError,
           duration = if (msg.isError) SnackbarDuration.Long else SnackbarDuration.Short,
       )
       // Consumed only after it was shown, so rotation or a newer message never loses it silently.
       vm.consumeMessage(msg.id)
       if (result == SnackbarResult.ActionPerformed) showLogDialog = true
   }
   ```
b. The crash banner's "Email logs" link must NOT dismiss the banner: `TextLink("Email logs", { showLogDialog = true }, arrow = false)`.
   "Dismiss" still calls `vm.dismissCrashBanner()`.
c. `LogReportDialog { showLogDialog = false }` becomes
   `LogReportDialog(onHandedOff = { vm.dismissCrashBanner() }) { showLogDialog = false }`.

## 4. `ui/LogReportDialog.kt`
- New signature: `internal fun LogReportDialog(onHandedOff: () -> Unit = {}, onClose: () -> Unit)`.
- In `openEmail()`, replace `AppLogs.dismissPendingCrash(context)` with `onHandedOff()` (called only
  after `AppLogs.openEmail` returned without throwing). Cancelling or copying must not dismiss anything.

## 5. `diag/AppLogs.kt`
Rewrite the parts named here; keep every other function and all existing behavior and texts.
a. A single background writer:
   ```kotlin
   private val writer: java.util.concurrent.ExecutorService =
       java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "AppLogs").apply { isDaemon = true } }
   private val startup = java.util.concurrent.CountDownLatch(1)
   ```
   (use imports, not fully qualified names). Add
   `suspend fun awaitStartup() { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { startup.await(5, java.util.concurrent.TimeUnit.SECONDS) } }`
   (again with imports).
b. `install(context)`: keep setting `appContext` and installing the uncaught handler FIRST and
   synchronously (it must be in place before anything else). Then submit the old-format purge and
   `captureHistoricalCrash` to `writer` as ONE task, each in its own `runCatching`, and call
   `startup.countDown()` in a `finally` at the end of that task. Nothing else in `install` touches disk.
   The handler becomes:
   ```kotlin
   Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
       try { writeJavaCrash(app, thread, throwable) } catch (_: Throwable) { }
       finally {
           if (previous != null) previous.uncaughtException(thread, throwable)
           else { android.os.Process.killProcess(android.os.Process.myPid()); kotlin.system.exitProcess(10) }
       }
   }
   ```
c. `record(...)`: build the entry on the caller thread (as now: `formatEvent(nowUtc(), ...)`), then
   do the file append on `writer` (`writer.execute { synchronized(fileLock) { runCatching { ... same file code ... } } }`),
   wrapped so a rejected execution is ignored (`runCatching { writer.execute { ... } }`). Keep the
   `Log.w` call on the caller thread.
d. `writeJavaCrash` must stay minimal and bounded: replace `deviceInfo(context)` there with a new
   `private fun basicDeviceInfo(): String` that only uses `BuildConfig` and `Build` fields (same text as
   the `getOrElse` fallback in `deviceInfo`; make that fallback call `basicDeviceInfo()` too). Keep
   reading the events file (it is capped at 32 KiB) and keep `commit()` for the timestamp.
e. Separate low-memory kills from crashes. Add pure, testable helpers (internal, in `AppLogs`):
   ```kotlin
   internal enum class ExitKind { CRASH, LOW_MEMORY, IGNORE }
   internal fun classifyExit(reason: Int): ExitKind = when (reason) {
       ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_ANR -> ExitKind.CRASH
       ApplicationExitInfo.REASON_LOW_MEMORY -> ExitKind.LOW_MEMORY
       else -> ExitKind.IGNORE
   }
   internal fun exitReport(reason: Int, status: Int, timestamp: String, device: String): String
   ```
   `exitReport` returns the same 4-line text the current code builds ("Time: ..", "Type: ..",
   "Status: ..", "Device: ..", each followed by a newline), with "Type" from the existing `when`
   (drop the low-memory case from it: low memory is never a crash report now).
   In `captureHistoricalCrash`: keep the `KEY_LAST_EXIT_TS` de-duplication exactly as now (a given exit
   is handled once). Then: `IGNORE` → return; `LOW_MEMORY` → write one event with the same format as
   `record` (`formatEvent(formatUtc(top.timestamp), "App", "exit_low_memory", null, null)` appended to the
   events file through the same trimmed-append code; factor that append into a
   `private fun appendEvent(context: Context, entry: String)` used by both `record`'s writer task and here)
   and return WITHOUT touching `KEY_LAST_CRASH_TS` or the crash file; `CRASH` → as now, using
   `exitReport(...)`. `captureHistoricalCrash` never reads trace streams.

## 6. Tests: new file `app/src/test/java/app/recall/pods/RecoveryTest.kt` (JUnit 4, plain JVM, no Android calls)
- Two `next("Same text", true)` calls give different ids and equal text.
- `afterConsuming`: consuming the current id gives null; consuming an older id keeps the newer
  message; null stays null.
- A sequence: post A, post B (before A was shown), consume A's id → B is still pending.
- `AppLogs.classifyExit` for `ApplicationExitInfo.REASON_CRASH_NATIVE`, `REASON_ANR` → CRASH,
  `REASON_LOW_MEMORY` → LOW_MEMORY, `REASON_EXIT_SELF`, `REASON_USER_REQUESTED`, `REASON_CRASH` → IGNORE
  (Java crashes are written by the uncaught handler instead).
- `AppLogs.exitReport(ApplicationExitInfo.REASON_ANR, 0, "2026-01-01 00:00:00Z", "dev")` contains
  "Type: App not responding (ANR)" and "Device: dev"; the native crash report contains "Type: Native crash".
These tests are in package `app.recall.pods`, so use `app.recall.pods.ui.UiMessageIds`,
`app.recall.pods.ui.afterConsuming` and `app.recall.pods.diag.AppLogs` (all internal, same module: OK).
`ApplicationExitInfo` constants are compile-time ints, safe in JVM tests.

Do not change any other behavior, text or file. Do not add dependencies.
