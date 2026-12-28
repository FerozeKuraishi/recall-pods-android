import Foundation
import XCTest
@testable import RecallLibrary

/// Says what the test tells it to, and remembers what it was sent.
final class FakeAnswers: AnswerServing, @unchecked Sendable {
    struct Sent: Equatable, Sendable { var access: ServerAccess, model: String, prompt: String }
    private let lock = NSLock()
    private var sentSoFar: [Sent] = []
    private var checks: [ServerAccess] = []
    private var open: [AsyncThrowingStream<String, any Error>.Continuation] = []
    private var ended = 0
    var modelResult: Result<[String], any Error> = .success(["river", "lake"])

    var sent: [Sent] { lock.withLock { sentSoFar } }
    var checked: [ServerAccess] { lock.withLock { checks } }
    /// Answers whose reader has gone away or finished.
    var endedCount: Int { lock.withLock { ended } }

    func models(_ access: ServerAccess) async throws -> [String] {
        lock.withLock { checks.append(access) }
        return try modelResult.get()
    }
    func answer(_ access: ServerAccess, model: String, system: String, prompt: String) -> AsyncThrowingStream<String, any Error> {
        AsyncThrowingStream { continuation in
            continuation.onTermination = { [weak self] _ in self?.lock.withLock { self?.ended += 1 } }
            lock.withLock {
                sentSoFar.append(Sent(access: access, model: model, prompt: prompt))
                open.append(continuation)
            }
        }
    }
    func say(_ text: String, to number: Int = 0) { _ = lock.withLock { open[number] }.yield(text) }
    func finish(_ number: Int = 0, _ error: (any Error)? = nil) { lock.withLock { open[number] }.finish(throwing: error) }
}

final class FakeSecrets: SecretStoring, @unchecked Sendable {
    private let lock = NSLock()
    private var keys: [String: String] = [:]
    var fails = false
    var all: [String: String] { lock.withLock { keys } }
    init(_ keys: [String: String] = [:]) { self.keys = keys }
    private func check() throws { if fails { throw CocoaError(.fileWriteUnknown) } }
    func key(for origin: String) throws -> String? { try check(); return lock.withLock { keys[origin] } }
    func save(_ key: String, for origin: String) throws { try check(); lock.withLock { keys = [origin: key] } }
    func deleteAll() throws { try check(); lock.withLock { keys = [:] } }
}

@MainActor
final class AnswersTests: XCTestCase {
    private struct Setup {
        let store: LibraryStore, server: FakeAnswers, secrets: FakeSecrets, connection: AnswerConnection, answers: Answers, search: Search, show: Int64, ids: [Int64]
    }

    /// Two downloaded episodes with notes. AI is off.
    private func setup(secrets: FakeSecrets = FakeSecrets()) async throws -> Setup {
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        addTeardownBlock { try? FileManager.default.removeItem(at: folder) }
        let files = try MediaFiles(folder: folder.appendingPathComponent("Audio"))
        let store = try LibraryStore(path: folder.appendingPathComponent("library.db").path)
        let long = String(repeating: "word ", count: 100) + "otters at the end."
        let show = try await store.follow(feedUrl: "https://feeds.example/river", feed: ParsedFeed(title: "Private Show", episodes: [
            ParsedEpisode(guid: "a", title: "Boats", pubTs: 9, audioUrl: "https://a.example/0.mp3", description: "Otters like boats."),
            ParsedEpisode(guid: "b", title: "Banks", pubTs: 8, audioUrl: "https://a.example/1.mp3", description: long),
        ]), now: 1)
        let ids = try await store.episodes(showId: show).map(\.id)
        for id in ids {
            let generation = try await store.queueDownload(id).generation
            try Data(count: 5).write(to: files.partial(generation))
            try await store.promote(generation, bytes: 5, files: files, now: 1)
        }
        try await store.indexNotes()
        let server = FakeAnswers(), connection = AnswerConnection(store: store, server: server, secrets: secrets)
        let answers = Answers(store: store, server: server, connection: connection), search = Search(store: store)
        connection.onChange = { answers.clear() }
        search.onChange = { answers.clear() }
        await connection.load()
        return Setup(store: store, server: server, secrets: secrets, connection: connection, answers: answers, search: search, show: show, ids: ids)
    }

