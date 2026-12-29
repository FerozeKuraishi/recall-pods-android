import Foundation
import XCTest
@testable import RecallLibrary

@MainActor
final class LibraryExportTests: XCTestCase {
    private func store() async throws -> LibraryStore {
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        addTeardownBlock { try? FileManager.default.removeItem(at: folder) }
        return try LibraryStore(path: folder.appendingPathComponent("library.db").path)
    }

    @discardableResult
    private func follow(_ feed: String, _ title: String, _ guids: [String] = [], in store: LibraryStore) async throws -> Int64 {
        let episodes = guids.map { ParsedEpisode(guid: $0, title: "About \($0)", pubTs: 1, audioUrl: $0.hasPrefix("https") ? $0 : "https://a.example/SENTINEL-audio.mp3",
                                                 description: "SENTINEL-notes", transcriptUrl: "https://a.example/SENTINEL.vtt") }
        return try await store.follow(feedUrl: feed, feed: ParsedFeed(title: title, author: "SENTINEL-author", episodes: episodes), now: 1)
    }

    private func document(_ data: Data?) throws -> (text: String, shows: [[String: Any]], settings: [String: Any]) {
        let data = try XCTUnwrap(data)
        let whole = try XCTUnwrap(JSONSerialization.jsonObject(with: data) as? [String: Any])
        return (String(decoding: data, as: UTF8.self), try XCTUnwrap(whole["shows"] as? [[String: Any]]), try XCTUnwrap(whole["settings"] as? [String: Any]))
    }

    func testStateAndChoicesAreInTheFileAndNothingElse() async throws {
        let store = try await store()
        let show = try await follow("https://feeds.example/river", "River", ["a", "b"], in: store)
        try await store.setKeepLatest(showId: show, count: 10)
        try await store.setWifiOnly(false)
        var rules = CleanupSettings()
        rules.automatic = true
        rules.playedAfterDays = 30
        rules.downloadedBeforeDays = 90
        try await store.setCleanupSettings(rules)
        try await store.execute("""
            UPDATE episodes SET position_ms=9007199254740993, played=1, played_at=77, kept=1, auto_download_blocked=1, summary='Water.', summary_model='river-small',
            audio_key='SENTINEL-key', downloaded_at=5 WHERE guid='a'
            """)
        try await store.execute("INSERT INTO settings(name,value) VALUES('ai_address','https://SENTINEL.example'),('ai_model','SENTINEL-model'),('ai_needs_key','1')")
        try await store.execute("INSERT INTO chunks(episode_id,start_s,text) SELECT id,0,'SENTINEL-transcript' FROM episodes")

        let export = LibraryExport(store: store)
        await export.load()
        let made = try document(await export.file())

        XCTAssertFalse(made.text.contains("SENTINEL"), "Something private is in the file")
        XCTAssertEqual(made.settings as NSDictionary, ["wifiOnly": false, "cleanupEnabled": true, "playedAfterDays": 30, "deletePlayed": true,
                                                       "deleteOutsideLatest": true, "downloadedBeforeDays": 90, "deleteUnfinished": false] as NSDictionary)
        XCTAssertEqual(made.shows.count, 1)
        XCTAssertEqual(made.shows[0]["keepLatest"] as? Int, 10)
        let episodes = try XCTUnwrap(made.shows[0]["episodes"] as? [NSDictionary])
        XCTAssertEqual(episodes.first, ["guid": "a", "title": "About a", "positionMs": "9007199254740993", "played": true, "playedAtMs": "77", "kept": true,
                                        "autoDownloadBlocked": true, "summary": "Water.", "summaryModel": "river-small"] as NSDictionary)
        XCTAssertEqual(episodes.last?["playedAtMs"] as? NSNull, NSNull())
    }

    func testShowsThatMayBePrivateStartUnpicked() async throws {
        let store = try await store()
        let open = try await follow("https://feeds.example/river", "A", ["a"], in: store)
        let keyed = try await follow("https://feeds.example/lake?key=1", "B", in: store)
        // No ID in the feed, so its audio address became the ID, and that one holds a key.
        let fallback = try await follow("https://feeds.example/sea", "C", ["https://a.example/1.mp3?token=2"], in: store)
        let export = LibraryExport(store: store)
        await export.load()

        XCTAssertEqual(export.shows.map(\.check), [.ready, .mayBePrivate, .mayBePrivate])
        XCTAssertEqual(export.picked, [open])
        let first = try document(await export.file())
        XCTAssertEqual(first.shows.map { $0["title"] as? String }, ["A"])

        export.toggle(keyed)
        export.toggle(fallback)
        export.toggle(open)
        let second = try document(await export.file())
        XCTAssertEqual(second.shows.map { $0["title"] as? String }, ["B", "C"])
    }

    func testAnAddressWithAPasswordIsNeverExported() async throws {
        let store = try await store()
        let locked = try await follow("https://me:SENTINEL@feeds.example/river", "A", ["a"], in: store)
        try await follow("https://feeds.example/lake", "B", ["b", "https://me:SENTINEL@a.example/1.mp3"], in: store)
        let export = LibraryExport(store: store)
        await export.load()

        XCTAssertEqual(export.shows.map(\.check), [.hasPassword, .ready])
        XCTAssertEqual(export.shows.map(\.leftOut), [0, 1])
        XCTAssertEqual(export.shows.map(\.episodes), [1, 1])
        export.toggle(locked)
        XCTAssertFalse(export.picked.contains(locked))
        let made = try document(await export.file())
        XCTAssertFalse(made.text.contains("SENTINEL"))
        XCTAssertEqual((made.shows.first?["episodes"] as? [Any])?.count, 1)

        // Also when it is asked for directly.
        let direct = try await store.snapshot(of: [locked])
        XCTAssertEqual(direct.shows, [])
    }

    func testAnotherLoadStartsAgainAndCountsSummaries() async throws {
        let store = try await store()
        let show = try await follow("https://feeds.example/river", "A", ["a", "b"], in: store)
        try await store.execute("UPDATE episodes SET summary='x' WHERE guid='b'")
        let export = LibraryExport(store: store)
        await export.load()
        XCTAssertEqual(export.shows, [ExportShow(id: show, title: "A", episodes: 2, summaries: 1, leftOut: 0, check: .ready)])
        export.toggle(show)
        XCTAssertEqual(export.picked, [])
        await export.load()
        XCTAssertEqual(export.picked, [show])
    }

    func testAFailureIsReportedAndMakesNoFile() async throws {
        let store = try await store()
        try await follow("https://feeds.example/river", "A", in: store)
        let export = LibraryExport(store: store)
        await export.load()
        try await store.execute("DROP TABLE settings")
        let file = await export.file()
        XCTAssertNil(file)
        XCTAssertTrue(export.hasFailed)
    }
}
