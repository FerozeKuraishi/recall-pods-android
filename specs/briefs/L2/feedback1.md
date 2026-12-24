Good work. Two fixes (EDIT blocks only):

1. `app/src/main/java/app/recall/pods/diag/ErrorText.kt`, `describe`: the status rules only look at
   `HttpError`, so `DownloadRejected("HTTP 403", 403)` falls through to "The connection failed...".
   Replace the `if (e is HttpError) { val s = e.status ... }` block with one that uses
   `val s = statusOf(e)` and runs `if (s != null) return when (s) { ... }` (same three texts), placed
   right after the checksum rule.
2. `app/src/main/java/app/recall/pods/ui/AppViewModel.kt`, `postError`: record the status too:
   `AppLogs.record(tag, event, error, ErrorText.statusOf(error))`.
Change nothing else.
