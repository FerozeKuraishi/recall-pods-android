# Ticket L1 · Keep private data out of diagnostic logs

Recall Pods keeps a small local diagnostic log (`diag/AppLogs.kt`) that the user can later email. Today
`AppLogs.record(tag, message, error)` stores the caller's free text and `error.stackTraceToString()`.
Callers put search terms, show and episode titles, server addresses and exception messages (which can
contain full feed URLs) into it. A regex scrubber only removes a few token shapes. This must stop.

## Rule
The log may contain ONLY: UTC time, a component name, a fixed event code, exception class names
(including causes), an optional numeric status code, and stack frames whose class starts with
`app.recall.pods`. It must NEVER contain a free-text message, any throwable message, URLs, titles,
search text, server addresses, model file names, or prompts. This applies to the events file, the crash
file, Logcat and the email body.

## Change `app/src/main/java/app/recall/pods/diag/AppLogs.kt` (send the whole new file)
1. Replace `record(tag, message, error)` with
   `fun record(component: String, event: String, error: Throwable? = null, status: Int? = null)`.
2. Add `internal fun safeCode(value: String, fallback: String): String`: returns `value` only if it
   matches `^[a-z][a-z0-9_]{0,47}$` (event) — for components use `safeComponent` with
   `^[A-Za-z][A-Za-z0-9]{0,23}$` — otherwise returns the fallback (`"invalid_event"` /
   `"App"`). Never transform free text into a code.
3. Add `internal fun safeFrames(error: Throwable?, max: Int = MAX_STACK_LINES): List<String>`: walk the
   cause chain (stop at 5 causes and on cycles). For each throwable add a line
   `"caused by " + javaClass.name` for causes (the first one is the top class), and for each
   `StackTraceElement` whose `className` starts with `app.recall.pods` add
   `"  at ${className}.${methodName}(${fileName}:${lineNumber})"`. Stop when `max` lines are reached.
   Never call `message`, `localizedMessage`, `toString()` or `stackTraceToString()` on a throwable.
4. Add `internal fun formatEvent(timestamp: String, component: String, event: String, error: Throwable?, status: Int?): String`
   producing: `"$timestamp [$component] $event"` + (`" error=" + error.javaClass.name` if error) +
   (`" status=$status"` if status) + newline + frame lines (from `safeFrames`, error class line
   excluded since it is already on the first line), each followed by a newline. Component and event
   go through the safe-code functions.
5. `record` writes `formatEvent(...)` to the events file exactly as today (same lock, same
   `trimToTail(..., MAX_LOG_BYTES)`), and calls `Log.w("RecallPods/$component", <the same safe entry>)`
   WITHOUT passing the throwable.
6. `writeJavaCrash`: replace `scrub(trace).lines()...` with `safeFrames(throwable, MAX_STACK_LINES * 2)`
   (first line = `throwable.javaClass.name`). Keep time, type, thread name, device line and the events tail.
7. `captureHistoricalCrash`: drop `top.description` and the trace stream entirely (native traces are
   binary and descriptions can hold anything). Keep time, type (reason name), `Status: ${top.status}`
   and the device line. Remove the now-unused `traceSnippet`.
8. Old logs written by earlier versions may hold private text. Add a pref key `log_format` (Int).
   In `install`, if `prefs.getInt("log_format", 1) < 2`, delete the events file and the crash file,
   then set it to 2. Do this before `captureHistoricalCrash`.
9. `deviceInfo`: do not print `model.displayName` when `model.id` starts with `"imported:"` (it is a
   user file name); print `"Imported model"` instead. Built-in names stay.
10. `trimToTail`: when a single line is longer than the cap, the byte slice can start inside a multi-byte
    UTF-8 character. Advance `start` past continuation bytes (`(b.toInt() and 0xC0) == 0x80`) so the
    result decodes cleanly and stays within `maxBytes`.
