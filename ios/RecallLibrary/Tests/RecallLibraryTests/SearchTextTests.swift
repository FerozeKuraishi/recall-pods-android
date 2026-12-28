import Foundation
import XCTest
@testable import RecallLibrary

@MainActor
final class SearchTextTests: XCTestCase {
    private struct Setup { let store: LibraryStore, files: MediaFiles, show: Int64, ids: [Int64], path: String }

    /// Three episodes, newest first. The first two are on the phone. Episode 0 has a transcript link and notes, 1 only notes.
    private func setup(notes: String = "Boats and otters.") async throws -> Setup {
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        addTeardownBlock { try? FileManager.default.removeItem(at: folder) }
        let files = try MediaFiles(folder: folder.appendingPathComponent("Audio"))
        let path = folder.appendingPathComponent("library.db").path
        let store = try LibraryStore(path: path)
        let show = try await store.follow(feedUrl: "https://feeds.example/river", feed: feed(notes), now: 1)
        let ids = try await store.episodes(showId: show).map(\.id)
        for id in ids.prefix(2) {
            let generation = try await store.queueDownload(id).generation
            try Data(count: 5).write(to: files.partial(generation))
            try await store.promote(generation, bytes: 5, files: files, now: 1)
        }
        return Setup(store: store, files: files, show: show, ids: ids, path: path)
    }

    private func feed(_ notes: String = "Boats and otters.", link: String = "https://a.example/0.vtt") -> ParsedFeed {
        ParsedFeed(title: "River Journal", episodes: (0..<3).map {
            ParsedEpisode(guid: "g\($0)", title: "Episode \($0)", pubTs: Int64(9 - $0), audioUrl: "https://a.example/\($0).mp3",
                          description: notes, transcriptUrl: $0 == 0 ? link : nil)
        })
    }

    private let link = "https://a.example/0.vtt"
    private func piece(_ startS: Double, _ text: String) -> Transcripts.Segment { .init(startS: startS, text: text) }

    // MARK: - What is searchable

    func testNotesOfDownloadedEpisodesAreSearchable() async throws {
        let s = try await setup()
        let before = try await s.store.search("otters")
        XCTAssertEqual(before, [])
        let added = try await s.store.indexNotes()
        XCTAssertEqual(added, 2)
        let hits = try await s.store.search("otters")
        XCTAssertEqual(hits.map(\.episode.id).sorted(), s.ids.prefix(2).sorted())
        XCTAssertEqual(hits.first?.showTitle, "River Journal")
        XCTAssertEqual(hits.first?.source, .showNotes)
        XCTAssertEqual(hits.first.map { $0.startMs == nil }, true)
        XCTAssertEqual(hits.first?.excerpt.hasSuffix("Boats and otters."), true)
        let again = try await s.store.indexNotes(), count = try await s.store.searchableEpisodes()
        XCTAssertEqual(again, 0)
        XCTAssertEqual(count, 2)
    }

    func testAnEpisodeWithoutNotesIsNotLookedAtAgain() async throws {
        let s = try await setup(notes: " ")
        let first = try await s.store.indexNotes(), again = try await s.store.indexNotes(), count = try await s.store.searchableEpisodes()
        XCTAssertEqual([first, again, count], [0, 0, 0])
        let revision = try await s.store.number("SELECT text_revision FROM episodes WHERE id=\(s.ids[1])")
        XCTAssertGreaterThan(revision, 0)
    }

