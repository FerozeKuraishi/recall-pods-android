import Foundation
import RecallRules
import XCTest
@testable import RecallLibrary

@MainActor
final class CleanupTests: XCTestCase {
    private let day = Retention.dayMs
    private var now: Int64 { 100 * Retention.dayMs }
    @MainActor private final class Counter { var count = 0 }

    private struct Setup {
        let store: LibraryStore, files: MediaFiles, cleanup: Cleanup, finished: Counter, show: Int64
        /// Newest first.
        let ids: [Int64]
    }

    /// Five episodes, all on the phone. The show keeps the newest three.
    private func setup() async throws -> Setup {
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        addTeardownBlock { try? FileManager.default.removeItem(at: folder) }
        let files = try MediaFiles(folder: folder.appendingPathComponent("Audio"))
        let store = try LibraryStore(path: folder.appendingPathComponent("library.db").path)
        let feed = ParsedFeed(title: "River Journal", episodes: (0..<5).map {
            ParsedEpisode(guid: "g\($0)", title: "Episode \($0)", pubTs: Int64(9 - $0), audioUrl: "https://a.example/\($0).mp3")
        })
        let show = try await store.follow(feedUrl: "https://feeds.example/river", feed: feed, now: 1)
        let ids = try await store.episodes(showId: show).map(\.id)
        let now = now
        for id in ids {
            let generation = try await store.queueDownload(id).generation
            try Data(count: 5).write(to: files.partial(generation))
            try await store.promote(generation, bytes: 5, files: files, now: now)
        }
        let finished = Counter()
        let cleanup = Cleanup(store: store, files: files, now: { now }, onFinish: { finished.count += 1 })
        return Setup(store: store, files: files, cleanup: cleanup, finished: finished, show: show, ids: ids)
    }

    private func downloaded(_ s: Setup) async throws -> [Int64] {
        try await s.store.episodes(showId: s.show).filter(\.downloaded).map(\.id)
    }

    private func candidates(_ s: Setup) async throws -> [Int64] {
        try await s.store.cleanupCandidates(s.files, now: now).map(\.id)
    }

    // MARK: - Rules

    func testOlderEpisodesAreOfferedWithTheirReason() async throws {
        let s = try await setup()
        let found = try await s.store.cleanupCandidates(s.files, now: now)
        XCTAssertEqual(found.map(\.id), [s.ids[4], s.ids[3]])
        XCTAssertEqual(found.map(\.reason), ["Beyond the newest 3", "Beyond the newest 3"])
        XCTAssertEqual(found.map(\.bytes), [5, 5])
        XCTAssertEqual(found.first?.title, "Episode 4")
        XCTAssertEqual(found.first?.showTitle, "River Journal")
        XCTAssertTrue(found.allSatisfy { $0.modifiedAt > 0 })
    }

    func testPlayedEpisodesWaitForTheChosenTime() async throws {
        let s = try await setup()
        var settings = CleanupSettings()
        settings.deleteOutsideLatest = false
        settings.playedAfterDays = 7
        try await s.store.setCleanupSettings(settings)
        try await s.store.markPlayed(s.ids[0], now: now - 7 * day)
        try await s.store.markPlayed(s.ids[1], now: now - 7 * day + 1)
        let found = try await s.store.cleanupCandidates(s.files, now: now)
        XCTAssertEqual(found.map(\.id), [s.ids[0]])
        XCTAssertEqual(found.first?.reason, "Played")
    }

    func testOldDownloadsAreOfferedOnlyWhenChosen() async throws {
        let s = try await setup()
        try await s.store.execute("UPDATE episodes SET downloaded_at=\(now - 30 * day) WHERE id=\(s.ids[0])")
        var settings = CleanupSettings()
        settings.deleteOutsideLatest = false
        try await s.store.setCleanupSettings(settings)
        let without = try await candidates(s)
        XCTAssertEqual(without, [])
        settings.downloadedBeforeDays = 30
        try await s.store.setCleanupSettings(settings)
        let found = try await s.store.cleanupCandidates(s.files, now: now)
        XCTAssertEqual(found.map(\.id), [s.ids[0]])
        XCTAssertEqual(found.first?.reason, "Downloaded 30 days ago or earlier")
    }

    func testProtectedLoadedAndExcludedEpisodesAreNeverOffered() async throws {
        let s = try await setup()
        try await s.store.setKept(s.ids[4], true)
        _ = try await s.store.openForPlayback(s.ids[3], files: s.files)
        let none = try await candidates(s)
        XCTAssertEqual(none, [])
        await s.store.closePlayback(s.ids[3])
        try await s.store.setKept(s.ids[4], false)
        try await s.store.setAutoDelete(showId: s.show, false)
        let excluded = try await candidates(s)
        XCTAssertEqual(excluded, [])
        try await s.store.setAutoDelete(showId: s.show, true)
        let all = try await candidates(s)
        XCTAssertEqual(all.count, 2)
    }

