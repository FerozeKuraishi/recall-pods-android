import Foundation
import XCTest
@testable import RecallLibrary

final class TransferStoreTests: XCTestCase {
    private var folder = URL(fileURLWithPath: "/")
    private var path: String { folder.appendingPathComponent("library.db").path }
    private let address = "https://feeds.example/river"

    override func setUpWithError() throws {
        folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
    }

    override func tearDownWithError() throws { try FileManager.default.removeItem(at: folder) }

    private func feed(host: String = "a") -> ParsedFeed {
        ParsedFeed(title: "River Journal", episodes: (0..<3).map {
            ParsedEpisode(guid: "g\($0)", title: "Episode \($0)", pubTs: Int64($0), audioUrl: "https://\(host).example/\($0).mp3")
        })
    }

    /// A store with one show. The first ID is the newest episode.
    private func open() async throws -> (store: LibraryStore, files: MediaFiles, show: Int64, ids: [Int64]) {
        let store = try LibraryStore(path: path)
        let files = try MediaFiles(folder: folder.appendingPathComponent("Audio"))
        let show = try await store.follow(feedUrl: address, feed: feed(), now: 1)
        return (store, files, show, try await store.episodes(showId: show).map(\.id))
    }

    private func names(_ files: MediaFiles) throws -> [String] {
        try FileManager.default.contentsOfDirectory(atPath: files.folder.path).sorted()
    }

    private func isDownloaded(_ id: Int64, _ store: LibraryStore) async throws -> Bool {
        try await store.number("SELECT COUNT(*) FROM episodes WHERE id=\(id) AND audio_key IS NOT NULL AND downloaded_at IS NOT NULL") == 1
    }

    // MARK: - Upgrade

    func testAVersion1LibraryIsUpgradedAndKeepsItsEpisodes() async throws {
        var opened: LibraryStore? = try await open().store
        try await opened!.execute("DROP TABLE IF EXISTS transfers")
        try await opened!.execute("DROP TABLE IF EXISTS settings")
        try await opened!.execute("DROP TABLE IF EXISTS chunks")
        try await opened!.execute("ALTER TABLE episodes DROP COLUMN summary_model")
        try await opened!.execute("PRAGMA user_version=1")
        opened = nil
        let store = try LibraryStore(path: path)
        let version = try await store.number("PRAGMA user_version")
        XCTAssertEqual(version, 4)
        let kept = try await store.number("SELECT COUNT(*) FROM episodes")
        XCTAssertEqual(kept, 3)
        let transfers = try await store.transfers()
        XCTAssertEqual(transfers, [])
    }

    func testWifiOnlyIsOnUntilChangedAndIsRemembered() async throws {
        var store = try LibraryStore(path: path)
        let first = try await store.wifiOnly()
        XCTAssertTrue(first)
        try await store.setWifiOnly(false)
        store = try LibraryStore(path: path)
        let second = try await store.wifiOnly()
        XCTAssertFalse(second)
    }

    // MARK: - Records

    func testAskingTwiceMakesOneDownload() async throws {
        let (store, _, _, ids) = try await open()
        let first = try await store.queueDownload(ids[0])
        let again = try await store.queueDownload(ids[0])
        XCTAssertEqual(first, again)
        XCTAssertEqual(first.phase, .queued)
        let all = try await store.transfers()
        XCTAssertEqual(all, [first])
        await assertThrows(.episodeNotFound) { try await store.queueDownload(999) }
    }

    func testWaitingIsRememberedAndIsNotAFailure() async throws {
        let (store, _, _, ids) = try await open()
        let started = try await store.queueDownload(ids[0])
        try await store.recordProgress(started.generation, bytes: 40, validator: "\"v1\"")
        try await store.wait(started.generation, for: .wifi)
        let reopened = try LibraryStore(path: path)
        let saved = try await reopened.transfers().first
        XCTAssertEqual(saved, Transfer(episodeId: ids[0], generation: started.generation, phase: .waiting, bytes: 40,
                                       validator: "\"v1\"", attempts: 0, wait: .wifi))
    }

    func testAFailureIsCountedAndCanBeRetried() async throws {
        let (store, _, _, ids) = try await open()
        let generation = try await store.queueDownload(ids[0]).generation
        try await store.fail(generation)
        let failed = try await store.transfers().first
        XCTAssertEqual(failed?.phase, .failed)
        XCTAssertEqual(failed?.attempts, 1)
        let retried = try await store.queueDownload(ids[0])
        XCTAssertEqual(retried.phase, .queued)
        XCTAssertEqual(retried.attempts, 1)
    }

