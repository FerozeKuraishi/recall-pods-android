# Ticket N2 · Enforce the download setting during every transfer

`DownloadPolicy.decision(context)` (already written, shown below) says whether app-managed downloads may
run now: `ALLOWED`, `WAIT_FOR_WIFI` or `WAIT_FOR_CONNECTION`. Today it is only checked once per batch
before episode downloads start, never during a file, never per episode, and never in the AI model
download worker. A transfer that starts on Wi-Fi keeps going after the phone falls back to mobile data.

## 1. New file `app/src/main/java/app/recall/pods/policy/DownloadGate.kt` (whole file)
```kotlin
package app.recall.pods.policy
/** Re-checks the download setting while a transfer runs. Not thread-safe; one per transfer. */
class DownloadGate(
    private val decide: () -> NetworkDecision,
    private val now: () -> Long = System::currentTimeMillis,
    private val everyMs: Long = 1_000,
)
```
- `fun checkNow()`: calls `decide()` and records the time; if the result is not `ALLOWED`, throws
  `WifiOnlyBlocked(DownloadPolicy.waitingMessage(result))`.
- `fun check()`: like `checkNow()`, but returns immediately when the previous check was less than
  `everyMs` ago (the first call always checks). Used from progress callbacks, which run per 64 KB.
- `companion object { fun forContext(context: Context) = DownloadGate({ DownloadPolicy.decision(context) }) }`
  (`DownloadPolicy.decision` re-reads the preference each time, so tightening the setting mid-download
  takes effect at the next check.)

## 2. `app/src/main/java/app/recall/pods/data/Sync.kt` (send the whole new file)
- `downloadEpisode(context, store, ep, gate: DownloadGate, onProgress)`: call `gate.checkNow()` before
  `Net.download`, and call `gate.check()` inside the progress callback before the caller's
  `onProgress`. `Net.download` writes to `<file>.part` and only renames on completion, so a stop never
  marks partial audio as downloaded; keep `store.setFile` after `Net.download` returns.
- `refreshShow`: remove the one-time `canDownloadNow` batch check. Create one
  `DownloadGate.forContext(context)` for the show. Loop over `plan.download` as today, but:
  - catch `WifiOnlyBlocked` (it is an `IOException`, so catch it BEFORE `Exception`) around each
    episode: when it is thrown (before or during a file), set
    `skippedWifiOnly = plan.download.size - index` (this episode and the rest), set a local
    `networkAllowed = false`, and `break`. It is a waiting state, not a failure: do not touch `failed`,
    `firstError` or the log.
  - `onProgress(0, plan.download.size)` before the loop stays; after a stop call
    `onProgress(index, plan.download.size)` once.
  - `networkAllowed` starts as `DownloadPolicy.canDownloadNow(context)` evaluated once after the
    deletions (if the plan has nothing to download this is still needed for transcripts).
- Text indexing after downloads: change `indexText(store, ep)` to
  `indexText(store: Store, ep: Episode, allowNetwork: Boolean)`. When `allowNetwork` is false, skip the
  `transcriptUrl` fetch (no network) and index the show notes as today. Change the selection to
  `store.episodes(show.id).filter { it.downloaded && (!it.hasTranscript || (networkAllowed && it.textSource == TextSource.SHOW_NOTES && it.transcriptUrl != null)) }`
  and call `indexText(store, it, networkAllowed)`. This way an episode indexed from show notes while
  downloads were waiting gets its real transcript at a later allowed refresh instead of never.
  Before each transcript fetch in that loop, if `networkAllowed` is true, re-check with
  `DownloadPolicy.canDownloadNow(context)`; if it became false, set `networkAllowed = false` for the
  remaining episodes.
- `download(context, episodeId)` (a manual download): keep throwing `WifiOnlyBlocked` with the waiting
  message when not allowed (use `DownloadGate.forContext(context).checkNow()`), pass the same gate to
  `downloadEpisode`, then call `indexText(store, ep, DownloadPolicy.canDownloadNow(context))`.
- Keep everything else (locks, MemorySaver calls, SyncResult, error handling) unchanged. Remove imports
  that become unused.

## 3. `app/src/main/java/app/recall/pods/work/ModelDownloadWorker.kt` (send the whole new file)
- Before `setForeground`, check `DownloadPolicy.decision(applicationContext)`; if not `ALLOWED`, return
  `Result.retry()` (WorkManager tries again later; the `.part` file is untouched).
- Create `val gate = DownloadGate.forContext(applicationContext)` and call `gate.check()` at the top of
  the `onProgress` lambda (after the `isStopped` check).
- Add `catch (e: WifiOnlyBlocked) { Result.retry() }` BEFORE the `IOException` catch. Not logged, not a
  failure; the partial file is kept for range resume.
- A policy pause must not use up the failure budget. Today the budget is `runAttemptCount >= MAX_ATTEMPTS`,
  and WorkManager increments `runAttemptCount` on every retry, including policy pauses. Replace it with
  a counter of real network failures stored in SharedPreferences `"model-download"`, key
  `"failures:" + spec.id`: increment it in the `IOException` retry branch and compare it with
  `MAX_ATTEMPTS` there; reset it (remove the key) on success and on `DownloadRejected`/final failure.
  Put the counter logic in two small `internal` functions in the companion object:
  `internal fun nextFailureCount(previous: Int): Int = previous + 1` and
  `internal fun shouldGiveUp(failures: Int, rejected: Boolean): Boolean = rejected || failures >= MAX_ATTEMPTS`
  so they can be unit tested (make `MAX_ATTEMPTS` `internal const val`).
- Keep free-space check, `expectedSha256`, `resume = true`, progress, notifications, enqueue and cancel
  exactly as they are.

## 4. Tests: new file `app/src/test/java/app/recall/pods/DownloadGateTest.kt` (JUnit 4)
- `checkNow` throws `WifiOnlyBlocked` with the Wi-Fi message for `WAIT_FOR_WIFI`, with the connection
  message for `WAIT_FOR_CONNECTION`, and does nothing for `ALLOWED`.
- `check` is throttled: with a fake clock, a decision that switches from `ALLOWED` to `WAIT_FOR_WIFI`
  is not seen 500 ms later but is thrown 1 000 ms after the last check; the first `check()` always
  calls `decide`. Count calls to `decide` to prove it.
- Tightening mid-transfer: a decision supplier backed by a mutable variable; `check()` passes, the
  variable flips to `WAIT_FOR_WIFI`, and after advancing the clock past `everyMs` the next `check()` throws.
- Worker budget: `ModelDownloadWorker.shouldGiveUp(0, rejected = true)` is true;
  `shouldGiveUp(MAX_ATTEMPTS - 1, false)` false; `shouldGiveUp(MAX_ATTEMPTS, false)` true;
  `nextFailureCount(3) == 4`.
