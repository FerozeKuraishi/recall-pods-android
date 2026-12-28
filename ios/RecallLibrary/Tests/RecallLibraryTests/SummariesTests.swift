import Foundation
import XCTest
@testable import RecallLibrary

@MainActor
final class SummariesTests: XCTestCase {
    private struct Setup {
        let store: LibraryStore, server: FakeAnswers, secrets: FakeSecrets, connection: AnswerConnection, summaries: Summaries, show: Int64
        /// Boats has notes, Banks has none, Bends gets a long transcript.
        let boats: Int64, banks: Int64, bends: Int64
    }

    /// Nothing is downloaded. The server is on unless `isOn` is false. Every write to a summary is counted.
    private func setup(isOn: Bool = true) async throws -> Setup {
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        addTeardownBlock { try? FileManager.default.removeItem(at: folder) }
        let store = try LibraryStore(path: folder.appendingPathComponent("library.db").path)
        let link = "https://a.example/bends.vtt"
        let show = try await store.follow(feedUrl: "https://feeds.example/river", feed: ParsedFeed(title: "Private Show", episodes: [
            ParsedEpisode(guid: "a", title: "Boats", pubTs: 9, audioUrl: "https://a.example/0.mp3", description: "Otters like boats."),
            ParsedEpisode(guid: "b", title: "Banks", pubTs: 8, audioUrl: "https://a.example/1.mp3", description: " \n"),
            ParsedEpisode(guid: "c", title: "Bends", pubTs: 7, audioUrl: "https://a.example/2.mp3", description: "Notes.", transcriptUrl: link),
        ]), now: 1)
        let ids = try await store.episodes(showId: show).map(\.id)
        // With its line end each piece fills one part exactly, so there are eight.
        let pieces = "abcdefgh".map { Transcripts.Segment(startS: 0, text: String(repeating: $0, count: 7499)) }
        let isSaved = try await store.saveTranscript(pieces, episodeId: ids[2], link: link)
        XCTAssertTrue(isSaved)
        try await store.execute("CREATE TABLE saves(n)")
        try await store.execute("CREATE TRIGGER count_saves AFTER UPDATE OF summary ON episodes BEGIN INSERT INTO saves VALUES(1); END")
        let server = FakeAnswers(), secrets = FakeSecrets(), connection = AnswerConnection(store: store, server: server, secrets: secrets)
        let summaries = Summaries(store: store, server: server, connection: connection)
        connection.onChange = { summaries.clear() }
        await connection.load()
        let s = Setup(store: store, server: server, secrets: secrets, connection: connection, summaries: summaries, show: show,
                      boats: ids[0], banks: ids[1], bends: ids[2])
        if isOn { await turnOn(s) }
        for id in ids { await summaries.load(id) }
        return s
    }

    private func turnOn(_ s: Setup, _ address: String = "https://a.example", key: String = "") async {
        await s.connection.check(address: address, key: key)
        await s.connection.turnOn(model: "river")
    }

    private func wait(_ what: String, line: UInt = #line, for condition: () -> Bool) async throws {
        for _ in 0..<500 {
            if condition() { return }
            try await Task.sleep(for: .milliseconds(10))
        }
        XCTFail("Timed out: \(what)", line: line)
        throw CancellationError() // the next step would read a request that isn't there
    }

    private func begin(_ s: Setup, _ id: Int64, number: Int = 0) async throws {
        s.summaries.write(id)
        try await wait("request \(number)") { s.server.sent.count == number + 1 }
    }

    private func saves(_ s: Setup) async throws -> Int64 { try await s.store.number("SELECT COUNT(*) FROM saves") }

    /// Gives the episode an older summary, without counting it.
    private func saveOld(_ s: Setup, _ id: Int64) async throws {
        try await s.store.execute("UPDATE episodes SET summary='Old.' WHERE id=\(id)")
        try await s.store.execute("DELETE FROM saves")
        await s.summaries.load(id)
    }

    // MARK: - Writing

