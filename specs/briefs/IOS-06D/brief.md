# IOS-06D, step 2 · The download queue

Replace one file: `ios/RecallLibrary/Sources/RecallLibrary/DownloadQueue.swift`. Return it as a complete FILE block. Don't change any other file.
Keep every public name, signature and comment. The tests are read-only. No Foundation, no logging, no force unwraps, no `try!`.

State, all `@ObservationIgnored private var`: `isActive = false`, `isRecovered = false`, `worker: Task<Void, Never>?`, `current: Int64?` (episode ID), `lookAgain = false`.

Private helpers
- `refresh()`: `transfers = (try? await store.transfers()) ?? transfers`.
- `startWorker()`: return unless `isActive && isRecovered`. If `worker` exists, set `lookAgain = true` and return. Otherwise `worker = Task { await work() }`.
- `work()`: loop. Set `lookAgain = false`. Leave the loop if inactive or cancelled. Read the transfers and take the first `.queued` one. If there is none: when `lookAgain` is true continue, otherwise leave.
  Set `current`, remove its entry in `problems`, run it, set `current = nil`. On `.failed(p)` set `problems[episodeId] = p`. On `.finished` call `onFinish()`. Then `refresh()`. On `.stopped` leave the loop if cancelled.
  After the loop set `current = nil` and `worker = nil`. There must be no `await` between the last `lookAgain` check and `worker = nil`, or a new download could be missed.
- `stopWorker()`: `worker?.cancel()`, then `await worker?.value`.
- `requeue(failed: Bool)`: for each saved transfer, call `store.queueDownload` when it is `.waiting`, when it is `.downloading` and `current` is nil (first save `store.wait(generation, for: .appClosed)`), or when `failed` is true, it is `.failed` and `attempts < maxAttempts`. Never for `.cancelled`.
- `queueWanted()`: `store.queueDownload` for each ID in `store.wantedDownloads(now: now())`.

Public functions
- `activate`: set `isActive`. If not recovered: read `wifiOnly` from the store into the property and the gate, then `store.reconcile(files, now: now())`. If either throws, return. Set `isRecovered`. Then `requeue(failed: true)`, `queueWanted()`, `refresh()`, `startWorker()`.
- `deactivate`: clear `isActive`, `stopWorker()`. Return if `isActive` became true meanwhile. Every `.queued` or `.downloading` transfer gets `store.wait(..., for: .appClosed)`. `refresh()`. If `isActive` is true by now, `requeue(failed: false)` and `startWorker()`.
- `networkChanged`: remember `gate.decision`, set the facts, and return if the decision is the same. Otherwise `restart()`.
- `setWifiOnly`: save it in the store first and return if that throws. Set the property and the gate. If the decision changed, `restart()`.
- `restart()` (private): return unless active and recovered. `stopWorker()`, `requeue(failed: false)`, `refresh()`, `startWorker()`. The runner itself marks downloads as waiting when the network doesn't qualify.
- `libraryChanged`: return unless active and recovered. If `current` is set and no saved transfer has that episode ID, `stopWorker()`. Then `queueWanted()`, `refresh()`, `startWorker()`.
- `download`: `store.queueDownload`, `refresh()`, `startWorker()`.
- `cancel`: remember whether it is `current`, `store.cancelDownload`, `stopWorker()` if it was current, remove its problem, `refresh()`, `startWorker()`.
Errors from the store in these functions are ignored with `try?`: the saved state stays as it was.
