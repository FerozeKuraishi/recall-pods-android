# Ticket L2 · One safe diagnostic event per failure, and no raw error text

Recall Pods (Kotlin, Android) keeps a local diagnostic log through `AppLogs.record(component, event, error, status)`.
`record` already stores only an event code, the exception class, an optional numeric status and app
stack frames (never messages). Remaining problems:
1. Network errors carry the full URL in their message: `feed/Net.kt` throws `IOException("HTTP ${r.code} for $url")`
   and `DownloadRejected("HTTP ${r.code} for $url")`, and the checksum error names the file. Those
   messages reach the screen (snackbars) and, for model downloads, the WorkManager database (`errorData(e.message)`).
   Private feed URLs can contain secret tokens.
2. One failure is logged twice: `Sync` records `episode_download_failed` / `show_refresh_failed` and then
   the view model calls `postError(...)`, which records `refresh_failed`, `subscribe_downloads_incomplete`
   or `episode_choice_downloads_incomplete` again. `ModelDownloadWorker` records `model_download_failed`
   and the view model records it again when it sees the FAILED job.
3. A model download stopped by WorkManager (user pause, replaced job) can be caught by
   `catch (e: Exception)` in the worker and logged as a failure.
4. HTTP status codes are not passed to `record`, so the log loses the most useful detail.

Paths are relative to the repo root; Kotlin sources live in `app/src/main/java/app/recall/pods/`.
Use EDIT blocks for `ui/AppViewModel.kt` and `data/Sync.kt` (you see excerpts). You may rewrite
`feed/Net.kt` and `work/ModelDownloadWorker.kt` with FILE blocks, keeping everything not named here.

## 1. `feed/Net.kt`
- `class DownloadRejected(message: String, val status: Int? = null) : IOException(message)` (keep the doc comment).
- New, next to it: `/** The server answered with an HTTP error status. The message never contains the address. */ class HttpError(val status: Int) : IOException("HTTP $status")`.
- `getString`: `throw HttpError(r.code)` instead of the IOException with the URL.
- `download`: `throw DownloadRejected("HTTP ${r.code}", r.code)` and `throw HttpError(r.code)`.
- Checksum: `throw DownloadRejected("Checksum mismatch: the downloaded file is damaged.")` (no file name,
  no hashes; keep the text "Checksum mismatch", a test looks for it).
- Nothing else in Net changes.

## 2. New file `app/src/main/java/app/recall/pods/diag/ErrorText.kt`
```kotlin
package app.recall.pods.diag

/** Short, safe text for the screen and safe numbers for the log. Never repeats an exception message. */
object ErrorText {
    fun statusOf(e: Throwable?): Int? = when (e) {
        is DownloadRejected -> e.status
        is HttpError -> e.status
        else -> null
    }

    fun describe(e: Throwable?): String { ... }
}
```
`describe` rules, in this order:
- `DownloadRejected` with `status == null` → `"The downloaded file was damaged. Try again."`
- status 401 or 403 → `"The server refused access (HTTP $s)."`
- status 404 or 410 → `"The file is no longer at its address (HTTP $s)."`
- any other status → `"The server answered with an error (HTTP $s)."`
- `ResponseTooLarge` → `"This is too large to load (more than ${e.limitBytes / (1024 * 1024)} MB)."`
- `java.net.UnknownHostException`, `java.net.ConnectException`, `java.net.SocketTimeoutException`,
  `java.net.NoRouteToHostException` → `"Could not reach the server. Check your connection."`
- any other `java.io.IOException` → `"The connection failed. Check your connection and try again."`
- otherwise → `"Something went wrong (${e?.javaClass?.simpleName ?: "unknown error"})."`
Imports: `app.recall.pods.feed.DownloadRejected`, `app.recall.pods.feed.HttpError`, `app.recall.pods.feed.ResponseTooLarge`.

## 3. `data/Sync.kt` (EDIT blocks)
- In the per-episode `catch (e: Exception)`: `AppLogs.record("Sync", "episode_download_failed", e, ErrorText.statusOf(e))`
  and `if (firstError == null) firstError = ErrorText.describe(e)`.
- In the outer `catch (e: Exception)`: `AppLogs.record("Sync", "show_refresh_failed", e, ErrorText.statusOf(e))`
  and the `SyncResult` error argument becomes `ErrorText.describe(e)`.
- Import `app.recall.pods.diag.ErrorText`. Nothing else changes (WifiOnlyBlocked and cancellation are
  already excluded from logging).

## 4. `work/ModelDownloadWorker.kt`
- Output data holds a code, never text: replace `errorData(msg: String)` with
  `private fun errorData(code: String, status: Int? = null) = Data.Builder().putString(KEY_ERROR, code).apply { if (status != null) putInt(KEY_STATUS, status) }.build()`
  and add `const val KEY_STATUS = "status"` next to `KEY_ERROR`. Codes (add as `const val` in the companion):
  `ERR_MISSING_ID = "missing_id"`, `ERR_NO_URL = "no_url"`, `ERR_NOT_FILE = "not_file"`, `ERR_NO_SPACE = "no_space"`,
  `ERR_CANCELLED = "cancelled"`, `ERR_REJECTED = "rejected"`, `ERR_CHECKSUM = "checksum"`, `ERR_NETWORK = "network"`,
  `ERR_FAILED = "failed"`. Use them at every existing `Result.failure(errorData(...))`:
  missing id, no URL, not file-backed, not enough storage, `InterruptedException` → cancelled;
  `DownloadRejected` → `ERR_CHECKSUM` when `e.status == null`, else `ERR_REJECTED` with `e.status`;
  give-up after repeated IOExceptions → `ERR_NETWORK` with `ErrorText.statusOf(e)`; the last
  `catch (e: Exception)` → `ERR_FAILED`.