    func testShowNotesTakeOneRequestAndOneSave() async throws {
        let s = try await setup()
        XCTAssertEqual(s.summaries.pages[s.boats], .init(saved: nil, source: .showNotes))
        try await begin(s, s.boats)
        XCTAssertEqual(s.summaries.state(of: s.boats), .waiting)
        XCTAssertEqual(s.summaries.state(of: s.bends), .idle)
        XCTAssertEqual(s.server.sent.map(\.prompt), ["Summarize this episode \"Boats\":\n\nBoats. Otters like boats."])
        s.server.say("They like")
        try await wait("first words") { s.summaries.state(of: s.boats) == .writing("They like") }
        let early = try await saves(s)
        XCTAssertEqual(early, 0, "half a summary was saved")
        s.server.say("They like boats.")
        s.server.finish()
        await s.summaries.settle()
        XCTAssertEqual(s.summaries.state(of: s.boats), .idle)
        XCTAssertEqual(s.summaries.pages[s.boats], .init(saved: "They like boats.", model: "river", source: .showNotes))
        let saved = try await s.store.summary(s.boats), count = try await saves(s)
        XCTAssertEqual(saved, "They like boats.")
        XCTAssertEqual(count, 1)
    }

    func testALongTranscriptIsReadInPartsAndJoined() async throws {
        let s = try await setup()
        XCTAssertEqual(s.summaries.pages[s.bends], .init(saved: nil, source: .transcript))
        s.summaries.write(s.bends)
        for (number, letter) in "abcefh".enumerated() {
            try await wait("part \(number)") { s.server.sent.count == number + 1 }
            XCTAssertEqual(s.summaries.state(of: s.bends), .reading(number + 1, of: 6))
            XCTAssertEqual(s.server.sent[number].prompt, "Summarize this part of the episode \"Bends\":\n\n" + String(repeating: letter, count: 7499) + "\n")
            s.server.say("About", to: number)
            s.server.say("About \(letter).", to: number)
            s.server.finish(number)
        }
        try await wait("joining") { s.server.sent.count == 7 }
        XCTAssertEqual(s.summaries.state(of: s.bends), .waiting)
        XCTAssertTrue(s.server.sent[6].prompt.hasSuffix("\n\nAbout a.\n\n---\n\nAbout b.\n\n---\n\nAbout c.\n\n---\n\nAbout e.\n\n---\n\nAbout f.\n\n---\n\nAbout h."),
                      s.server.sent[6].prompt)
        XCTAssertFalse(s.server.sent.contains { $0.prompt.contains("Private Show") || $0.prompt.contains("example") }, "a show name or link was sent")
        s.server.say("All of it.", to: 6)
        s.server.finish(6)
        await s.summaries.settle()
        XCTAssertEqual(s.summaries.pages[s.bends]?.saved, "All of it.")
        let count = try await saves(s)
        XCTAssertEqual(count, 1)
        XCTAssertEqual(s.server.sent.count, 7)
    }

    func testANewSummaryReplacesTheOldOne() async throws {
        let s = try await setup()
        try await saveOld(s, s.boats)
        try await begin(s, s.boats)
        XCTAssertEqual(s.summaries.pages[s.boats], .init(saved: "Old.", model: nil, source: .showNotes), "who wrote it is not known")
        s.server.say("New.")
        s.server.finish()
        await s.summaries.settle()
        XCTAssertEqual(s.summaries.pages[s.boats], .init(saved: "New.", model: "river", source: .showNotes))

        await s.connection.check(address: "https://b.example", key: "")
        await s.connection.turnOn(model: "lake")
        await s.summaries.refresh()
        XCTAssertEqual(s.summaries.pages[s.boats]?.model, "river", "another model is selected now, but it didn't write this")
    }

