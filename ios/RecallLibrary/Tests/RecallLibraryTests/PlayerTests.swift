import Foundation
import XCTest
@testable import RecallLibrary

@MainActor
final class PlayerTests: XCTestCase {
    @MainActor
    private final class FakeEngine: AudioEngine {
        var onEvent: (@MainActor (Int, PlayerEvent) -> Void)?
        var positionMs: Int64 = 0
        var durationMs: Int64?
        var loaded: AudioSource?
        var number = 0
        var calls: [String] = []

        func load(_ source: AudioSource, number: Int) { loaded = source; self.number = number; positionMs = 0; calls.append("load") }
        func play() { calls.append("play") }
        func pause() { calls.append("pause") }
        func seek(toMs: Int64) { positionMs = toMs; calls.append("seek \(toMs)") }
        func unload() { loaded = nil; positionMs = 0; calls.append("unload") }

        func send(_ event: PlayerEvent) {
            if case .ready(let length) = event { durationMs = length }
            onEvent?(number, event)
        }
    }

    @MainActor private final class Box { var played = 0 }

    private struct Setup {
        let store: LibraryStore, files: MediaFiles, engine: FakeEngine, player: Player, box: Box, episodes: [Episode]
    }

    private final class Clock: @unchecked Sendable {
        private let lock = NSLock()
        private var value: Int64 = 1_000_000
        var ms: Int64 { lock.withLock { value } }
        func advance(_ ms: Int64) { lock.withLock { value += ms } }
    }
    private let clock = Clock()

    /// Three episodes. The first two are on the phone.
    private func setup() async throws -> Setup {
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        addTeardownBlock { try? FileManager.default.removeItem(at: folder) }
        let files = try MediaFiles(folder: folder.appendingPathComponent("Audio"))
        let store = try LibraryStore(path: folder.appendingPathComponent("library.db").path)
        let feed = ParsedFeed(title: "River Journal", episodes: (0..<3).map {
            ParsedEpisode(guid: "g\($0)", title: "Episode \($0)", pubTs: Int64(9 - $0), audioUrl: "https://a.example/\($0).mp3")
        })
        let show = try await store.follow(feedUrl: "https://feeds.example/river", feed: feed, now: 1)
        let ids = try await store.episodes(showId: show).map(\.id)
        for id in ids.prefix(2) {
            let generation = try await store.queueDownload(id).generation
            try Data(Array("ID3".utf8) + [0, 0]).write(to: files.partial(generation))
            try await store.promote(generation, bytes: 5, files: files, now: 1)
        }
        let engine = FakeEngine(), box = Box(), clock = clock
        let player = Player(store: store, files: files, engine: engine, now: { clock.ms }, onPlayed: { box.played += 1 })
        return Setup(store: store, files: files, engine: engine, player: player, box: box, episodes: try await store.episodes(showId: show))
    }

    private func position(_ s: Setup, _ index: Int) async throws -> Int64? {
        await s.player.settle()
        return try await s.store.episodes(showId: 1).first { $0.id == s.episodes[index].id }?.positionMs
    }

    /// Plays an episode until the engine has it and says that it is ready.
    private func start(_ s: Setup, _ index: Int, length: Int64? = 90_000) async {
        s.player.play(s.episodes[index], showTitle: "River Journal")
        await s.player.settle()
        s.engine.send(.ready(durationMs: length))
    }

    // MARK: - Starting

    /// What a search result does: play, then go to its time. It must win over the saved position.
    func testPlayingFromAPlaceWorksWhetherOrNotTheEpisodeIsLoaded() async throws {
        let s = try await setup()
        for ms in [Int64(12_000), 40_000] {
            s.player.play(s.episodes[0], showTitle: "River Journal")
            s.player.seek(to: ms)
            await s.player.settle()
            if ms == 12_000 { s.engine.send(.ready(durationMs: 90_000)) }
            XCTAssertEqual(s.engine.positionMs, ms)
            XCTAssertEqual(s.player.positionMs, ms)
            XCTAssertTrue(s.player.isPlaying)
        }
    }