    func testACancelledDownloadIgnoresLateNews() async throws {
        let (store, files, _, ids) = try await open()
        let old = try await store.queueDownload(ids[0]).generation
        try await store.cancelDownload(ids[0])
        let new = try await store.queueDownload(ids[0])
        XCTAssertGreaterThan(new.generation, old, "a number must never be reused")
        try Data(count: 5).write(to: files.partial(old))
        await assertThrows(.staleTransfer) { try await store.recordProgress(old, bytes: 5, validator: nil) }
        await assertThrows(.staleTransfer) { try await store.promote(old, bytes: 5, files: files, now: 9) }
        let all = try await store.transfers()
        XCTAssertEqual(all, [new])
        let downloaded = try await isDownloaded(ids[0], store)
        XCTAssertFalse(downloaded)
    }

    func testMovedAudioAndUnfollowingEndTheDownload() async throws {
        let (store, _, show, ids) = try await open()
        let first = try await store.queueDownload(ids[0])
        try await store.refresh(showId: show, feed: feed())
        let unchanged = try await store.transfers()
        XCTAssertEqual(unchanged, [first], "an ordinary refresh must not stop a download")
        try await store.refresh(showId: show, feed: feed(host: "b"))
        let moved = try await store.transfers()
        XCTAssertEqual(moved, [])
        _ = try await store.queueDownload(ids[0])
        try await store.unfollow(showId: show)
        let left = try await store.number("SELECT COUNT(*) FROM transfers")
        XCTAssertEqual(left, 0)
    }

    func testCancellingIsRemembered() async throws {
        let (store, files, _, ids) = try await open()
        try await store.cancelDownload(ids[0])
        let none = try await store.transfers()
        XCTAssertEqual(none, [], "there was nothing to cancel")
        let old = try await store.queueDownload(ids[0]).generation
        try await store.recordProgress(old, bytes: 5, validator: "\"v1\"")
        try Data(count: 5).write(to: files.partial(old))
        try await store.cancelDownload(ids[0])
        try await store.reconcile(files, now: 1)
        let saved = try await store.transfers()
        XCTAssertEqual(saved.map(\.phase), [.cancelled])
        XCTAssertEqual(saved.map(\.bytes), [0])
        XCTAssertEqual(try names(files), [])
        let latest = try await store.latest(now: 1).map(\.id)
        XCTAssertTrue(latest.contains(ids[0]), "a cancelled episode stays in Latest")
        let again = try await store.queueDownload(ids[0])
        XCTAssertEqual(again.phase, .queued)
    }

    func testOnlyNewEpisodesAreWanted() async throws {
        let (store, _, show, ids) = try await open()
        let other = ParsedFeed(title: "A", episodes: [ParsedEpisode(guid: "x", title: "X", pubTs: 1, audioUrl: "https://a.example/x.mp3")])
        let otherShow = try await store.follow(feedUrl: "https://feeds.example/a", feed: other, now: 1)
        let between = try await store.episodes(showId: otherShow).map(\.id)
        let all = try await store.wantedDownloads(now: 1)
        XCTAssertEqual(all, [ids[0]] + between + Array(ids[1...]), "newest first across shows")
        try await store.queueDownload(ids[0])
        try await store.queueDownload(ids[1])
        try await store.cancelDownload(ids[1])
        try await store.execute("UPDATE episodes SET audio_key='x' WHERE id=\(ids[2])")
        let rest = try await store.wantedDownloads(now: 1)
        XCTAssertEqual(rest, between)
        try await store.setKeepLatest(showId: show, count: 1)
        let fewer = try await store.wantedDownloads(now: 1)
        XCTAssertEqual(fewer, between)
    }

    // MARK: - Files