    func testAVersion3LibraryKeepsItsSummaries() async throws {
        let path = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".db").path
        addTeardownBlock { try? FileManager.default.removeItem(atPath: path) }
        var old: LibraryStore? = try LibraryStore(path: path)
        try await old!.follow(feedUrl: "https://feeds.example/river", feed: ParsedFeed(title: "River", episodes: [
            ParsedEpisode(guid: "a", title: "Boats", pubTs: 9, audioUrl: "https://a.example/0.mp3"),
        ]), now: 1)
        try await old!.execute("UPDATE episodes SET summary='Old.'")
        try await old!.execute("ALTER TABLE episodes DROP COLUMN summary_model")
        try await old!.execute("PRAGMA user_version=3")
        old = nil
        let store = try LibraryStore(path: path)
        let version = try await store.number("PRAGMA user_version"), id = try await store.number("SELECT id FROM episodes")
        XCTAssertEqual(version, 4)
        let page = try await store.summaryPage(id)
        XCTAssertEqual(page, .init(saved: "Old.", model: nil, source: .none))
    }

    // MARK: - Nothing to send

    func testOffSendsNothingButShowsWhatWasSaved() async throws {
        let s = try await setup(isOn: false)
        try await saveOld(s, s.boats)
        s.summaries.write(s.boats)
        await s.summaries.settle()
        XCTAssertEqual(s.summaries.state(of: s.boats), .idle)
        XCTAssertEqual(s.server.sent, [])
        XCTAssertEqual(s.summaries.pages[s.boats]?.saved, "Old.")
    }

    func testAMissingKeySendsNothing() async throws {
        let s = try await setup(isOn: false)
        await turnOn(s, key: "secret")
        try s.secrets.deleteAll() // a restored phone
        s.summaries.write(s.boats)
        await s.summaries.settle()
        XCTAssertEqual(s.summaries.state(of: s.boats), .failed(.keyMissing))
        XCTAssertEqual(s.server.sent, [])
    }

    func testAnEpisodeWithoutTextSendsNothing() async throws {
        let s = try await setup()
        XCTAssertEqual(s.summaries.pages[s.banks], .init(saved: nil, source: .none))
        s.summaries.write(s.banks)
        await s.summaries.settle()
        XCTAssertEqual(s.summaries.state(of: s.banks), .failed(.outdated))
        XCTAssertEqual(s.server.sent, [])
    }

    // MARK: - Keeping the old summary

    func testFailuresKeepTheOldSummary() async throws {
        let s = try await setup()
        try await saveOld(s, s.boats)
        try await saveOld(s, s.bends)
        try await begin(s, s.boats)
        s.server.say("Half")
        s.server.finish(0, AnswerError.incomplete)
        await s.summaries.settle()
        XCTAssertEqual(s.summaries.state(of: s.boats), .failed(.incomplete))

        try await begin(s, s.boats, number: 1)
        s.server.say(" \n", to: 1)
        s.server.finish(1)
        await s.summaries.settle()
        XCTAssertEqual(s.summaries.state(of: s.boats), .failed(.empty))

        // A part that fails ends the whole summary.
        try await begin(s, s.bends, number: 2)
        s.server.say("About a.", to: 2)
        s.server.finish(2)
        try await wait("second part") { s.server.sent.count == 4 }
        s.server.finish(3, AnswerError.busy)
        await s.summaries.settle()
        XCTAssertEqual(s.summaries.state(of: s.bends), .failed(.busy))
        XCTAssertEqual(s.summaries.state(of: s.boats), .idle, "a failure belongs to one episode")
        XCTAssertEqual(s.server.sent.count, 4)

        let count = try await saves(s)
        XCTAssertEqual(count, 0)
        XCTAssertEqual([s.boats, s.bends].map { s.summaries.pages[$0]?.saved }, ["Old.", "Old."])
    }

    func testAPhoneThatCannotSaveSaysSo() async throws {
        let s = try await setup()
        try await saveOld(s, s.boats)
        try await s.store.execute("CREATE TRIGGER full BEFORE UPDATE OF summary ON episodes BEGIN SELECT RAISE(ABORT, 'full'); END")
        try await begin(s, s.boats)
        s.server.say("New.")
        s.server.finish()
        await s.summaries.settle()
        XCTAssertEqual(s.summaries.state(of: s.boats), .failed(.notSaved))
        XCTAssertEqual(s.summaries.pages[s.boats]?.saved, "Old.")
    }

    func testEveryChangeStopsTheSummary() async throws {
        let s = try await setup()
        try await saveOld(s, s.bends)
        let changes: [(String, Summaries.State, () async -> Void)] = [
            ("stop", .stopped, { s.summaries.stop() }),
            ("another server", .idle, { await self.turnOn(s, "https://b.example") }),
            ("off", .idle, { await s.connection.turnOff() }),
        ]
        for (number, change) in changes.enumerated() {
            try await begin(s, s.bends, number: number)
            await change.2()
            XCTAssertEqual(s.summaries.state(of: s.bends), change.1, change.0)
            s.server.say("About a, late.", to: number)
            s.server.finish(number)
            await s.summaries.settle()
            XCTAssertEqual(s.summaries.state(of: s.bends), change.1, "late text after: \(change.0)")
            XCTAssertEqual(s.server.sent.count, number + 1, "another part was sent after: \(change.0)")
            try await wait("the request ends after: \(change.0)") { s.server.endedCount == number + 1 }
        }
        XCTAssertEqual(s.server.sent.map(\.access.address.label), ["a.example", "a.example", "b.example"])
        let count = try await saves(s)
        XCTAssertEqual(count, 0)
        XCTAssertEqual(s.summaries.pages[s.bends]?.saved, "Old.")
    }

    func testAnotherEpisodeStopsTheFirst() async throws {
        let s = try await setup()
        try await begin(s, s.bends)
        try await begin(s, s.boats, number: 1)
        XCTAssertEqual(s.summaries.state(of: s.bends), .idle)
        s.server.say("Late.")
        s.server.finish()
        s.server.say("They like boats.", to: 1)
        s.server.finish(1)
        await s.summaries.settle()
        XCTAssertNil(s.summaries.pages[s.bends]?.saved)
        XCTAssertEqual(s.summaries.pages[s.boats]?.saved, "They like boats.")
        XCTAssertEqual(s.server.sent.count, 2)
    }

    func testChangedTextEndsTheSummary() async throws {
        let s = try await setup()
        for (number, id) in [s.bends, s.boats].enumerated() {
            try await saveOld(s, id)
            try await begin(s, id, number: number)
            s.server.say("Late.", to: number)
            try await s.store.execute("UPDATE episodes SET text_revision=text_revision+1 WHERE id=\(id)")
            s.server.finish(number)
            await s.summaries.settle()
            XCTAssertEqual(s.summaries.state(of: id), .failed(.outdated))
            XCTAssertEqual(s.server.sent.count, number + 1, "a part of the old text was sent")
            let count = try await saves(s)
            XCTAssertEqual(count, 0)
        }
    }

    func testASummaryGoesWithItsShow() async throws {
        let s = try await setup()
        try await saveOld(s, s.boats)
        try await begin(s, s.boats)
        s.server.say("Late.")
        try await s.store.unfollow(showId: s.show)
        s.server.finish()
        await s.summaries.settle()
        await s.summaries.refresh()
        XCTAssertEqual(s.summaries.pages, [:])
    }

    func testOnlyTheSameEpisodeGetsTheSummary() async throws {
        let s = try await setup()
        let found = try await s.store.summaryInput(s.boats), input = try XCTUnwrap(found)
        for change in ["guid='z'", "text_revision=5"] {
            try await s.store.execute("UPDATE episodes SET \(change) WHERE id=\(s.boats)")
            let isCurrent = try await s.store.isCurrent(input), isSaved = try await s.store.saveSummary("New.", by: "river", for: input)
            XCTAssertFalse(isCurrent || isSaved, change)
            try await s.store.execute("UPDATE episodes SET guid='a', text_revision=0 WHERE id=\(s.boats)")
        }
        let isSaved = try await s.store.saveSummary("New.", by: "river", for: input)
        XCTAssertTrue(isSaved)
    }

    func testStopWithoutASummaryChangesNothing() async throws {
        let s = try await setup()
        s.summaries.stop() // leaving the app
        XCTAssertEqual(s.summaries.state(of: s.boats), .idle)
    }

    func testATranscriptThatArrivesLaterIsOffered() async throws {
        let s = try await setup()
        try await s.store.execute("UPDATE episodes SET transcript_url='https://a.example/boats.vtt' WHERE id=\(s.boats)")
        _ = try await s.store.saveTranscript([.init(startS: 1, text: "Hello.")], episodeId: s.boats, link: "https://a.example/boats.vtt")
        await s.summaries.refresh()
        XCTAssertEqual(s.summaries.pages[s.boats]?.source, .transcript)
    }
}