11. Keep `scrub` (it still cleans the user's own note in `buildEmailBody`) and also make it replace the
    query and fragment of any URL: `(https?://[^\s?#]+)[?#]\S*` → `$1?[redacted]`.
12. `buildEmailBody`: when cutting to `MAX_EMAIL_CHARS`, do not split a surrogate pair.
Everything else in the file (crash banner prefs, clear, buildReport, openEmail) stays as it is.

## Update every caller (EDIT blocks; excerpts below show each call with context)
Map each call to `AppLogs.record(component, event_code, throwable?, status?)` using these codes. Keep the
text shown to the user on screen exactly as it is; only what goes to the log changes.
- Sync.kt episode download failure → `AppLogs.record("Sync", "episode_download_failed", e)`
- Sync.kt show failure → `AppLogs.record("Sync", "show_refresh_failed", e)`
- PlaybackService.kt player error → `AppLogs.record("Playback", "player_error", error, error.errorCode)`
- ModelDownloadWorker.kt (both) → `AppLogs.record("ModelDownload", "model_download_failed", e)`
- AppViewModel.kt: change `postError(tag: String, text: String, error: Throwable? = null)` to
  `postError(tag: String, event: String, text: String, error: Throwable? = null)` and inside it call
  `AppLogs.record(tag, event, error)`. Then give every caller its code:
  Library → `library_load_failed`; Storage → `storage_check_failed`; ModelDownload →
  `model_download_failed`; App (generic catch) → `action_failed`; Sync refresh summary →
  `refresh_failed`; Remove → `remove_failed`; Search → `search_failed`; Sync after subscribe →
  `subscribe_downloads_incomplete`; Sync after episode choice → `episode_choice_downloads_incomplete`;
  AiCore → `system_ai_download_failed`; ImportModel → `model_import_failed`; LocalServer →
  `server_probe_failed`; Summarize → `summarize_failed`; Ask → `ask_failed`.
  Direct `AppLogs.record(...)` calls in AppViewModel use the same codes.
- In `summarize` the error is recorded with `AppLogs.record("Summarize", ...)` and then, when the
  episode page is not open, `postError("Summarize", text)` records it a second time. Log it once: keep
  the `AppLogs.record` and replace that `postError` with setting the message directly
  (`messageIsError = true; message = text`).

## Tests: replace `app/src/test/java/app/recall/pods/DownloadAndLogsTest.kt` (whole file)
Keep the two download-policy tests and the trimToTail test exactly. Update the scrub test for the new
URL rule. Add (package `app.recall.pods`, JUnit 4, `org.junit.Assert.*`):
- `formatEvent leaves out every private sentinel`: build
  `IllegalStateException("open https://feeds.example.com/private/feed.xml?token=SIGNED123 for My Secret Show", IOException("Bearer abc.def Authorization: Basic dXNlcjpwYXNz query=where did the lander land prompt=Summarize this"))`
  and call `formatEvent("2026-12-23 10:00:00Z", "Search", "search_failed", e, 404)`. Assert the output
  contains `"[Search] search_failed"`, `"error=java.lang.IllegalStateException"`, `"status=404"`,
  `"caused by java.io.IOException"` and `"at app.recall.pods."`, and contains none of: `feeds.example.com`,
  `SIGNED123`, `My Secret Show`, `abc.def`, `dXNlcjpwYXNz`, `lander`, `Summarize this`, `token=`.
- `free text is never accepted as an event code`: `safeCode("Search failed for 'my query'", "invalid_event")`
  is `"invalid_event"`; `safeCode("search_failed", "invalid_event")` is `"search_failed"`;
  `safeComponent("Sync")` is `"Sync"` and `safeComponent("http://x")` is `"App"`.
- `frames are limited to the app and capped`: an exception with 100 app frames
  (set `stackTrace = Array(100) { StackTraceElement("app.recall.pods.X", "m$it", "X.kt", it) }`) plus
  2 frames from `java.lang.Thread` gives at most `MAX_STACK_LINES` lines from `safeFrames` and none
  containing `java.lang.Thread`.
- `cause cycles do not loop`: two exceptions that are each other's cause (use `initCause`) → `safeFrames`
  returns without hanging.
- `trimToTail keeps a long multibyte line within the cap`: `"é".repeat(40_000)` trimmed to
  `MAX_LOG_BYTES` is at most `MAX_LOG_BYTES` bytes and does not contain `'\uFFFD'`.
- `email body never exceeds the limit or splits an emoji`: note `"😀".repeat(15_000)` → length
  `<= MAX_EMAIL_CHARS` and no lone surrogate (`body.none { it.isSurrogate() } ||` every high surrogate is
  followed by a low one).
- Keep the existing email-body test but drop its expectations about raw event text being scrubbed only
  where they still hold.
