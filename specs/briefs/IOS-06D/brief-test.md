# IOS-06D, step 1 · Tests for the download queue

Create one file: `ios/RecallLibrary/Tests/RecallLibraryTests/DownloadQueueTests.swift`. Return it as a complete FILE block. Don't change any other file.
`DownloadQueue.swift` below is a stub, so the tests must compile and fail for now. They must never crash or hang: no force unwraps, no `[0]`, no `try!`, no endless waiting.

Setup
- `import Foundation`, `import RecallRules`, `import XCTest`, `@testable import RecallLibrary`. `@MainActor final class DownloadQueueTests: XCTestCase`.
- `private actor FakeRunner: AudioRunning` with `init(store: LibraryStore, files: MediaFiles, gate: NetworkGate)`, `private(set) var started: [Int64]` (episode IDs), `private(set) var running = 0`, `private(set) var mostAtOnce = 0`, `var holds = false`, `var problem: DownloadProblem?`, and setters `setHolds(_:)`, `setProblem(_:)`.
  `run(_ transfer)`:
  1. If `gate.decision` isn't `.allowed`: save `store.wait(generation, for:)` with `.wifi` or `.connection`, and return `.waiting` with the same reason. This doesn't count as started.
  2. Append to `started`, count `running` up (and down with `defer`), update `mostAtOnce`, then `try? await store.recordProgress(generation, bytes: 1, validator: "\"v\"")`.
  3. While `holds` and the task isn't cancelled: `try? await Task.sleep(nanoseconds: 5_000_000)`. If `Task.isCancelled` return `.stopped`.
  4. If `problem` is set: `try? await store.fail(generation)` and return `.failed(problem)`.
  5. Write `Data(count: 5)` to `files.partial(generation)`, `try await store.promote(generation, bytes: 5, files: files, now: 1)`, return `.finished`. If anything throws return `.stopped`.
- A `private struct Setup` with `store, files, gate, runner, queue, finished: Counter`, where `Counter` is a `@MainActor private final class` with `var count = 0`.
- `private func setup(episodes: Int = 5, keepLatest: Int = 3) async throws -> Setup`: a unique temporary folder removed with `addTeardownBlock`, a followed show with episodes `g0...` (`pubTs` = index, audio `https://a.example/<index>.mp3`), and a queue whose `onFinish` adds 1 to `finished.count`. Episode IDs are 1...episodes in feed order, so the highest ID is the newest. Don't activate the queue here.
- `private let wifi` and `private let cellular`: `NetworkFacts` that are usable, with only that transport. Cellular is also expensive.
- `private func eventually(_ what: String, _ check: () async throws -> Bool) async rethrows`: checks every 10 ms for at most 3 seconds, then `XCTFail(what)`.

Tests. "Downloaded" means `store.episodes(showId:)` shows `downloaded`. Read async values into a `let` before an XCTAssert.
1. `testDownloadsTheNewestEpisodesOneAtATime`: `networkChanged(wifi)`, `activate()`. Eventually 5, 4 and 3 are downloaded. `started` is `[5, 4, 3]`, `mostAtOnce` is 1, `transfers` is empty, `finished.count` is 3.
2. `testNothingStartsBeforeTheAppIsActive`: `networkChanged(wifi)`, `libraryChanged()`, `download(1)`, sleep 50 ms: `started` is empty.
3. `testWaitsForWifiThenContinues`: `networkChanged(cellular)`, `activate()`. Eventually three transfers all have phase `.waiting` and wait `.wifi`, with attempts 0, and `started` is empty. Then `networkChanged(wifi)`: eventually `transfers` is empty and three are downloaded.
4. `testLosingWifiStopsARunningDownload`: holds on, wifi, activate, eventually `started` is `[5]`. `networkChanged(cellular)`. Eventually `running` is 0 and every transfer is `.waiting` for `.wifi` with attempts 0. Holds off, wifi again: eventually three downloaded.
5. `testAllowingMobileDataStartsWaitingDownloads`: cellular, activate, eventually waiting. `setWifiOnly(false)`: eventually three downloaded, `queue.wifiOnly` is false and `store.wifiOnly()` is false.
6. `testLeavingTheAppPausesAndReturningContinues`: holds on, wifi, activate, eventually `started` is `[5]`. After `await deactivate()`: `running` is 0 at once, and all three transfers are `.waiting` for `.appClosed` with attempts 0. Holds off, `activate()`: eventually three downloaded.
7. `testACancelledDownloadStaysCancelled`: holds on, wifi, activate, eventually `started` is `[5]`. `cancel(5)`, holds off. Eventually 4 and 3 are downloaded. Then `libraryChanged()`, `deactivate()`, `activate()`, sleep 50 ms: 5 is not downloaded, and its transfer has phase `.cancelled`. `download(5)`: eventually 5 is downloaded.
8. `testAFailureDoesNotBlockTheOthersAndIsTriedAgainThreeTimes`: problem `.status(503)`, wifi, activate. Eventually all three are `.failed` with attempts 1, and `queue.problems[5]` is `.status(503)`. `libraryChanged()`, sleep 50 ms: `started.count` is still 3. Then `deactivate()` and `activate()` three times, each time waiting until no transfer is queued or downloading. Attempts end at 3 and `started.count` is 9. Problem nil, `download(5)`: eventually 5 is downloaded and `problems[5]` is nil.
9. `testAnOlderEpisodeCanBeAskedFor`: wifi, activate, eventually three downloaded, `download(1)`: eventually 1 is downloaded.
10. `testUnfollowingFreesTheQueue`: holds on, keepLatest 1, wifi, activate, eventually `started` is `[5]`. `store.unfollow(showId:)`, `libraryChanged()`: eventually `running` is 0 and `transfers` is empty.
11. `testInterruptedDownloadsRecoverAtLaunch`: before activating, `store.queueDownload(1)` and `store.recordProgress(..., bytes: 3, validator: nil)`. wifi, activate: eventually 1 is downloaded too.