    func testPlaysTheFileFromWhereTheListenerStopped() async throws {
        let s = try await setup()
        try await s.store.savePosition(s.episodes[0].id, ms: 12_000)
        s.player.play(s.episodes[0], showTitle: "River Journal")
        XCTAssertTrue(s.player.isPlaying)
        XCTAssertTrue(s.player.isLoading)
        await s.player.settle()
        XCTAssertEqual(s.engine.loaded?.url.pathExtension, "audio")
        XCTAssertEqual(s.engine.loaded?.mime, "audio/mpeg")
        XCTAssertFalse(s.engine.calls.contains("play"), "it can't play before it is ready")

        s.engine.send(.ready(durationMs: 90_000))
        XCTAssertEqual(s.engine.calls.suffix(2), ["seek 12000", "play"])
        XCTAssertEqual(s.player.positionMs, 12_000)
        XCTAssertEqual(s.player.durationMs, 90_000)
        XCTAssertFalse(s.player.isLoading)
    }

    func testStreamsOnlyWhenAsked() async throws {
        let s = try await setup()
        s.player.play(s.episodes[2], showTitle: "River Journal")
        await s.player.settle()
        XCTAssertNil(s.engine.loaded)
        XCTAssertEqual(s.player.problem, "This episode isn't on the phone. Download it first.")
        XCTAssertFalse(s.player.isPlaying)

        s.player.stop()
        s.player.play(s.episodes[2], showTitle: "River Journal", streaming: true)
        await s.player.settle()
        XCTAssertEqual(s.engine.loaded, AudioSource(url: try XCTUnwrap(URL(string: "https://a.example/2.mp3")), mime: nil))
        XCTAssertEqual(s.player.current?.isStream, true)
    }

    func testAFailedStartKeepsTheListenersPlace() async throws {
        let s = try await setup()
        try await s.store.savePosition(s.episodes[0].id, ms: 12_000)
        s.player.play(s.episodes[0], showTitle: "River Journal")
        await s.player.settle()
        await s.player.checkpoint() // leaving the app while it loads
        s.engine.send(.failed)
        XCTAssertEqual(s.player.problem, "This episode couldn't be played.")
        XCTAssertFalse(s.player.isPlaying)
        let kept = try await position(s, 0)
        XCTAssertEqual(kept, 12_000)

        s.player.toggle() // try again
        XCTAssertNil(s.player.problem)
        await s.player.settle()
        s.engine.send(.ready(durationMs: 90_000))
        XCTAssertEqual(s.engine.calls.suffix(2), ["seek 12000", "play"])
    }

    func testAFailureHalfwayKeepsTheLastKnownPlace() async throws {
        let s = try await setup()
        await start(s, 0)
        s.engine.positionMs = 20_000
        s.engine.send(.time)
        s.engine.positionMs = 0
        s.engine.send(.failed)
        let kept = try await position(s, 0)
        XCTAssertEqual(kept, 20_000)
        XCTAssertNil(s.engine.loaded)
    }

    // MARK: - Saving

    func testThePositionIsSavedEveryFiveSecondsAndOnPause() async throws {
        let s = try await setup()
        await start(s, 0)
        s.engine.positionMs = 1_000
        s.engine.send(.time)
        s.engine.positionMs = 3_000
        clock.advance(2_000)
        s.engine.send(.time)
        XCTAssertEqual(s.player.positionMs, 3_000)
        let early = try await position(s, 0)
        XCTAssertEqual(early, 1_000)
        s.engine.positionMs = 6_000
        clock.advance(3_000)
        s.engine.send(.time)
        let later = try await position(s, 0)
        XCTAssertEqual(later, 6_000)
        s.engine.positionMs = 7_000
        s.player.toggle()
        let paused = try await position(s, 0)
        XCTAssertEqual(paused, 7_000)
        XCTAssertEqual(s.engine.calls.last, "pause")
    }

    func testSeekingWhilePausedIsSavedAndStaysInside() async throws {
        let s = try await setup()
        await start(s, 0)
        s.player.pause()
        s.player.seek(to: 40_000)
        let sought = try await position(s, 0)
        XCTAssertEqual(sought, 40_000)
        s.player.skip(by: 30_000)
        XCTAssertEqual(s.player.positionMs, 70_000)
        s.player.skip(by: 30_000)
        XCTAssertEqual(s.player.positionMs, 90_000)
        s.player.seek(to: -5)
        XCTAssertEqual(s.player.positionMs, 0)
        XCTAssertFalse(s.player.isPlaying)
    }

    func testSeekingWhileLoadingIsUsedOnceReady() async throws {
        let s = try await setup()
        s.player.play(s.episodes[0], showTitle: "River Journal")
        s.player.seek(to: 30_000)
        await s.player.settle()
        s.engine.send(.ready(durationMs: 90_000))
        XCTAssertEqual(s.engine.calls.suffix(2), ["seek 30000", "play"])
    }

