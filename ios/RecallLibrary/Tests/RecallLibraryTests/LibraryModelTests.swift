import Foundation
import RecallRules
import XCTest
@testable import RecallLibrary

@MainActor
final class LibraryModelTests: XCTestCase {

    // MARK: - Fake reader

    private actor FakeReader: FeedReading {
        var answers: [String: Result<ParsedFeed, FeedError>] = [:]
        private(set) var reads: [String] = []

        func set(_ address: String, _ result: Result<ParsedFeed, FeedError>) {
            answers[address] = result
        }

        func read(_ address: FeedAddress) async throws -> ParsedFeed {
            reads.append(address.text)
            guard let answer = answers[address.text] else { throw FeedError.unreachable }
            return try answer.get()
        }
    }

    // MARK: - Helpers

    private func makeModel() throws -> (LibraryModel, LibraryStore, FakeReader) {
        let folder = NSTemporaryDirectory() + "LibraryModelTests-\(UUID().uuidString)"
        try FileManager.default.createDirectory(atPath: folder, withIntermediateDirectories: true)
        addTeardownBlock {
            try? FileManager.default.removeItem(atPath: folder)
        }
        let store = try LibraryStore(path: folder + "/library.db")
        let reader = FakeReader()
        let model = LibraryModel(store: store, reader: reader, now: { 1000 })
        return (model, store, reader)
    }

    private func feed(_ title: String, _ count: Int) -> ParsedFeed {
        ParsedFeed(
            title: title,
            episodes: (0..<count).map { i in
                ParsedEpisode(
                    guid: "g\(i)",
                    title: "Episode \(i)",
                    pubTs: Int64(i),
                    audioUrl: "https://a.example/\(i).mp3"
                )
            }
        )
    }

    // MARK: - Tests

    func testFollowSavesTheShowAndSaysSo() async throws {
        let (model, store, reader) = try makeModel()
        await reader.set("https://feeds.example/river", .success(feed("River Journal", 5)))

        let followed = await model.follow(" http://feeds.example/river ")
        let show = try XCTUnwrap(followed)
        XCTAssertEqual(show.feedUrl, "https://feeds.example/river")
        XCTAssertEqual(show.keepLatest, 3)
        XCTAssertEqual(model.shows.count, 1)

        let titles = model.latest.map(\.title)
        XCTAssertEqual(titles, ["Episode 4", "Episode 3", "Episode 2"])
        XCTAssertEqual(model.message?.text, "Following River Journal.")
        XCTAssertFalse(model.message?.isError ?? true)
        XCTAssertFalse(model.isBusy)

        // A second model on the same store sees the same data after load().
        let model2 = LibraryModel(store: store, reader: reader, now: { 1000 })
        await model2.load()
        XCTAssertEqual(model2.shows, model.shows)
        XCTAssertEqual(model2.latest, model.latest)
    }

    func testFollowingAgainSaysAlreadyFollowing() async throws {
        let (model, _, reader) = try makeModel()
        await reader.set("https://feeds.example/river", .success(feed("River Journal", 5)))

        _ = await model.follow("https://feeds.example/river")
        _ = await model.follow("https://feeds.example/river")

        XCTAssertEqual(model.shows.count, 1)
        XCTAssertEqual(model.message?.text, "You already follow River Journal.")
        let reads = await reader.reads
        XCTAssertEqual(reads, ["https://feeds.example/river"])
    }

    func testFollowErrorsAreExplained() async throws {
        let cases: [(String, FeedError?, String)] = [
            ("river journal", nil, "That isn't a feed link. Paste an address that starts with https://."),
            ("https://me:pw@feeds.example/a", nil, "Links that contain a user name or password aren't supported yet."),
            ("https://feeds.example/river", .status(404), "The feed is no longer at this address (HTTP 404)."),
            ("https://feeds.example/river", .status(403), "The server refused access (HTTP 403)."),
            ("https://feeds.example/river", .status(500), "The server answered with an error (HTTP 500)."),
            ("https://feeds.example/river", .tooLarge, "This feed is too large to load."),
            ("https://feeds.example/river", .redirectRefused, "This link leads to an address that isn't secure, so it wasn't opened."),
            ("https://feeds.example/river", .unreachable, "Could not reach the server over a secure connection. Check your connection and the link."),
            ("https://feeds.example/river", .notAFeed, "This link isn't a podcast feed."),
        ]

        for (pasted, error, expected) in cases {
            let (model, _, reader) = try makeModel()
            if let error {
                await reader.set("https://feeds.example/river", .failure(error))
            }

            let result = await model.follow(pasted)
            XCTAssertNil(result, "Expected nil for input: \(pasted)")
            XCTAssertEqual(model.shows.count, 0)
            XCTAssertEqual(model.message?.text, expected)
            XCTAssertTrue(model.message?.isError ?? false)
        }
    }

    func testRefreshAddsNewEpisodesAndReportsFailures() async throws {
        let (model, _, reader) = try makeModel()
        await reader.set("https://feeds.example/a", .success(feed("A", 2)))
        await reader.set("https://feeds.example/b", .success(feed("B", 1)))

        _ = await model.follow("https://feeds.example/a")
        _ = await model.follow("https://feeds.example/b")

        // Change A to 4 episodes, B to unreachable.
        await reader.set("https://feeds.example/a", .success(feed("A", 4)))
        await reader.set("https://feeds.example/b", .failure(.unreachable))

        await model.refreshAll()

        let showA = try XCTUnwrap(model.shows.first(where: { $0.title == "A" }))
        let episodesA = await model.episodes(of: showA)
        XCTAssertEqual(episodesA.count, 4)

        let showB = try XCTUnwrap(model.shows.first(where: { $0.title == "B" }))
        let episodesB = await model.episodes(of: showB)
        XCTAssertEqual(episodesB.count, 1)

        XCTAssertEqual(model.message?.text, "2 new episodes. 1 show couldn't be checked.")
        XCTAssertTrue(model.message?.isError ?? false)

        // Fix B and refresh again.
        await reader.set("https://feeds.example/b", .success(feed("B", 1)))
        await model.refreshAll()
        XCTAssertEqual(model.message?.text, "No new episodes.")
        XCTAssertFalse(model.message?.isError ?? true)

        // Add one episode to A.
        await reader.set("https://feeds.example/a", .success(feed("A", 5)))
        await model.refreshAll()
        XCTAssertEqual(model.message?.text, "1 new episode.")
    }

