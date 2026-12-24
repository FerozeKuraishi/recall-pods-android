# Ticket L3 · Let people inspect, copy and erase the exact diagnostic report

Recall Pods keeps a local diagnostic log (`diag/AppLogs.kt`). "Email logs" opens `ui/LogReportDialog.kt`,
which today never shows what will be shared, rebuilds the report separately for Copy and for Email (so
a new event in between changes it), copies without marking the data sensitive, and has no way to erase
the saved logs. Turn the dialog into a review screen.

Paths are relative to the repo root; Kotlin sources live in `app/src/main/java/app/recall/pods/`.
You may rewrite `ui/LogReportDialog.kt` with a FILE block. Use EDIT blocks for `diag/AppLogs.kt` and
`MainActivity.kt`.

## 1. `diag/AppLogs.kt` (EDIT blocks; keep everything else)
a. Add `internal const val MAX_NOTE_CHARS = 1000` next to `MAX_EMAIL_CHARS`.
b. Add, inside `object AppLogs`:
   ```kotlin
   /** What a report is built from, read once, so a later event cannot change a draft the person reviewed. */
   data class LogSource(val device: String, val lastCrash: String?, val events: String) {
       val isEmpty: Boolean get() = lastCrash.isNullOrBlank() && events.isBlank()
   }

   /** Reads the saved logs once. Call it off the main thread. */
   fun readSource(context: Context): LogSource { ... }

   /** The exact subject and body for [source] and [userNote]. Pure: the same input always gives the same text. */
   internal fun composeReport(source: LogSource, userNote: String): Pair<String, String> { ... }

   /** The support address from the build, or null when none is configured. */
   fun supportAddress(): String? = BuildConfig.AI_REPORT_EMAIL.trim().takeIf { AiReports.isValidEmail(it) }
   ```
   `readSource` uses exactly the file-reading code now in `buildReport` (under `fileLock`, same
   `runCatching`s) plus `deviceInfo(context)`. `composeReport` builds the subject the way `buildReport`
   does now (using `source.lastCrash`) and the body with
   `buildEmailBody(source.device, userNote.take(MAX_NOTE_CHARS), source.lastCrash, source.events)`.
   `buildReport(context, userNote)` stays, as `composeReport(readSource(context), userNote)`.
c. Replace `fun openEmail(context: Context, userNote: String = "")` with
   `fun openEmail(context: Context, subject: String, body: String)`: same intent code, but it uses the
   given subject and body unchanged and gets the address from `supportAddress()`
   (`val address = checkNotNull(supportAddress()) { "Support email is not configured." }`).
d. `clear(context)` stays as it is (it deletes both files and resets the crash timestamps, so the
   crash banner does not return after a relaunch).

## 2. `ui/LogReportDialog.kt` (FILE block, complete file)
Signature: `internal fun LogReportDialog(onHandedOff: () -> Unit = {}, onCleared: () -> Unit = {}, onClose: () -> Unit)`.
Follow the style of the existing file (AlertDialog, `Recall.colors` as `c`, `recallFieldColors()`,
`imePadding`, `DialogProperties(decorFitsSystemWindows = false)`, scrolling middle part with the error
text outside it).
State (all `rememberSaveable`, so rotation keeps the same snapshot and never re-reads the files):
`note: String`, `loaded: Boolean`, `device: String`, `crash: String` (empty = none), `events: String`,
`drafted: Boolean`, `status: String?` (neutral messages), `error: String?`, plus
`var confirmClear by rememberSaveable { mutableStateOf(false) }`. Also `val scope = rememberCoroutineScope()`
and `val address = remember { AppLogs.supportAddress() }`.
- Load once off Main: `LaunchedEffect(loaded) { if (!loaded) { val s = withContext(Dispatchers.IO) { AppLogs.readSource(context) }; device = s.device; crash = s.lastCrash.orEmpty(); events = s.events; loaded = true } }`.
  `val source = AppLogs.LogSource(device, crash.ifEmpty { null }, events)`;
  `val report = remember(device, crash, events, note) { AppLogs.composeReport(source, note) }`.
  The preview, Copy and Email all use this same `report` (subject = `report.first`, body = `report.second`).
- Title: "Email diagnostic logs". While `!loaded`: a short muted "Preparing the report…" text.
- When `drafted`: only the text "Your email app was opened with this report. It is sent only when you send that email there." (never claim it was sent).
- Otherwise, in the scrolling column:
  1. Muted 13sp text: "Review the report below. It has device and app details, your active AI model name, recent error codes and crash details. Your subscriptions, questions, transcripts and keys are not included. Nothing leaves this phone until you send the email yourself."
  2. `if (address != null) "To: $address"` (text color) else muted "Support email is not set up in this build. Use Copy logs and send the report yourself."
  3. `if (source.isEmpty)` muted: "No errors have been recorded. You can still send your note with the device details."
  4. `OutlinedTextField(value = note, onValueChange = { note = it.take(AppLogs.MAX_NOTE_CHARS) }, label = { Text("Note for the developer (optional)") }, supportingText = { Text("Included in the email · ${note.length}/${AppLogs.MAX_NOTE_CHARS}") }, modifier = Modifier.fillMaxWidth(), colors = recallFieldColors())`.
  5. Label "Report preview" (labelMedium, muted), then `Text("${report.first}\n\n${report.second}", fontSize = 11.sp, lineHeight = 15.sp, fontFamily = FontFamily.Monospace, color = c.text, modifier = Modifier.fillMaxWidth().border(1.dp, c.border, RoundedCornerShape(6.dp)).padding(12.dp))`.
  6. A `FlowRow` (or Row) with `TextButton("Copy logs")` and `TextButton("Clear saved logs")` (the second
     in `c.danger`, enabled only when `!source.isEmpty`).
  7. `status?.let { Text(it, fontSize = 12.sp, color = c.muted) }`.
  Below the scrolling part: `error?.let { Text(it, color = c.danger) }`.
