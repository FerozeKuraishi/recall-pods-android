import Foundation
import RecallRules
import XCTest
@testable import RecallLibrary

@MainActor
final class DownloadQueueTests: XCTestCase {

    // MARK: - FakeRunner

    private actor FakeRunner: AudioRunning {
        private let store: LibraryStore
        private let files: MediaFiles
        private let gate: NetworkGate
        private(set) var started: [Int64] = []
        private(set) var running = 0
        private(set) var mostAtOnce = 0
        private var holds = false
        private var problem: DownloadProblem?

        init(store: LibraryStore, files: MediaFiles, gate: NetworkGate) {
            self.store = store
            self.files = files
            self.gate = gate
        }

        func setHolds(_ value: Bool) { holds = value }
        func setProblem(_ value: DownloadProblem?) { problem = value }

        func run(_ transfer: Transfer) async -> DownloadOutcome {
            let decision = gate.decision
            switch decision {
            case .waitForWifi:
                try? await store.wait(transfer.generation, for: .wifi)
                return .waiting(.wifi)
            case .waitForConnection:
                try? await store.wait(transfer.generation, for: .connection)
                return .waiting(.connection)
            case .allowed:
                break
            }

            started.append(transfer.episodeId)
            running += 1
            mostAtOnce = max(mostAtOnce, running)
            defer { running -= 1 }

            try? await store.recordProgress(transfer.generation, bytes: 1, validator: "\"v\"")

            while holds && !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 5_000_000)
            }
            if Task.isCancelled { return .stopped }

            if let problem {
                try? await store.fail(transfer.generation)
                return .failed(problem)
            }

