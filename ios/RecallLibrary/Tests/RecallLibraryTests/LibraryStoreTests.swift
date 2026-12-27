import Foundation
import RecallRules
import XCTest
@testable import RecallLibrary

final class LibraryStoreTests: XCTestCase {
    private var folder = URL(fileURLWithPath: "/")
    private var path: String { folder.appendingPathComponent("library.db").path }
    private let address = "https://feeds.example/river"

    override func setUpWithError() throws {
        folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
    }

    override func tearDownWithError() throws { try FileManager.default.removeItem(at: folder) }

    private func feed(_ title: String = "River Journal", _ count: Int = 5, host: String = "a") -> ParsedFeed {
        ParsedFeed(title: title, author: "Example Radio", artUrl: "https://feeds.example/art.jpg", episodes: (0..<count).map {
            ParsedEpisode(guid: "g\($0)", title: "Episode \($0)", pubTs: Int64($0) * 1000, audioUrl: "https://\(host).example/\($0).mp3",
                          durationS: 90, description: "Notes \($0)", transcriptUrl: $0 == 0 ? "https://\(host).example/0.vtt" : nil)
        })
    }

    func testLibrarySurvivesReopening() async throws {
        var store: LibraryStore? = try LibraryStore(path: path)
        let id = try await store!.follow(feedUrl: address, feed: feed(), keepLatest: 2, now: 1)
        let before = try await store!.episodes(showId: id)
        store = nil

        let reopened = try LibraryStore(path: path)
        let shows = try await reopened.shows()
        XCTAssertEqual(shows, [Show(id: id, title: "River Journal", author: "Example Radio", feedUrl: address,
                                    artUrl: "https://feeds.example/art.jpg", keepLatest: 2, autoDelete: true)])
        let after = try await reopened.episodes(showId: id)
        XCTAssertEqual(after, before)
        XCTAssertEqual(after.map(\.title), ["Episode 4", "Episode 3", "Episode 2", "Episode 1", "Episode 0"])
        XCTAssertEqual(after.last?.transcriptUrl, "https://a.example/0.vtt")
    }

    func testFollowingTwiceKeepsOneShow() async throws {
        let store = try LibraryStore(path: path)
        let first = try await store.follow(feedUrl: address, feed: feed("River Journal", 2), now: 1)
        let second = try await store.follow(feedUrl: address, feed: feed("River Journal", 3), keepLatest: 1, now: 2)
        XCTAssertEqual(first, second)
        let shows = try await store.shows()
        XCTAssertEqual(shows.map(\.keepLatest), [3], "following again must not change the listener's choice")
        let count = try await store.episodes(showId: first).count
        XCTAssertEqual(count, 3)
    }

    func testRefreshMovesAudioButKeepsListeningState() async throws {
        let store = try LibraryStore(path: path)
        let id = try await store.follow(feedUrl: address, feed: feed("River Journal", 2), now: 1)
        try await store.execute("UPDATE episodes SET position_ms=12000, kept=1, played=1, played_at=5, audio_key='x', summary='s' WHERE guid='g0'")
        let old = try await store.episodes(showId: id)

        let added = try await store.refresh(showId: id, feed: feed("Renamed", 3, host: "b"))
        XCTAssertEqual(added, 1)
        let new = try await store.episodes(showId: id)
        let episode = try XCTUnwrap(new.first { $0.guid == "g0" })
        XCTAssertEqual(episode.id, old.first { $0.guid == "g0" }?.id)
        XCTAssertEqual(episode.audioUrl, "https://b.example/0.mp3")
        XCTAssertEqual(episode.transcriptUrl, "https://b.example/0.vtt")
        XCTAssertEqual(episode.positionMs, 12000)
        XCTAssertTrue(episode.kept && episode.played && episode.downloaded)
        let untouched = try await store.number("SELECT COUNT(*) FROM episodes WHERE guid='g0' AND summary='s' AND played_at=5 AND audio_key='x'")
        XCTAssertEqual(untouched, 1)

        // An episode that leaves the feed stays in the library.
        _ = try await store.refresh(showId: id, feed: feed("River Journal", 1))
        let count = try await store.episodes(showId: id).count
        XCTAssertEqual(count, 3)
    }