    func testACompleteFileBecomesTheEpisodesAudio() async throws {
        let (store, files, _, ids) = try await open()
        try await store.execute("UPDATE episodes SET auto_download_blocked=1")
        let generation = try await store.queueDownload(ids[0]).generation
        try Data("hello".utf8).write(to: files.partial(generation))
        try await store.promote(generation, bytes: 5, files: files, now: 77)
        let key = MediaFiles.audioKey(episodeId: ids[0], generation: generation)
        XCTAssertEqual(try names(files), [key])
        XCTAssertEqual(try Data(contentsOf: XCTUnwrap(files.audio(key))), Data("hello".utf8))
        let saved = try await store.number("SELECT COUNT(*) FROM episodes WHERE id=\(ids[0]) AND audio_key='\(key)' AND downloaded_at=77 AND auto_download_blocked=0")
        XCTAssertEqual(saved, 1)
        let left = try await store.transfers()
        XCTAssertEqual(left, [])
        await assertThrows(.alreadyDownloaded) { try await store.queueDownload(ids[0]) }
    }

    func testAShortFileIsNeverPromoted() async throws {
        let (store, files, _, ids) = try await open()
        let generation = try await store.queueDownload(ids[0]).generation
        try Data(count: 4).write(to: files.partial(generation))
        await assertThrows(.incompleteFile) { try await store.promote(generation, bytes: 5, files: files, now: 1) }
        XCTAssertEqual(try names(files), ["\(generation).part"])
        let downloaded = try await isDownloaded(ids[0], store)
        XCTAssertFalse(downloaded)
    }

    func testOnlyTheAppsOwnFileNamesAreAccepted() throws {
        let files = try MediaFiles(folder: folder.appendingPathComponent("Audio"))
        XCTAssertNotNil(files.audio("12-3.audio"))
        for key in ["", "..", "../library.db", "/etc/hosts", "12-3.audio/..", "12.audio", "1-2-3.audio", "a-b.audio", "-1-2.audio", "12-3.part"] {
            XCTAssertNil(files.audio(key), key)
        }
    }

    // MARK: - Restart

    func testRestartFinishesAMoveThatWasInterrupted() async throws {
        // The app can stop just before or just after the file is renamed.
        for renamed in [false, true] {
            let (store, files, show, ids) = try await open()
            let generation = try await store.queueDownload(ids[0]).generation
            try await store.execute("UPDATE transfers SET phase='promoting', bytes=5 WHERE generation=\(generation)")
            let key = MediaFiles.audioKey(episodeId: ids[0], generation: generation)
            try Data(count: 5).write(to: renamed ? files.folder.appendingPathComponent(key) : files.partial(generation))
            let reopened = try LibraryStore(path: path)
            try await reopened.reconcile(files, now: 5)
            let downloaded = try await isDownloaded(ids[0], reopened)
            XCTAssertTrue(downloaded, "renamed: \(renamed)")
            XCTAssertEqual(try names(files), [key], "renamed: \(renamed)")
            let left = try await reopened.transfers()
            XCTAssertEqual(left, [])
            try await store.execute("UPDATE episodes SET audio_key=NULL, downloaded_at=NULL")
            try await store.unfollow(showId: show)
            try FileManager.default.removeItem(at: files.folder)
        }
    }

    func testRestartNeverTreatsAPartialFileAsComplete() async throws {
        let (store, files, _, ids) = try await open()
        let generation = try await store.queueDownload(ids[0]).generation
        try await store.execute("UPDATE transfers SET phase='promoting', bytes=5 WHERE generation=\(generation)")
        try Data(count: 3).write(to: files.partial(generation))
        try await store.reconcile(files, now: 5)
        let saved = try await store.transfers().first
        XCTAssertEqual(saved?.phase, .queued)
        XCTAssertEqual(saved?.bytes, 0, "without a validator the download starts again")
        let downloaded = try await isDownloaded(ids[0], store)
        XCTAssertFalse(downloaded)
    }

    func testRestartQueuesARunningDownloadFromWhatIsReallyOnDisk() async throws {
        let (store, files, _, ids) = try await open()
        let resumable = try await store.queueDownload(ids[0]).generation, plain = try await store.queueDownload(ids[1]).generation
        try await store.recordProgress(resumable, bytes: 10, validator: "\"v1\"")
        try await store.recordProgress(plain, bytes: 10, validator: nil)
        for generation in [resumable, plain] { try Data(count: 7).write(to: files.partial(generation)) }
        try await store.reconcile(files, now: 5)
        let saved = try await store.transfers()
        XCTAssertEqual(saved.map(\.phase), [.queued, .queued])
        XCTAssertEqual(saved.map(\.bytes), [7, 0])
        XCTAssertEqual(saved.map(\.attempts), [0, 0])
        XCTAssertEqual(try names(files), ["\(resumable).part"])
    }