    func testTheRulesAreRememberedAndStartWithoutAutomaticCleanup() async throws {
        let s = try await setup()
        let first = try await s.store.cleanupSettings()
        XCTAssertEqual(first, CleanupSettings())
        XCTAssertFalse(first.automatic)
        var changed = first
        changed.automatic = true
        changed.deletePlayed = false
        changed.playedAfterDays = 30
        changed.deleteOutsideLatest = false
        changed.downloadedBeforeDays = 90
        try await s.store.setCleanupSettings(changed)
        let saved = try await s.store.cleanupSettings()
        XCTAssertEqual(saved, changed)
        // A damaged value must not mean "delete at once".
        try await s.store.execute("UPDATE settings SET value='0' WHERE name IN ('cleanup_played_days','cleanup_download_days')")
        let repaired = try await s.store.cleanupSettings()
        XCTAssertEqual(repaired.playedAfterDays, 1)
        XCTAssertNil(repaired.downloadedBeforeDays)
    }

    // MARK: - Removing

    func testOnlyTheApprovedFilesAreRemoved() async throws {
        let s = try await setup()
        await s.cleanup.refresh()
        XCTAssertEqual(s.cleanup.candidates.count, 2)
        let result = await s.cleanup.remove(Array(s.cleanup.candidates.prefix(1)))
        XCTAssertEqual(result, CleanupResult(removed: 1))
        let left = try await downloaded(s)
        XCTAssertEqual(left, Array(s.ids.prefix(4)))
        XCTAssertEqual(s.cleanup.candidates.map(\.id), [s.ids[3]])
        XCTAssertEqual(s.finished.count, 1)
        XCTAssertEqual(try s.files.names().count, 4)
        let wanted = try await s.store.wantedDownloads(now: now)
        XCTAssertEqual(wanted, [])
    }

    func testAChangedFileIsNoLongerApproved() async throws {
        let s = try await setup()
        let seen = try await s.store.cleanupCandidates(s.files, now: now)
        let file = try XCTUnwrap(s.files.audio(XCTUnwrap(seen.first).key))
        try Data(count: 6).write(to: file)
        try FileManager.default.setAttributes([.modificationDate: Date(timeIntervalSince1970: 5)], ofItemAtPath: XCTUnwrap(s.files.audio(XCTUnwrap(seen.last).key)).path)
        let result = try await s.store.clean(seen, files: s.files, now: now)
        XCTAssertEqual(result, CleanupResult(skipped: 2))
        let left = try await downloaded(s)
        XCTAssertEqual(left.count, 5)
    }

    func testWhatWasProtectedOrStartedSinceTheReviewStays() async throws {
        let s = try await setup()
        let seen = try await s.store.cleanupCandidates(s.files, now: now)
        try await s.store.setKept(s.ids[4], true)
        _ = try await s.store.openForPlayback(s.ids[3], files: s.files)
        let result = try await s.store.clean(seen, files: s.files, now: now)
        XCTAssertEqual(result, CleanupResult(skipped: 2))
        let left = try await downloaded(s)
        XCTAssertEqual(left.count, 5)
    }

    func testAnInventedApprovalRemovesNothing() async throws {
        let s = try await setup()
        let seen = try await s.store.cleanupCandidates(s.files, now: now)
        var fake = try XCTUnwrap(seen.first)
        fake.id = s.ids[0] // newest, not a candidate
        let result = try await s.store.clean([fake], files: s.files, now: now)
        XCTAssertEqual(result, CleanupResult(skipped: 1))
    }

    func testTheResultIsExplained() {
        XCTAssertEqual(CleanupResult(removed: 1).message, "Removed 1 download.")
        XCTAssertEqual(CleanupResult(removed: 3).message, "Removed 3 downloads.")
        XCTAssertEqual(CleanupResult(removed: 2, skipped: 1).message, "Removed 2 downloads. 1 was skipped because it changed.")
        XCTAssertEqual(CleanupResult(skipped: 2).message, "Nothing was removed. 2 were skipped because they changed.")
        XCTAssertEqual(CleanupResult(removed: 1, failed: 1).message, "Removed 1 download. 1 couldn't be removed. Try again.")
    }

    // MARK: - Automatic

    func testNothingIsRemovedWithoutAskingUntilTurnedOn() async throws {
        let s = try await setup()
        await s.cleanup.appOpened()
        let before = try await downloaded(s)
        XCTAssertEqual(before.count, 5)
        XCTAssertEqual(s.cleanup.candidates.count, 2)

        var settings = s.cleanup.settings
        settings.automatic = true
        await s.cleanup.set(settings)
        await s.cleanup.refresh()
        let stillThere = try await downloaded(s)
        XCTAssertEqual(stillThere.count, 5, "turning it on or looking must not remove anything yet")

        await s.cleanup.appOpened()
        let after = try await downloaded(s)
        XCTAssertEqual(after, Array(s.ids.prefix(3)))
        XCTAssertEqual(s.cleanup.candidates, [])
        XCTAssertEqual(s.finished.count, 1)
    }

    func testProtectingAndExcludingUpdateTheOffer() async throws {
        let s = try await setup()
        await s.cleanup.refresh()
        await s.cleanup.setProtected(s.ids[4], true)
        XCTAssertEqual(s.cleanup.protected, [s.ids[4]])
        XCTAssertEqual(s.cleanup.candidates.map(\.id), [s.ids[3]])
        await s.cleanup.setIncluded(s.show, false)
        XCTAssertEqual(s.cleanup.candidates, [])
        let shows = try await s.store.shows()
        XCTAssertEqual(shows.first?.autoDelete, false)
        XCTAssertEqual(s.finished.count, 1)
    }
}