    func testIdsAreNeverReusedAfterUnfollowing() async throws {
        var store = try LibraryStore(path: path)
        let first = try await store.follow(feedUrl: address, feed: feed(), now: 1)
        let used = try await store.episodes(showId: first).map(\.id)
        try await store.unfollow(showId: first)
        let left = try await store.shows()
        XCTAssertEqual(left, [])
        store = try LibraryStore(path: path)
        let second = try await store.follow(feedUrl: address, feed: feed(), now: 2)
        let fresh = try await store.episodes(showId: second).map(\.id)
        XCTAssertGreaterThan(second, first)
        XCTAssertEqual(fresh.count, 5)
        XCTAssertGreaterThan(try XCTUnwrap(fresh.min()), try XCTUnwrap(used.max()))
    }

    func testRunningOutOfIdsStopsInsteadOfReusingOne() async throws {
        let store = try LibraryStore(path: path)
        try await store.execute("INSERT INTO id_counters(name,last_id) VALUES('episodes', 9223372036854775807)")
        await assertThrows(LibraryError.database(13)) { try await store.follow(feedUrl: self.address, feed: self.feed(), now: 1) }
        let shows = try await store.shows()
        XCTAssertEqual(shows, [], "a failed follow must leave nothing behind")
    }

    func testFailedRefreshChangesNothing() async throws {
        let store = try LibraryStore(path: path)
        let id = try await store.follow(feedUrl: address, feed: feed("River Journal", 2), now: 1)
        let before = try await store.episodes(showId: id)
        XCTAssertEqual(before.count, 2)
        try await store.execute("CREATE TRIGGER full BEFORE INSERT ON episodes WHEN NEW.guid='g3' BEGIN SELECT RAISE(ABORT,'private title'); END")
        await assertThrows(LibraryError.database(19)) { try await store.refresh(showId: id, feed: self.feed("River Journal", 5, host: "b")) }
        let after = try await store.episodes(showId: id)
        XCTAssertEqual(after, before)
        // The store still works afterwards.
        try await store.execute("DROP TRIGGER full")
        let added = try await store.refresh(showId: id, feed: feed())
        XCTAssertEqual(added, 3)
    }

    func testRefreshingARemovedShowSavesNothing() async throws {
        let store = try LibraryStore(path: path)
        await assertThrows(LibraryError.showNotFound) { try await store.refresh(showId: 7, feed: self.feed()) }
        await assertThrows(LibraryError.showNotFound) { try await store.setKeepLatest(showId: 7, count: 1) }
        await assertThrows(LibraryError.showNotFound) { try await store.unfollow(showId: 7) }
    }

    func testUnfollowRefusesALoadedOrDownloadedEpisode() async throws {
        let store = try LibraryStore(path: path)
        let id = try await store.follow(feedUrl: address, feed: feed(), now: 1)
        let saved = try await store.episodes(showId: id)
        let loaded = try XCTUnwrap(saved.first).id
        let files = try MediaFiles(folder: URL(fileURLWithPath: path + "-audio"))
        _ = try await store.openForPlayback(loaded, files: files)
        await assertThrows(LibraryError.episodeLoaded) { try await store.unfollow(showId: id) }
        await store.closePlayback(loaded)
        try await store.execute("UPDATE episodes SET audio_key='x' WHERE id=\(loaded)")
        await assertThrows(LibraryError.hasDownloads) { try await store.unfollow(showId: id) }
        let shows = try await store.shows()
        XCTAssertEqual(shows.count, 1)
    }

    func testEpisodeCountMustBePositiveOrAll() async throws {
        let store = try LibraryStore(path: path)
        for count in [0, -2] {
            await assertThrows(LibraryError.invalidEpisodeCount) {
                try await store.follow(feedUrl: self.address, feed: self.feed(), keepLatest: count, now: 1)
            }
        }
        let id = try await store.follow(feedUrl: address, feed: feed(), now: 1)
        await assertThrows(LibraryError.invalidEpisodeCount) { try await store.setKeepLatest(showId: id, count: 0) }
        try await store.setKeepLatest(showId: id, count: Retention.allEpisodes)
        let latest = try await store.latest(now: 1)
        XCTAssertEqual(latest.count, 5)
    }