    func testSwitchingSavesTheOldEpisodeAndIgnoresItsLateNews() async throws {
        let s = try await setup()
        await start(s, 0)
        s.engine.positionMs = 20_000
        let old = s.engine.number
        await start(s, 1)
        XCTAssertNotEqual(s.engine.number, old)
        s.engine.onEvent?(old, .ended)
        XCTAssertTrue(s.player.isPlaying)
        XCTAssertEqual(s.player.current?.id, s.episodes[1].id)
        let first = try await position(s, 0), second = try await position(s, 1)
        XCTAssertEqual(first, 20_000)
        XCTAssertEqual(second, 0)
        XCTAssertEqual(s.box.played, 0)
    }

    func testTheEndMarksItPlayedAndStartsOver() async throws {
        let s = try await setup()
        await start(s, 0)
        s.engine.positionMs = 90_000
        s.engine.send(.ended)
        XCTAssertFalse(s.player.isPlaying)
        let end = try await position(s, 0)
        XCTAssertEqual(end, 0)
        let played = try await s.store.number("SELECT played_at FROM episodes WHERE played=1")
        XCTAssertEqual(played, 1_000_000)
        XCTAssertEqual(s.box.played, 1)

        s.player.toggle()
        XCTAssertEqual(s.engine.calls.suffix(2), ["seek 0", "play"])
    }

    // MARK: - Interruptions

    func testACallPausesAndPlaybackReturns() async throws {
        let s = try await setup()
        await start(s, 0)
        s.engine.send(.interrupted)
        XCTAssertFalse(s.player.isPlaying)
        s.engine.send(.interruptionEnded(mayResume: true))
        XCTAssertTrue(s.player.isPlaying)
        XCTAssertEqual(s.engine.calls.last, "play")
        s.engine.send(.interrupted)
        s.engine.send(.interruptionEnded(mayResume: false))
        XCTAssertFalse(s.player.isPlaying)
    }

    func testACallDoesNotStartWhatTheListenerPaused() async throws {
        let s = try await setup()
        await start(s, 0)
        s.player.pause()
        s.engine.send(.interrupted)
        s.engine.send(.interruptionEnded(mayResume: true))
        XCTAssertFalse(s.player.isPlaying)

        s.player.resume()
        s.engine.send(.interrupted)
        s.player.pause() // pressed during the call
        s.engine.send(.interruptionEnded(mayResume: true))
        XCTAssertFalse(s.player.isPlaying)
    }

    func testUnpluggedHeadphonesPauseForGood() async throws {
        let s = try await setup()
        await start(s, 0)
        s.engine.positionMs = 8_000
        s.engine.send(.paused)
        XCTAssertFalse(s.player.isPlaying)
        s.engine.send(.interruptionEnded(mayResume: true))
        XCTAssertFalse(s.player.isPlaying)
        let saved = try await position(s, 0)
        XCTAssertEqual(saved, 8_000)
    }

    // MARK: - Protection

    func testTheLoadedEpisodeCannotBeRemovedUntilItIsStopped() async throws {
        let s = try await setup()
        await start(s, 0)
        s.player.pause()
        await s.player.checkpoint()
        await assertLoaded { try await s.store.removeDownload(s.episodes[0].id, files: s.files) }
        await assertLoaded { try await s.store.unfollow(showId: 1) }
        try await s.store.removeDownload(s.episodes[1].id, files: s.files)

        s.player.stop()
        XCTAssertNil(s.player.current)
        XCTAssertNil(s.engine.loaded)
        await s.player.settle()
        try await s.store.removeDownload(s.episodes[0].id, files: s.files)
        XCTAssertTrue(try s.files.names().isEmpty)
        try await s.store.unfollow(showId: 1)
    }

    func testSwitchingMovesTheProtection() async throws {
        let s = try await setup()
        await start(s, 0)
        await start(s, 1)
        try await s.store.removeDownload(s.episodes[0].id, files: s.files)
        await assertLoaded { try await s.store.removeDownload(s.episodes[1].id, files: s.files) }
    }

    func testStoppingRightAfterPlayLeavesNothingLoaded() async throws {
        let s = try await setup()
        s.player.play(s.episodes[0], showTitle: "River Journal")
        s.player.stop()
        await s.player.settle()
        XCTAssertNil(s.engine.loaded)
        try await s.store.removeDownload(s.episodes[0].id, files: s.files)
    }

    private func assertLoaded(_ work: () async throws -> Void) async {
        do {
            try await work()
            XCTFail("the loaded episode must be protected")
        } catch { XCTAssertEqual(error as? LibraryError, .episodeLoaded) }
    }
}