    func testRestartRemovesLeftoversAndNoticesMissingAudio() async throws {
        let (store, files, _, ids) = try await open()
        let generation = try await store.queueDownload(ids[0]).generation
        try Data(count: 5).write(to: files.partial(generation))
        try await store.promote(generation, bytes: 5, files: files, now: 1)
        let key = MediaFiles.audioKey(episodeId: ids[0], generation: generation)
        try await store.execute("UPDATE episodes SET audio_key='\(ids[1])-999.audio', downloaded_at=1 WHERE id=\(ids[1])")
        for name in ["998.part", "\(ids[2])-997.audio", "notes.txt"] { try Data(count: 1).write(to: files.folder.appendingPathComponent(name)) }
        try await store.reconcile(files, now: 5)
        XCTAssertEqual(try names(files), [key, "notes.txt"].sorted(), "files the app didn't name are left alone")
        let present = try await isDownloaded(ids[0], store), missing = try await isDownloaded(ids[1], store)
        XCTAssertTrue(present)
        XCTAssertFalse(missing)
    }

    private func assertThrows<T>(_ expected: LibraryError, line: UInt = #line, _ body: () async throws -> T) async {
        do {
            _ = try await body()
            XCTFail("expected \(expected)", line: line)
        } catch { XCTAssertEqual(error as? LibraryError, expected, line: line) }
    }

    // MARK: - Removing

    private func save(_ id: Int64, bytes: Int, _ store: LibraryStore, _ files: MediaFiles) async throws {
        let generation = try await store.queueDownload(id).generation
        try Data(count: bytes).write(to: files.partial(generation))
        try await store.promote(generation, bytes: Int64(bytes), files: files, now: 1)
    }

    func testRemovingAudioDeletesTheFileAndIsRemembered() async throws {
        let (store, files, show, ids) = try await open()
        try await save(ids[0], bytes: 5, store, files)
        try await save(ids[1], bytes: 6, store, files)
        try await store.removeDownload(ids[0], files: files)

        let gone = try await store.episodes(showId: show).first { $0.id == ids[0] }
        XCTAssertEqual(gone?.downloaded, false)
        XCTAssertEqual(try names(files).count, 1, "only the other episode's file is left")
        let wanted = try await store.wantedDownloads(now: 1)
        XCTAssertEqual(wanted, [ids[2]], "it must not download again by itself")

        try await store.removeDownload(ids[0], files: files) // nothing left to do
        try await save(ids[0], bytes: 5, store, files) // the listener can still ask for it
        let back = try await isDownloaded(ids[0], store)
        XCTAssertTrue(back)
    }

    func testRemovingToleratesAMissingFile() async throws {
        let (store, files, _, ids) = try await open()
        try await save(ids[0], bytes: 5, store, files)
        for name in try names(files) { try files.remove(name) }
        try await store.removeDownload(ids[0], files: files)
        let still = try await isDownloaded(ids[0], store)
        XCTAssertFalse(still)
    }

    func testAFailedRemovalKeepsTheEpisodesAudio() async throws {
        let (store, files, _, ids) = try await open()
        try await save(ids[0], bytes: 5, store, files)
        try FileManager.default.removeItem(at: files.folder) // the folder can't be read
        do {
            try await store.removeDownload(ids[0], files: files)
            XCTFail("a failed removal must be reported")
        } catch { XCTAssertEqual(error as? LibraryError, .cannotRemove) }
        let still = try await isDownloaded(ids[0], store)
        XCTAssertTrue(still)
    }

    func testDownloadsAreListedWithTheirSizes() async throws {
        let (store, files, _, ids) = try await open()
        try await save(ids[2], bytes: 5, store, files)
        try await save(ids[1], bytes: 6, store, files)
        let waiting = try await store.queueDownload(ids[0]).generation
        try await store.recordProgress(waiting, bytes: 7, validator: "\"v\"")

        let items = try await store.downloadItems(files)
        XCTAssertEqual(items.map(\.id), [ids[0], ids[1], ids[2]])
        XCTAssertEqual(items.map(\.bytes), [7, 6, 5])
        XCTAssertEqual(items.map { $0.transfer?.phase }, [.downloading, nil, nil])
        XCTAssertEqual(Set(items.map(\.showTitle)), ["River Journal"])
    }
}