    func testATranscriptReplacesTheNotesAndKeepsItsTimes() async throws {
        let s = try await setup()
        try await s.store.indexNotes()
        let missing = try await s.store.missingTranscripts().map(\.id)
        XCTAssertEqual(missing, [s.ids[0]])
        let saved = try await s.store.saveTranscript([piece(0, "Welcome."), piece(12.5, "The ferry leaves.")], episodeId: s.ids[0], link: link)
        XCTAssertTrue(saved)
        let hits = try await s.store.search("ferry")
        XCTAssertEqual(hits.map(\.startMs), [12_500])
        XCTAssertEqual(hits.first?.source, .transcript)
        let otters = try await s.store.search("otters").map(\.episode.id), left = try await s.store.missingTranscripts()
        XCTAssertEqual(otters, [s.ids[1]])
        XCTAssertEqual(left, [])
        // A refresh or a new pass over the notes must not undo it.
        try await s.store.refresh(showId: s.show, feed: feed())
        try await s.store.indexNotes()
        let still = try await s.store.search("ferry").count
        XCTAssertEqual(still, 1)
    }

    func testALateTranscriptChangesNothing() async throws {
        let s = try await setup()
        try await s.store.indexNotes()
        try await s.store.refresh(showId: s.show, feed: feed(link: "https://b.example/new.vtt"))
        let moved = try await s.store.saveTranscript([piece(0, "Old ferry.")], episodeId: s.ids[0], link: link)
        XCTAssertFalse(moved)
        let gone = try await s.store.saveTranscript([piece(0, "Old ferry.")], episodeId: 999, link: link)
        XCTAssertFalse(gone)
        let hits = try await s.store.search("ferry"), rows = try await s.store.number("SELECT COUNT(*) FROM chunks")
        XCTAssertEqual(hits, [])
        XCTAssertEqual(rows, 2)
    }

    func testTextStaysWithoutItsAudioAndGoesWithItsShow() async throws {
        let s = try await setup()
        try await s.store.indexNotes()
        let old = try await s.store.search("otters")
        for id in s.ids.prefix(2) { try await s.store.removeDownload(id, files: s.files) }
        let kept = try await s.store.search("otters")
        XCTAssertEqual(kept.count, 2)
        XCTAssertEqual(kept.first?.episode.downloaded, false)
        try await s.store.unfollow(showId: s.show)
        let after = try await s.store.search("otters"), rows = try await s.store.number("SELECT COUNT(*) FROM chunks")
        XCTAssertEqual(after, [])
        XCTAssertEqual(rows, 0)
        let stale = try await s.store.current(XCTUnwrap(old.first))
        XCTAssertNil(stale)
    }

    func testAPassageIsOutOfDateWhenItsTextChanges() async throws {
        let s = try await setup()
        try await s.store.indexNotes()
        let hits = try await s.store.search("otters")
        let hit = try XCTUnwrap(hits.first { $0.episode.id == s.ids[0] })
        let before = try await s.store.current(hit)
        XCTAssertEqual(before?.id, s.ids[0])
        try await s.store.saveTranscript([piece(3, "Otters again.")], episodeId: s.ids[0], link: link)
        let after = try await s.store.current(hit)
        XCTAssertNil(after)
    }

    func testPassageNumbersAreNeverUsedAgain() async throws {
        let s = try await setup()
        try await s.store.indexNotes()
        let highest = try await s.store.number("SELECT MAX(id) FROM chunks")
        try await s.store.unfollow(showId: s.show, removing: s.files)
        try await s.store.execute("INSERT INTO shows(id,title,feed_url,added_at) VALUES(50,'B','b',1)")
        try await s.store.execute("INSERT INTO episodes(id,show_id,guid,title,pub_ts,audio_url,description,audio_key) VALUES(50,50,'g','T',1,'u','Otters','k')")
        try await s.store.indexNotes()
        let next = try await s.store.number("SELECT MIN(id) FROM chunks")
        XCTAssertGreaterThan(next, highest)
    }

    // MARK: - Searching

    func testPagesGiveTheSameOrderAsOneRead() async throws {
        let s = try await setup()
        try await s.store.saveTranscript((0..<23).map { piece(Double($0), $0 % 3 == 0 ? "ferry number \($0)" : "ferry ferry harbour \($0)") }, episodeId: s.ids[0], link: link)
        try await s.store.indexNotes()
        let whole = try await s.store.search("harbour ferry")
        XCTAssertEqual(whole.count, 5)
        for size in [1, 2, 23, 24] {
            let paged = try await s.store.search("harbour ferry", pageSize: size)
            XCTAssertEqual(paged, whole, "page of \(size)")
        }
    }

