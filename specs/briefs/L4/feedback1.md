Good work: it builds and all tests pass. One fix in `ui/AppViewModel.kt` `reload()` only (EDIT blocks):

1. Race: `reload()` reads `AppLogs.hasPendingCrash(app)` without waiting for the startup task, so it can
   read `false` before the historical-crash capture finished and then overwrite the `true` that the
   `init` coroutine set. Call `AppLogs.awaitStartup()` inside the IO block before `hasPendingCrash`.
2. Readability: undo the `Triple(...) to pendingCrash` change. Restore the original `Triple(...)` result
   and the original `shows = snapshot.first`, `inbox = snapshot.second`, `snapshot.third.first`,
   `snapshot.third.second` lines. Instead declare `var pendingCrash = false` on the line before
   `val snapshot = try {`, and inside `withContext(Dispatchers.IO) {` set
   `AppLogs.awaitStartup(); pendingCrash = AppLogs.hasPendingCrash(app)` before the Triple.
   Keep `pendingCrashBanner = pendingCrash` where it is now.
Change nothing else.