- Copy: `val cm = context.getSystemService(ClipboardManager::class.java)`; if null → `error = "Copying isn't available here. Use Open email app instead."`. Otherwise
  `val clip = ClipData.newPlainText("Recall Pods logs", "${report.first}\n\n${report.second}")`,
  `clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }`,
  `cm.setPrimaryClip(clip)` inside try/catch (any exception → same error text); on success
  `status = "Logs copied. They are marked sensitive, so the keyboard will not suggest them."`, `error = null`.
- Open email (confirm button "Open email app", enabled only when `loaded && address != null`): call
  `AppLogs.openEmail(context, report.first, report.second)`; on success `onHandedOff()` and
  `drafted = true`; `ActivityNotFoundException` → `error = "No email app is set up on this phone. Use Copy logs and send the report to $address."`;
  other exceptions → `error = "Could not open an email draft. Use Copy logs and send the report to $address."`.
  When `drafted`, the confirm button is "Close" (calls `onClose`). The dismiss button "Cancel" shows only
  when not drafted. `onDismissRequest = onClose`.
- Clear: the "Clear saved logs" button sets `confirmClear = true`. When `confirmClear`, show a second
  `AlertDialog` (containerColor `c.surface`): title "Clear saved logs?", text "This deletes the saved error list and the last crash report from this phone. It can't be undone.",
  confirm `TextButton("Clear", color c.danger)` → `confirmClear = false; scope.launch { val s = withContext(Dispatchers.IO) { AppLogs.clear(context); AppLogs.readSource(context) }; device = s.device; crash = s.lastCrash.orEmpty(); events = s.events; status = "Saved logs cleared."; error = null; onCleared() }`,
  dismiss `TextButton("Keep")` → `confirmClear = false`.
Imports you will need include `android.content.ActivityNotFoundException`, `android.content.ClipData`,
`android.content.ClipboardManager`, `android.os.PersistableBundle`, `androidx.compose.foundation.border`,
`androidx.compose.foundation.shape.RoundedCornerShape`, `androidx.compose.foundation.layout.FlowRow`
(with `@OptIn(ExperimentalLayoutApi::class)` on the function) or `Row`, `androidx.compose.runtime.LaunchedEffect`,
`androidx.compose.runtime.remember`, `androidx.compose.runtime.rememberCoroutineScope`,
`androidx.compose.ui.text.font.FontFamily`, `kotlinx.coroutines.Dispatchers`, `kotlinx.coroutines.launch`,
`kotlinx.coroutines.withContext`, `app.recall.pods.diag.AppLogs`. `BuildConfig` is no longer needed here.
`c.border`, `c.danger`, `c.muted`, `c.text`, `c.accent`, `c.surface` exist.

## 3. `MainActivity.kt` (EDIT block)
`LogReportDialog(onHandedOff = { vm.dismissCrashBanner() }) { showLogDialog = false }` →
`LogReportDialog(onHandedOff = { vm.dismissCrashBanner() }, onCleared = { vm.dismissCrashBanner() }) { showLogDialog = false }`.

## 4. Tests: new file `app/src/test/java/app/recall/pods/LogReviewTest.kt` (JUnit 4, JVM only)
Use `AppLogs.LogSource(device = "dev", lastCrash = ..., events = ...)` and `AppLogs.composeReport`.
- The same source and note give identical subject and body twice.
- A source with a crash gives a subject containing "crash"; without a crash it does not.
- The note appears in the body; a note of 5000 "x" characters is cut so the body contains at most
  `AppLogs.MAX_NOTE_CHARS` consecutive "x" characters (check `"x".repeat(MAX_NOTE_CHARS + 1)` is absent and
  `"x".repeat(MAX_NOTE_CHARS)` is present).
- A token in the note (`"my key hf_abcdefghijkl"`) is redacted in the body (the body does not contain `hf_abcdefghijkl`).
- An empty source: `isEmpty` is true and the body contains "(none recorded)"; a source with events is not empty.
- A snapshot is frozen: compose a report from a source, then build a NEW source with one more event
  line; the first report's body is unchanged (compare to a second compose of the first source) and does
  not contain the new line.

Do not change any other behavior, text or file. Do not add dependencies.