    func testLatestFollowsTheSharedRetentionCases() async throws {
        var root = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { root.deleteLastPathComponent() }
        let data = try Data(contentsOf: root.appendingPathComponent("contracts/v1/retention.json"))
        let cases = try JSONDecoder().decode(RetentionCases.self, from: data).cases
        XCTAssertFalse(cases.isEmpty)
        for item in cases {
            let store = try LibraryStore(path: folder.appendingPathComponent(item.id).path)
            try await store.execute("INSERT INTO shows(id,title,feed_url,keep_latest,added_at) VALUES(1,'T','u',\(item.keepLatest),0)")
            for e in item.episodes {
                try await store.execute("""
                    INSERT INTO episodes(id,show_id,guid,title,pub_ts,audio_url,played,audio_key,auto_download_blocked)
                    VALUES(\(e.id),1,'\(e.id)','T',\(e.pubTs),'u',\(e.played == true ? 1 : 0),\(e.downloaded == true ? "'k'" : "NULL"),\(e.autoDownloadBlocked == true ? 1 : 0))
                    """)
            }
            let shown = try await store.latest(now: item.now).map(\.id)
            let expected = Set(item.expected.download + item.episodes.filter { $0.downloaded == true }.map(\.id))
            XCTAssertEqual(Set(shown), expected, item.id)
            XCTAssertEqual(shown.count, expected.count, item.id)
        }
    }

    func testLatestMixesShowsNewestFirst() async throws {
        let store = try LibraryStore(path: path)
        try await store.follow(feedUrl: address, feed: feed("b show"), keepLatest: 2, now: 1)
        let other = ParsedFeed(title: "A show", episodes: [ParsedEpisode(guid: "x", title: "Between", pubTs: 3500, audioUrl: "https://a.example/x.mp3")])
        try await store.follow(feedUrl: "https://feeds.example/other", feed: other, now: 1)
        let latest = try await store.latest(now: 1)
        XCTAssertEqual(latest.map(\.title), ["Episode 4", "Between", "Episode 3"])
        let shows = try await store.shows()
        XCTAssertEqual(shows.map(\.title), ["A show", "b show"])
    }

    func testANewerLibraryIsRefusedAndLeftAlone() async throws {
        var store: LibraryStore? = try LibraryStore(path: path)
        try await store!.follow(feedUrl: address, feed: feed(), now: 1)
        try await store!.execute("PRAGMA user_version=99")
        store = nil
        let before = try Data(contentsOf: URL(fileURLWithPath: path))
        XCTAssertThrowsError(try LibraryStore(path: path)) { XCTAssertEqual($0 as? LibraryError, .madeByNewerVersion) }
        XCTAssertEqual(try Data(contentsOf: URL(fileURLWithPath: path)), before)
    }

    func testADamagedFileIsRefusedAndLeftAlone() throws {
        let junk = Data(repeating: 65, count: 4096)
        try junk.write(to: URL(fileURLWithPath: path))
        XCTAssertThrowsError(try LibraryStore(path: path)) { XCTAssertEqual($0 as? LibraryError, .cannotOpen) }
        XCTAssertEqual(try Data(contentsOf: URL(fileURLWithPath: path)), junk)
    }

    func testTextIsStoredExactly() async throws {
        let store = try LibraryStore(path: path)
        let odd = "O'Brien \"📚\"); DROP TABLE shows;-- \u{0} end"
        let id = try await store.follow(feedUrl: address, feed: ParsedFeed(title: odd, episodes: [
            ParsedEpisode(guid: odd, title: odd, pubTs: -5, audioUrl: "u", description: "")]), now: 1)
        let shows = try await store.shows()
        XCTAssertEqual(shows.map(\.title), [odd])
        let episode = try await store.episodes(showId: id).first
        XCTAssertEqual(episode?.guid, odd)
        XCTAssertEqual(episode?.pubTs, -5)
        XCTAssertEqual(episode?.description, "")
        XCTAssertNil(episode?.artUrl)
    }

    private func assertThrows<T>(_ expected: LibraryError, line: UInt = #line, _ body: () async throws -> T) async {
        do {
            _ = try await body()
            XCTFail("expected \(expected)", line: line)
        } catch { XCTAssertEqual(error as? LibraryError, expected, line: line) }
    }
}

private struct RetentionCases: Decodable {
    struct Case: Decodable {
        let id: String, now: Int64, keepLatest: Int, episodes: [Item], expected: Expected
    }
    struct Item: Decodable {
        let id: Int64, pubTs: Int64, downloaded: Bool?, played: Bool?, autoDownloadBlocked: Bool?
    }
    struct Expected: Decodable { let download: [Int64] }
    let cases: [Case]
}