    func testRefreshWithNoShowsDoesNothing() async throws {
        let (model, _, reader) = try makeModel()

        await model.refreshAll()

        XCTAssertNil(model.message)
        let reads = await reader.reads
        XCTAssertTrue(reads.isEmpty)
    }

    func testChangingTheCountUpdatesLatest() async throws {
        let (model, _, reader) = try makeModel()
        await reader.set("https://feeds.example/river", .success(feed("River Journal", 5)))

        _ = await model.follow("https://feeds.example/river")

        let show = try XCTUnwrap(model.shows.first)
        await model.setKeepLatest(show, count: 1)
        XCTAssertEqual(model.latest.count, 1)
        XCTAssertEqual(model.latest.first?.title, "Episode 4")
        XCTAssertEqual(model.shows.first?.keepLatest, 1)

        await model.setKeepLatest(show, count: Retention.allEpisodes)
        XCTAssertEqual(model.latest.count, 5)

        let reads = await reader.reads
        XCTAssertEqual(reads.count, 1)
    }

    func testUnfollowRemovesEverything() async throws {
        let (model, _, reader) = try makeModel()
        await reader.set("https://feeds.example/river", .success(feed("River Journal", 5)))

        _ = await model.follow("https://feeds.example/river")
        let show = try XCTUnwrap(model.shows.first)

        let result = await model.unfollow(show)
        XCTAssertTrue(result)
        XCTAssertEqual(model.shows.count, 0)
        XCTAssertEqual(model.latest.count, 0)
        XCTAssertEqual(model.message?.text, "Unfollowed River Journal.")
    }

    func testUnfollowWithADownloadIsRefused() async throws {
        let (model, store, reader) = try makeModel()
        await reader.set("https://feeds.example/river", .success(feed("River Journal", 5)))

        _ = await model.follow("https://feeds.example/river")
        let show = try XCTUnwrap(model.shows.first)

        try await store.execute("UPDATE episodes SET audio_key='x'")

        let result = await model.unfollow(show)
        XCTAssertFalse(result)
        XCTAssertEqual(model.shows.count, 1)
        XCTAssertEqual(model.message?.text, "Remove this show's downloads first.")
        XCTAssertTrue(model.message?.isError ?? false)
    }

    func testCancellingSaysNothing() async throws {
        struct CancelledReader: FeedReading {
            func read(_ address: FeedAddress) async throws -> ParsedFeed { throw CancellationError() }
        }
        let (model, store, reader) = try makeModel()
        await reader.set("https://feeds.example/river", .success(feed("River Journal", 5)))
        await model.follow("https://feeds.example/river")

        let cancelled = LibraryModel(store: store, reader: CancelledReader(), now: { 1000 })
        let show = await cancelled.follow("https://feeds.example/other")
        XCTAssertNil(show)
        XCTAssertNil(cancelled.message)
        await cancelled.refreshAll()
        XCTAssertNil(cancelled.message)
        XCTAssertEqual(cancelled.shows.count, 1, "the saved library still appears")
        XCTAssertFalse(cancelled.isBusy)
    }

    func testAFeedWithoutATitleIsNamedAfterItsSite() async throws {
        let (model, _, reader) = try makeModel()
        await reader.set("https://feeds.example/river", .success(feed("", 1)))
        await model.follow("https://feeds.example/river")
        XCTAssertEqual(model.shows.map(\.title), ["feeds.example"])
        XCTAssertEqual(model.message?.text, "Following feeds.example.")
    }

    func testAnOldErrorDoesNotHideWhatHappenedNext() async throws {
        let (model, _, reader) = try makeModel()
        await reader.set("https://feeds.example/river", .success(feed("River Journal", 5)))
        let followed = await model.follow("https://feeds.example/river")
        let show = try XCTUnwrap(followed)

        model.message = .init(text: "Old error", isError: true)
        await model.setKeepLatest(show, count: 1)
        XCTAssertNil(model.message)

        model.message = .init(text: "Old error", isError: true)
        let gone = await model.unfollow(show)
        XCTAssertTrue(gone)
        XCTAssertEqual(model.message, .init(text: "Unfollowed River Journal."))
    }

    func testEverySavedChangeIsAnnounced() async throws {
        let (model, _, reader) = try makeModel()
        await reader.set("https://feeds.example/river", .success(feed("River Journal", 5)))
        var changes = 0
        model.onChange = { changes += 1 }

        await model.load()
        _ = await model.follow("not a link")
        XCTAssertEqual(changes, 0)
        _ = await model.follow("https://feeds.example/river")
        XCTAssertEqual(changes, 1)
        await model.refreshAll()
        XCTAssertEqual(changes, 2)
        let show = try XCTUnwrap(model.shows.first)
        await model.setKeepLatest(show, count: 1)
        XCTAssertEqual(changes, 3)
        _ = await model.unfollow(show)
        XCTAssertEqual(changes, 4)
    }
}