            do {
                try Data(count: 5).write(to: files.partial(transfer.generation))
                try await store.promote(transfer.generation, bytes: 5, files: files, now: 1)
                return .finished
            } catch {
                return .stopped
            }
        }
    }

    // MARK: - Helpers

    @MainActor
    private final class Counter {
        var count = 0
    }

    private struct Setup {
        let store: LibraryStore
        let files: MediaFiles
        let gate: NetworkGate
        let runner: FakeRunner
        let queue: DownloadQueue
        let finished: Counter
    }

    private let wifi = NetworkFacts(
        usable: true, wifi: true, cellular: false, wired: false,
        otherTransport: false, expensive: false, constrained: false
    )

    private let cellular = NetworkFacts(
        usable: true, wifi: false, cellular: true, wired: false,
        otherTransport: false, expensive: true, constrained: false
    )

    private func setup(episodes: Int = 5, keepLatest: Int = 3) async throws -> Setup {
        let folder = FileManager.default.temporaryDirectory
            .appendingPathComponent(UUID().uuidString)
        addTeardownBlock {
            try? FileManager.default.removeItem(at: folder)
        }

        let files = try MediaFiles(folder: folder.appendingPathComponent("Audio"))
        let store = try LibraryStore(path: folder.appendingPathComponent("library.db").path)
        let gate = NetworkGate()
        let runner = FakeRunner(store: store, files: files, gate: gate)
        let finished = Counter()

        let feed = ParsedFeed(title: "Test Show", episodes: (0..<episodes).map {
            ParsedEpisode(guid: "g\($0)", title: "Episode \($0)", pubTs: Int64($0), audioUrl: "https://a.example/\($0).mp3")
        })
        try await store.follow(feedUrl: "https://feeds.example/test", feed: feed, keepLatest: keepLatest, now: 1)

        let queue = DownloadQueue(
            store: store,
            files: files,
            gate: gate,
            runner: runner,
            now: { 1 },
            onFinish: { finished.count += 1 }
        )

        return Setup(store: store, files: files, gate: gate, runner: runner, queue: queue, finished: finished)
    }

    private func eventually(_ what: String, _ check: () async throws -> Bool) async throws {
        let deadline = Date().addingTimeInterval(10) // saving is slow on a busy disk
        while Date() < deadline {
            if try await check() { return }
            try await Task.sleep(nanoseconds: 10_000_000)
        }
        XCTFail(what)
    }

    // MARK: - Tests

    func testDownloadsTheNewestEpisodesOneAtATime() async throws {
        let s = try await setup()
        await s.queue.networkChanged(wifi)
        await s.queue.activate()

        try await eventually("3 episodes downloaded") { s.finished.count == 3 && s.queue.transfers.isEmpty }
        let episodes = try await s.store.episodes(showId: 1)
        XCTAssertEqual(episodes.filter(\.downloaded).map(\.id), [5, 4, 3])

        let started = await s.runner.started
        XCTAssertEqual(started, [5, 4, 3])

        let mostAtOnce = await s.runner.mostAtOnce
        XCTAssertEqual(mostAtOnce, 1)

        let transfers = try await s.store.transfers()
        XCTAssertTrue(transfers.isEmpty)

        XCTAssertEqual(s.finished.count, 3)
    }

    func testNothingStartsBeforeTheAppIsActive() async throws {
        let s = try await setup()
        await s.queue.networkChanged(wifi)
        await s.queue.libraryChanged()
        await s.queue.download(1)
        try await Task.sleep(nanoseconds: 50_000_000)

        let started = await s.runner.started
        XCTAssertTrue(started.isEmpty)
    }

    func testWaitsForWifiThenContinues() async throws {
        let s = try await setup()
        await s.queue.networkChanged(cellular)
        await s.queue.activate()

        try await eventually("3 transfers waiting for wifi") {
            let transfers = try await s.store.transfers()
            return transfers.count == 3
                && transfers.allSatisfy { $0.phase == .waiting && $0.wait == .wifi && $0.attempts == 0 }
        }

        let started = await s.runner.started
        XCTAssertTrue(started.isEmpty)

        await s.queue.networkChanged(wifi)

        try await eventually("3 episodes downloaded after wifi") {
            let episodes = try await s.store.episodes(showId: 1)
            return episodes.filter(\.downloaded).count == 3
        }

        let transfers = try await s.store.transfers()
        XCTAssertTrue(transfers.isEmpty)
    }

    func testLosingWifiStopsARunningDownload() async throws {
        let s = try await setup()
        await s.runner.setHolds(true)
        await s.queue.networkChanged(wifi)
        await s.queue.activate()

        try await eventually("episode 5 started") {
            let started = await s.runner.started
            return started == [5]
        }

        await s.queue.networkChanged(cellular)

        try await eventually("running is 0 and all waiting for wifi") {
            let running = await s.runner.running
            guard running == 0 else { return false }
            let transfers = try await s.store.transfers()
            return transfers.allSatisfy { $0.phase == .waiting && $0.wait == .wifi && $0.attempts == 0 }
        }

        await s.runner.setHolds(false)
        await s.queue.networkChanged(wifi)

        try await eventually("3 episodes downloaded") {
            let episodes = try await s.store.episodes(showId: 1)
            return episodes.filter(\.downloaded).count == 3
        }
    }

    func testAllowingMobileDataStartsWaitingDownloads() async throws {
        let s = try await setup()
        await s.queue.networkChanged(cellular)
        await s.queue.activate()

        try await eventually("3 transfers waiting") {
            let transfers = try await s.store.transfers()
            return transfers.count == 3 && transfers.allSatisfy { $0.phase == .waiting }
        }

        await s.queue.setWifiOnly(false)

        try await eventually("3 episodes downloaded") {
            let episodes = try await s.store.episodes(showId: 1)
            return episodes.filter(\.downloaded).count == 3
        }

        XCTAssertFalse(s.queue.wifiOnly)
        let saved = try await s.store.wifiOnly()
        XCTAssertFalse(saved)
    }

    func testLeavingTheAppPausesAndReturningContinues() async throws {
        let s = try await setup()
        await s.runner.setHolds(true)
        await s.queue.networkChanged(wifi)
        await s.queue.activate()

        try await eventually("episode 5 started") {
            let started = await s.runner.started
            return started == [5]
        }

        await s.queue.deactivate()

        let running = await s.runner.running
        XCTAssertEqual(running, 0)

        let transfers = try await s.store.transfers()
        XCTAssertEqual(transfers.count, 3)
        XCTAssertTrue(transfers.allSatisfy { $0.phase == .waiting && $0.wait == .appClosed && $0.attempts == 0 })

        await s.runner.setHolds(false)
        await s.queue.activate()

        try await eventually("3 episodes downloaded") {
            let episodes = try await s.store.episodes(showId: 1)
            return episodes.filter(\.downloaded).count == 3
        }
    }

    func testACancelledDownloadStaysCancelled() async throws {
        let s = try await setup()
        await s.runner.setHolds(true)
        await s.queue.networkChanged(wifi)
        await s.queue.activate()

        try await eventually("episode 5 started") {
            let started = await s.runner.started
            return started == [5]
        }

        await s.queue.cancel(5)
        await s.runner.setHolds(false)

        try await eventually("episodes 4 and 3 downloaded") {
            let episodes = try await s.store.episodes(showId: 1)
            let downloaded = episodes.filter(\.downloaded)
            return downloaded.count == 2 && downloaded.allSatisfy { $0.id != 5 }
        }

        await s.queue.libraryChanged()
        await s.queue.deactivate()
        await s.queue.activate()
        try await Task.sleep(nanoseconds: 50_000_000)

        let episodes = try await s.store.episodes(showId: 1)
        let ep5 = episodes.first(where: { $0.id == 5 })
        XCTAssertFalse(ep5?.downloaded ?? true)

        let transfers = try await s.store.transfers()
        let t5 = transfers.first(where: { $0.episodeId == 5 })
        XCTAssertEqual(t5?.phase, .cancelled)

        await s.queue.download(5)

        try await eventually("episode 5 downloaded") {
            let eps = try await s.store.episodes(showId: 1)
            return eps.first(where: { $0.id == 5 })?.downloaded == true
        }
    }

    func testAFailureDoesNotBlockTheOthersAndIsTriedAgainThreeTimes() async throws {
        let s = try await setup()
        await s.runner.setProblem(.status(503))
        await s.queue.networkChanged(wifi)
        await s.queue.activate()

        try await eventually("3 failed transfers with attempts 1") {
            let transfers = try await s.store.transfers()
            return transfers.count == 3 && transfers.allSatisfy { $0.phase == .failed && $0.attempts == 1 }
        }

        XCTAssertEqual(s.queue.problems[5], .status(503))

        await s.queue.libraryChanged()
        try await Task.sleep(nanoseconds: 50_000_000)

        let startedAfterLibraryChanged = await s.runner.started
        XCTAssertEqual(startedAfterLibraryChanged.count, 3)

        for _ in 0..<3 {
            await s.queue.deactivate()
            await s.queue.activate()
            try await eventually("no transfers queued or downloading") {
                let transfers = try await s.store.transfers()
                return transfers.allSatisfy { $0.phase != .queued && $0.phase != .downloading }
            }
        }

        let started = await s.runner.started
        XCTAssertEqual(started.count, 9)

        let transfers = try await s.store.transfers()
        XCTAssertTrue(transfers.allSatisfy { $0.attempts == 3 })

        await s.runner.setProblem(nil)
        await s.queue.download(5)

        try await eventually("episode 5 downloaded") {
            let eps = try await s.store.episodes(showId: 1)
            return eps.first(where: { $0.id == 5 })?.downloaded == true
        }

        XCTAssertNil(s.queue.problems[5])
    }

    func testAnOlderEpisodeCanBeAskedFor() async throws {
        let s = try await setup()
        await s.queue.networkChanged(wifi)
        await s.queue.activate()

        try await eventually("3 episodes downloaded") {
            let episodes = try await s.store.episodes(showId: 1)
            return episodes.filter(\.downloaded).count == 3
        }

        await s.queue.download(1)

        try await eventually("episode 1 downloaded") {
            let episodes = try await s.store.episodes(showId: 1)
            return episodes.first(where: { $0.id == 1 })?.downloaded == true
        }
    }

    func testUnfollowingFreesTheQueue() async throws {
        let s = try await setup(keepLatest: 1)
        await s.runner.setHolds(true)
        await s.queue.networkChanged(wifi)
        await s.queue.activate()

        try await eventually("episode 5 started") {
            let started = await s.runner.started
            return started == [5]
        }

        try await s.store.unfollow(showId: 1)
        await s.queue.libraryChanged()

        try await eventually("running is 0 and transfers empty") {
            let running = await s.runner.running
            guard running == 0 else { return false }
            let transfers = try await s.store.transfers()
            return transfers.isEmpty
        }
    }

    func testInterruptedDownloadsRecoverAtLaunch() async throws {
        let s = try await setup()
        let generation = try await s.store.queueDownload(1).generation
        try await s.store.recordProgress(generation, bytes: 3, validator: nil)

        await s.queue.networkChanged(wifi)
        await s.queue.activate()

        try await eventually("episode 1 downloaded") {
            let episodes = try await s.store.episodes(showId: 1)
            return episodes.first(where: { $0.id == 1 })?.downloaded == true
        }
    }

    func testReturningWhileTheAppIsStillLeavingContinues() async throws {
        let s = try await setup()
        await s.runner.setHolds(true)
        await s.queue.networkChanged(wifi)
        await s.queue.activate()
        try await eventually("episode 5 started") { await s.runner.started == [5] }
        let leaving = Task { await s.queue.deactivate() }
        await Task.yield()
        await s.queue.activate()
        await leaving.value
        await s.runner.setHolds(false)
        try await eventually("3 episodes downloaded") { s.finished.count == 3 && s.queue.transfers.isEmpty }
    }

    /// Coming back at the wrong moment starts the next episode before the interrupted one is queued again.
    func testAnInterruptedDownloadIsFoundWhileAnotherOneRuns() {
        func transfer(_ episode: Int64, _ phase: Transfer.Phase) -> Transfer {
            Transfer(episodeId: episode, generation: episode, phase: phase, bytes: 1, validator: nil, attempts: 0, wait: nil)
        }
        XCTAssertTrue(DownloadQueue.isInterrupted(transfer(5, .downloading), running: nil))
        XCTAssertTrue(DownloadQueue.isInterrupted(transfer(5, .downloading), running: 4))
        XCTAssertFalse(DownloadQueue.isInterrupted(transfer(4, .downloading), running: 4))
        XCTAssertFalse(DownloadQueue.isInterrupted(transfer(3, .queued), running: 4))
    }

    func testNothingStartsUntilRecoveryWorks() async throws {
        let s = try await setup()
        try FileManager.default.removeItem(at: s.files.folder)
        await s.queue.networkChanged(wifi)
        await s.queue.activate()
        try await Task.sleep(nanoseconds: 50_000_000)
        let started = await s.runner.started
        XCTAssertEqual(started, [], "files can't be trusted before recovery")
        try FileManager.default.createDirectory(at: s.files.folder, withIntermediateDirectories: true)
        await s.queue.activate()
        try await eventually("3 episodes downloaded") { s.finished.count == 3 }
    }

    // MARK: - For the screens

    func testTheScreensSeeEveryDownload() async throws {
        let s = try await setup()
        await s.queue.networkChanged(cellular)
        await s.queue.activate()
        try await eventually("waiting for Wi-Fi") { s.queue.status(of: 5) == .waitingForWifi }
        XCTAssertEqual(s.queue.unfinished.map(\.id), [5, 4, 3])
        XCTAssertEqual(s.queue.status(of: 1), .notDownloaded)

        await s.queue.cancel(4)
        XCTAssertEqual(s.queue.status(of: 4), .cancelled)
        XCTAssertEqual(s.queue.unfinished.map(\.id), [5, 3])

        await s.queue.networkChanged(wifi)
        try await eventually("two saved") { s.queue.saved.map(\.id) == [5, 3] && s.queue.unfinished.isEmpty }
        XCTAssertEqual(s.queue.status(of: 5), .saved)
        XCTAssertEqual(s.queue.bytes(of: 5), 5)
    }

    func testProgressIsShownWhileDownloading() async throws {
        let s = try await setup(keepLatest: 1)
        await s.runner.setHolds(true)
        await s.queue.networkChanged(wifi)
        await s.queue.activate()
        try await eventually("progress of 1 byte") { s.queue.status(of: 5) == .downloading && s.queue.bytes(of: 5) == 1 }
        await s.queue.deactivate()
        XCTAssertEqual(s.queue.status(of: 5), .paused)
    }

    func testARemovedDownloadStaysAway() async throws {
        let s = try await setup()
        await s.queue.networkChanged(wifi)
        await s.queue.activate()
        try await eventually("three saved") { s.queue.saved.count == 3 }
        let finished = s.finished.count
        let removed = await s.queue.remove(5)
        XCTAssertTrue(removed)
        XCTAssertEqual(s.queue.status(of: 5), .notDownloaded)
        XCTAssertEqual(s.finished.count, finished + 1, "the library is read again")

        await s.queue.libraryChanged()
        try await Task.sleep(nanoseconds: 50_000_000)
        XCTAssertEqual(s.queue.saved.map(\.id), [4, 3])
    }

    func testAShowWithDownloadsCanBeClearedAndUnfollowed() async throws {
        let s = try await setup()
        await s.queue.networkChanged(wifi)
        await s.queue.activate()
        try await eventually("three saved") { s.queue.saved.count == 3 }
        await s.runner.setHolds(true)
        await s.queue.download(2)
        try await eventually("episode 2 started") { await s.runner.started.last == 2 }

        let left = await s.queue.clear(showId: 1)
        XCTAssertEqual(left, 0)
        let running = await s.runner.running
        XCTAssertEqual(running, 0)
        XCTAssertTrue(s.queue.saved.isEmpty)
        try await s.store.unfollow(showId: 1)
        await s.queue.libraryChanged()
        XCTAssertTrue(s.queue.transfers.isEmpty)
        let names = try s.files.names()
        XCTAssertFalse(names.contains { $0.hasSuffix(".audio") })
    }

    func testClearingLeavesOtherShowsAlone() async throws {
        let s = try await setup(keepLatest: 1)
        let feed = ParsedFeed(title: "Other", episodes: [
            ParsedEpisode(guid: "o", title: "Other", pubTs: 0, audioUrl: "https://b.example/o.mp3")
        ])
        let other = try await s.store.follow(feedUrl: "https://feeds.example/other", feed: feed, now: 1)
        await s.queue.networkChanged(wifi)
        await s.queue.activate()
        try await eventually("both saved") { s.queue.saved.count == 2 }
        _ = await s.queue.clear(showId: 1)
        XCTAssertEqual(s.queue.saved.map(\.episode.showId), [other])
    }
}