    private func turnOn(_ s: Setup, _ address: String = "https://a.example", key: String = "", model: String = "river") async {
        await s.connection.check(address: address, key: key)
        await s.connection.turnOn(model: model)
    }

    private func hits(_ s: Setup, _ question: String = "otters") async -> [SearchHit] {
        await s.search.run(question)
        guard case .results(let hits) = s.search.state else { XCTFail("Nothing found"); return [] }
        return hits
    }

    private func wait(_ what: String, line: UInt = #line, for condition: () -> Bool) async throws {
        for _ in 0..<500 {
            if condition() { return }
            try await Task.sleep(for: .milliseconds(10))
        }
        XCTFail("Timed out: \(what)", line: line)
    }

    /// Starts an answer and waits until the server has been asked.
    private func begin(_ s: Setup, number: Int = 0) async throws {
        s.answers.write("otters", from: await hits(s))
        try await wait("request \(number)") { s.server.sent.count == number + 1 }
    }

    // MARK: - Connecting

    func testAIIsOffUntilAServerIsTurnedOn() async throws {
        let s = try await setup()
        XCTAssertEqual(s.connection.state, .off)
        s.answers.write("otters", from: await hits(s))
        await s.answers.settle()
        XCTAssertEqual(s.answers.state, .idle)
        await s.connection.check(address: "https://a.example", key: " secret ")
        XCTAssertEqual(s.connection.check, .models(["river", "lake"]))
        XCTAssertEqual(s.connection.state, .off, "looking at a server must not turn it on")
        XCTAssertEqual(s.secrets.all, [:], "the key was saved too early")
        let early = try await s.store.serverChoice()
        XCTAssertNil(early)

        await s.connection.turnOn(model: "river")
        let choice = ServerChoice(address: try ServerAddress("https://a.example"), model: "river", needsKey: true)
        XCTAssertEqual(s.connection.state, .on(choice))
        XCTAssertEqual(s.connection.check, .idle)
        XCTAssertEqual(s.secrets.all, ["https://a.example:443": "secret"])
        let later = AnswerConnection(store: s.store, server: s.server, secrets: s.secrets)
        await later.load()
        XCTAssertEqual(later.state, .on(choice))
        let copies = try await s.store.number("SELECT COUNT(*) FROM settings WHERE value LIKE '%secret%'")
        XCTAssertEqual(copies, 0)
        XCTAssertEqual(s.server.sent, [])

        await s.connection.turnOff()
        XCTAssertEqual(s.connection.state, .off)
        XCTAssertEqual(s.secrets.all, [:])
        let gone = try await s.store.serverChoice()
        XCTAssertNil(gone)
    }

    func testBadInputIsNeverSent() async throws {
        let s = try await setup()
        await s.connection.check(address: "http://a.example", key: "")
        XCTAssertEqual(s.connection.check, .badAddress(.notSecure))
        for key in ["two words", "line\nbreak", "caf\u{E9}"] {
            await s.connection.check(address: "https://a.example", key: key)
            XCTAssertEqual(s.connection.check, .badKey, key)
        }
        await s.connection.turnOn(model: "river")
        XCTAssertEqual(s.connection.state, .off)
        XCTAssertEqual(s.server.checked, [])
    }

    func testOnlyAModelFromTheLastCheckCanBeTurnedOn() async throws {
        let s = try await setup()
        await s.connection.check(address: "https://a.example", key: "")
        await s.connection.turnOn(model: "other")
        XCTAssertEqual(s.connection.state, .off)
        s.connection.dropCheck()
        XCTAssertEqual(s.connection.check, .idle)
        await s.connection.turnOn(model: "river")
        XCTAssertEqual(s.connection.state, .off)
        s.server.modelResult = .failure(AnswerError.refused)
        await s.connection.check(address: "https://a.example", key: "")
        XCTAssertEqual(s.connection.check, .failed(.refused))
    }