- Pass the status when recording: `AppLogs.record("ModelDownload", "model_download_failed", e, ErrorText.statusOf(e))`.
- Stopping is not a failure: add `catch (e: kotlinx.coroutines.CancellationException) { throw e }` (import it)
  directly after `catch (e: InterruptedException)`, and at the very start of the `IOException` branch add
  `if (isStopped) return@withLock Result.failure(errorData(ERR_CANCELLED))` (no record, no failure count).
  Use the label that matches the enclosing lambda in the file (it is `writerLock(spec.id).withLock { ... }`).
- New pure function in the companion (unit tested):
  ```kotlin
  /** What the screen says when a model download job failed. */
  internal fun failureText(code: String?, status: Int, modelName: String): String = when (code) {
      ERR_NO_SPACE -> "Not enough free storage for $modelName. Free some space, then download it again."
      ERR_REJECTED -> when (status) {
          401, 403 -> "The download server refused access to $modelName (HTTP $status)."
          404, 410 -> "$modelName is no longer at its download address (HTTP $status)."
          else -> "The download server refused $modelName (HTTP $status)."
      }
      ERR_CHECKSUM -> "The download of $modelName was damaged and was discarded. Download it again."
      ERR_NETWORK -> "The download of $modelName kept failing. Check your connection, then download it again."
      else -> "The download of $modelName did not finish. Try again."
  }
  ```
- Import `app.recall.pods.diag.ErrorText`. Keep everything else (writer lock, gate, failure counter,
  `pickCurrentWork`, `shouldWake`, `buildRequest`, `enqueue`, `reconcile`, `wake`).

## 5. `ui/AppViewModel.kt` (EDIT blocks)
- FAILED branch of `observeModelDownloads`: replace the two lines reading `KEY_ERROR` and calling `postError`
  with
  ```kotlin
  val name = ModelDownloadWorker.modelIdOf(info)?.let { id -> catalog.firstOrNull { it.id == id }?.displayName } ?: "the model"
  postNotice(ModelDownloadWorker.failureText(info.outputData.getString(ModelDownloadWorker.KEY_ERROR), info.outputData.getInt(ModelDownloadWorker.KEY_STATUS, 0), name), isError = true)
  ```
  (the worker already recorded the event).
- `refresh()`: `if (failed.isNotEmpty()) postError("Sync", "refresh_failed", summary) else postInfo(summary)`
  → `postNotice(summary, isError = failed.isNotEmpty())` (Sync already recorded each failure).
- `subscribe(...)`: the `postError("Sync", "subscribe_downloads_incomplete", "<text>")` call becomes
  `postNotice("<same text>", isError = true)`.
- `setEpisodeSelection` flow: the `postError("Sync", "episode_choice_downloads_incomplete", "<text>")` call
  becomes `postNotice("<same text>", isError = true)`.
- `launchIO`'s generic catch: `postError("App", "action_failed", e.message ?: e.javaClass.simpleName, e)` →
  `postError("App", "action_failed", ErrorText.describe(e), e)`.
- `reloadStorage`: the text `"Could not check storage: ${e.message}"` → `"Could not check storage. Try Refresh in Storage."`.
- Import `app.recall.pods.diag.ErrorText`. Do not touch other catches.

## 6. Tests: new file `app/src/test/java/app/recall/pods/ErrorEventsTest.kt` (JUnit 4, JVM only)
Use a sentinel URL `val secret = "https://feeds.example.com/private/SENTINELTOKEN123?key=SENTINELKEY456"`.
- `ErrorText.describe` for `HttpError(404)`, `HttpError(401)`, `HttpError(500)`, `DownloadRejected("HTTP 403", 403)`,
  `DownloadRejected("Checksum mismatch: the downloaded file is damaged.")`, `java.net.UnknownHostException(secret)`,
  `java.net.SocketTimeoutException(secret)`, `java.io.IOException(secret)`, `IllegalStateException(secret)`, `null`:
  check the expected text, and that NONE of the results contains "SENTINEL".
- `ErrorText.statusOf`: 404 for `HttpError(404)`, 403 for `DownloadRejected("x", 403)`, null for `IOException()` and null.
- `HttpError(404).message == "HTTP 404"`.
- `ModelDownloadWorker.failureText` for each code (no_space, rejected 401/404/500, checksum, network,
  failed, null) contains the model name and never "SENTINEL"; the rejected texts contain "HTTP <status>".
- `AppLogs.formatEvent("2026-01-01 00:00:00Z", "Sync", "episode_download_failed", HttpError(404), 404)` contains
  `"status=404"` and `"error=app.recall.pods.feed.HttpError"` and not "SENTINEL" (formatEvent is internal in `app.recall.pods.diag.AppLogs`).
Existing tests must keep passing (one checks a checksum error message contains "Checksum mismatch").

Do not change any other behavior, text or file. Do not add dependencies.