    func testTheExcerptShowsTheMatch() {
        let far = Array(repeating: "word", count: 200).joined(separator: " ") + "\nThe Ferry, leaves " + Array(repeating: "tail", count: 200).joined(separator: " ")
        let cut = excerpt(far, for: "ferry")
        XCTAssertTrue(cut.contains("word The Ferry, leaves tail"), cut)
        XCTAssertTrue(cut.hasPrefix("…") && cut.hasSuffix("…"))
        XCTAssertLessThanOrEqual(cut.count, 282)
        XCTAssertEqual(excerpt("A short\nferry note.", for: "ferry"), "A short ferry note.")
        XCTAssertLessThanOrEqual(excerpt(String(repeating: "川", count: 900), for: "ferry").count, 282)
    }

    // MARK: - The screen's model

    func testTheScreenSaysWhyThereIsNothing() async throws {
        let s = try await setup()
        let search = Search(store: s.store)
        XCTAssertEqual(search.state, .idle)
        try await s.store.indexNotes()
        await search.refresh()
        XCTAssertEqual(search.searchableEpisodes, 2)
        await search.run("zebra")
        XCTAssertEqual(search.state, .nothing)
        await search.run("the of")
        XCTAssertEqual(search.state, .noWords)
        await search.run("  ")
        XCTAssertEqual(search.state, .idle)
        await search.run("otters")
        guard case .results(let hits) = search.state else { return XCTFail("no results") }
        XCTAssertEqual(hits.count, 2)
    }

    func testResultsDisappearWithTheirEpisode() async throws {
        let s = try await setup()
        let search = Search(store: s.store)
        try await s.store.indexNotes()
        await search.run("otters")
        guard case .results(let hits) = search.state, let old = hits.first(where: { $0.episode.id == s.ids[0] }) else { return XCTFail("no results") }
        try await s.store.saveTranscript([piece(3, "Something else.")], episodeId: s.ids[0], link: link)
        let episode = await search.current(old)
        XCTAssertNil(episode)
        guard case .results(let left) = search.state else { return XCTFail("the other result is gone") }
        XCTAssertEqual(left.map(\.episode.id), [s.ids[1]])
        try await s.store.unfollow(showId: s.show, removing: s.files)
        await search.refresh()
        XCTAssertEqual(search.state, .idle)
        XCTAssertEqual(search.searchableEpisodes, 0)
    }

    func testOnlyTheLastQuestionIsAnswered() async throws {
        let s = try await setup()
        let search = Search(store: s.store)
        try await s.store.indexNotes()
        async let first: Void = search.run("otters")
        async let second: Void = search.run("zebra")
        _ = await (first, second)
        // Whichever started last wins, and nothing is left searching.
        XCTAssertNotEqual(search.state, .searching)
        await search.run("zebra")
        XCTAssertEqual(search.state, .nothing)
    }

    // MARK: - Upgrade

    func testAVersion2LibraryIsUpgradedAndItsDownloadsBecomeSearchable() async throws {
        let s = try await setup()
        try await s.store.execute("DROP TABLE IF EXISTS chunks")
        try await s.store.execute("ALTER TABLE episodes DROP COLUMN summary_model")
        try await s.store.execute("PRAGMA user_version=2")
        let upgraded = try LibraryStore(path: s.path)
        let version = try await upgraded.number("PRAGMA user_version")
        XCTAssertEqual(version, 4)
        let added = try await upgraded.indexNotes()
        XCTAssertEqual(added, 2)
    }
}

extension LibraryStore {
    /// Deletes a show's audio first, as the app does.
    func unfollow(showId: Int64, removing files: MediaFiles) throws {
        for episode in try episodes(showId: showId) { try removeDownload(episode.id, files: files) }
        try unfollow(showId: showId)
    }
}