    func testANewServerNeverGetsTheOldKey() async throws {
        let s = try await setup()
        await turnOn(s, key: "secret-a")
        await turnOn(s, "https://a.example:8443")
        XCTAssertEqual(s.secrets.all, [:])
        try await begin(s)
        XCTAssertEqual(s.server.sent.map(\.access), [ServerAccess(address: try ServerAddress("https://a.example:8443"))])
        XCTAssertEqual(s.server.checked.map(\.key), ["secret-a", nil])
    }

    func testAMissingKeySendsNothing() async throws {
        let s = try await setup()
        await turnOn(s, key: "secret")
        try s.secrets.deleteAll() // a restored phone
        s.answers.write("otters", from: await hits(s))
        await s.answers.settle()
        XCTAssertEqual(s.answers.state, .failed(.keyMissing))
        XCTAssertEqual(s.server.sent, [])
        await s.connection.load()
        guard case .keyMissing = s.connection.state else { return XCTFail("\(s.connection.state)") }
    }

    func testALeftoverKeyIsDeletedAtLaunch() async throws {
        let s = try await setup(secrets: FakeSecrets(["https://a.example:443": "old"]))
        XCTAssertEqual(s.connection.state, .off)
        XCTAssertEqual(s.secrets.all, [:])
    }

    func testAKeyThatCannotBeSavedTurnsNothingOn() async throws {
        let s = try await setup()
        await s.connection.check(address: "https://a.example", key: "secret")
        s.secrets.fails = true
        await s.connection.turnOn(model: "river")
        XCTAssertEqual(s.connection.check, .notSaved)
        XCTAssertEqual(s.connection.state, .off)
        let choice = try await s.store.serverChoice()
        XCTAssertNil(choice)
    }

    func testDamagedSettingsMeanOff() async throws {
        let s = try await setup()
        await turnOn(s)
        try await s.store.execute("UPDATE settings SET value='http://a.example' WHERE name='ai_address'")
        await s.connection.load()
        XCTAssertEqual(s.connection.state, .off)
    }

    // MARK: - Answering

    func testAnAnswerUsesThePassagesInOrder() async throws {
        let s = try await setup()
        await turnOn(s, key: "secret")
        try await begin(s)
        XCTAssertEqual(s.answers.state, .waiting)
        let found = await hits(s) // the same search again stops the answer
        XCTAssertEqual(s.answers.state, .idle)
        s.answers.write("otters", from: found)
        try await wait("second request") { s.server.sent.count == 2 }
        XCTAssertEqual(s.answers.sources, found)
        let sent = try XCTUnwrap(s.server.sent.last)
        XCTAssertEqual(sent.access.key, "secret")
        XCTAssertEqual(sent.model, "river")
        XCTAssertTrue(sent.prompt.hasPrefix("Question: otters\n\nExcerpts:\n[1] (\(found[0].episode.title))\n"), sent.prompt)
        XCTAssertTrue(sent.prompt.contains("[2] (\(found[1].episode.title))\n"))
        XCTAssertTrue(sent.prompt.contains("Banks. word word"), "the whole passage is sent, not just the words on the screen")
        XCTAssertFalse(sent.prompt.contains("Private Show") || sent.prompt.contains("example"), "a show name or link was sent")

        s.server.say("They like", to: 1)
        try await wait("first words") { s.answers.state == .writing("They like") }
        s.server.say("They like boats [1].", to: 1)
        s.server.finish(1)
        await s.answers.settle()
        XCTAssertEqual(s.answers.state, .done("They like boats [1]."))
        XCTAssertEqual(s.answers.model, "river", "a report must be able to name it")
        s.answers.clear()
        XCTAssertNil(s.answers.model)
    }

    func testFailuresKeepNoHalfAnswer() async throws {
        let s = try await setup()
        await turnOn(s)
        try await begin(s)
        s.server.say("They")
        s.server.finish(0, AnswerError.incomplete)
        await s.answers.settle()
        XCTAssertEqual(s.answers.state, .failed(.incomplete))
        XCTAssertEqual(s.answers.sources, [])
        try await begin(s, number: 1)
        s.server.finish(1)
        await s.answers.settle()
        XCTAssertEqual(s.answers.state, .failed(.empty))
    }

    func testEveryChangeStopsTheAnswer() async throws {
        let s = try await setup()
        await turnOn(s)
        let changes: [(String, Answers.State, () async -> Void)] = [
            ("stop", .stopped, { s.answers.stop() }),
            ("new search", .idle, { await s.search.run("boats") }),
            ("empty search", .idle, { await s.search.run("") }),
            ("another server", .idle, { await self.turnOn(s, "https://b.example") }),
            ("another model", .idle, { await self.turnOn(s, "https://b.example", model: "lake") }),
            ("off", .idle, { await s.connection.turnOff() }),
        ]
        for (number, change) in changes.enumerated() {
            try await begin(s, number: number)
            s.server.say("Half", to: number)
            try await wait(change.0) { s.answers.state == .writing("Half") }
            await change.2()
            XCTAssertEqual(s.answers.state, change.1, change.0)
            XCTAssertEqual(s.answers.sources, [], change.0)
            s.server.say("Half and late", to: number)
            s.server.finish(number)
            await s.answers.settle()
            XCTAssertEqual(s.answers.state, change.1, "late text after: \(change.0)")
            try await wait("the request ends after: \(change.0)") { s.server.endedCount == number + 1 }
        }
        XCTAssertEqual(s.server.sent.map(\.access.address.label), ["a.example", "a.example", "a.example", "a.example", "b.example", "b.example"])
    }

    func testChangedPassagesAreNotSentOrShown() async throws {
        let s = try await setup()
        await turnOn(s)
        let old = await hits(s)
        try await s.store.execute("UPDATE episodes SET text_revision=text_revision+1 WHERE id=\(s.ids[0])")
        s.answers.write("otters", from: old)
        await s.answers.settle()
        XCTAssertEqual(s.answers.state, .failed(.outdated))
        XCTAssertEqual(s.server.sent, [])

        try await begin(s)
        s.server.say("They like boats.")
        try await s.store.execute("UPDATE episodes SET text_revision=text_revision+1 WHERE id=\(s.ids[0])")
        s.server.finish()
        await s.answers.settle()
        XCTAssertEqual(s.answers.state, .failed(.outdated))
    }

    func testAnAnswerGoesWithItsPassages() async throws {
        let s = try await setup()
        await turnOn(s)
        try await begin(s)
        s.server.say("They like boats.")
        s.server.finish()
        await s.answers.settle()
        await s.search.refresh()
        XCTAssertEqual(s.answers.state, .done("They like boats."), "nothing changed")
        try await s.store.execute("UPDATE episodes SET audio_key=NULL")
        try await s.store.unfollow(showId: s.show)
        await s.search.refresh()
        XCTAssertEqual(s.answers.state, .idle)
        XCTAssertEqual(s.answers.sources, [])
    }

    func testStopWithoutAnAnswerChangesNothing() async throws {
        let s = try await setup()
        s.answers.stop()
        XCTAssertEqual(s.answers.state, .idle)
        await turnOn(s)
        try await begin(s)
        s.server.say("Done.")
        s.server.finish()
        await s.answers.settle()
        s.answers.stop() // leaving the app
        XCTAssertEqual(s.answers.state, .done("Done."))
    }

    func testTheSearchedQuestionIsKeptForTheAnswer() async throws {
        let s = try await setup()
        await s.search.run("otters")
        XCTAssertEqual(s.search.question, "otters")
    }
}
