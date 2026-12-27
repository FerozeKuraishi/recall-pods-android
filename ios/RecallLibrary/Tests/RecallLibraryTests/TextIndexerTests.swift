import Foundation
import RecallRules
import XCTest
@testable import RecallLibrary
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

@MainActor
final class TextIndexerTests: XCTestCase {
    private final class FakeReader: TranscriptReading, @unchecked Sendable {
        private let lock = NSLock()
        private var asked = 0
        private var answer: Result<String, any Error> = .success("WEBVTT\n\n00:12.000 --> 00:14.000\nThe ferry leaves.\n")
        private var hangs = false
        var count: Int { lock.withLock { asked } }
        func set(_ new: Result<String, any Error>) { lock.withLock { answer = new } }
        func hang() { lock.withLock { hangs = true } }

        func read(_ address: FeedAddress) async throws -> String {
            let (now, wait) = lock.withLock { asked += 1; return (answer, hangs) }
            if wait { try await Task.sleep(for: .seconds(60)) }
            return try now.get()
        }
    }
    @MainActor private final class Counter { var count = 0 }
    private struct Setup { let store: LibraryStore, reader: FakeReader, gate: NetworkGate, indexer: TextIndexer, changes: Counter }

    /// One downloaded episode with notes and a transcript link.
    private func setup(wifi: Bool = true) async throws -> Setup {
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        addTeardownBlock { try? FileManager.default.removeItem(at: folder) }
        let files = try MediaFiles(folder: folder.appendingPathComponent("Audio"))
        let store = try LibraryStore(path: folder.appendingPathComponent("library.db").path)
        try await store.follow(feedUrl: "https://feeds.example/river", feed: ParsedFeed(title: "River Journal", episodes: [
            ParsedEpisode(guid: "g", title: "Episode", pubTs: 1, audioUrl: "https://a.example/a.mp3", description: "Boats and otters.", transcriptUrl: "https://a.example/a.vtt"),
        ]), now: 1)
        let generation = try await store.queueDownload(1).generation
        try Data(count: 5).write(to: files.partial(generation))
        try await store.promote(generation, bytes: 5, files: files, now: 1)
        let gate = NetworkGate(), reader = FakeReader(), changes = Counter()
        gate.set(facts: facts(wifi: wifi))
        let indexer = TextIndexer(store: store, reader: reader, gate: gate, onChange: { changes.count += 1 })
        return Setup(store: store, reader: reader, gate: gate, indexer: indexer, changes: changes)
    }

    private func facts(wifi: Bool) -> NetworkFacts {
        NetworkFacts(usable: true, wifi: wifi, cellular: !wifi, wired: false, otherTransport: false, expensive: !wifi, constrained: false)
    }

    private func sources(_ s: Setup) async throws -> [TextSource] {
        try await (s.store.search("otters") + s.store.search("ferry")).map(\.source)
    }

    func testATranscriptIsFetchedOnce() async throws {
        let s = try await setup()
        s.indexer.appOpened()
        await s.indexer.settle()
        let found = try await sources(s)
        XCTAssertEqual(found, [.transcript])
        XCTAssertGreaterThan(s.changes.count, 0)
        s.indexer.appOpened()
        s.indexer.update()
        await s.indexer.settle()
        XCTAssertEqual(s.reader.count, 1)
    }

    func testOnMobileDataOnlyTheNotesAreUsedUntilThereIsWifi() async throws {
        let s = try await setup(wifi: false)
        s.indexer.appOpened()
        await s.indexer.settle()
        XCTAssertEqual(s.reader.count, 0)
        let notes = try await sources(s)
        XCTAssertEqual(notes, [.showNotes])
        s.gate.set(facts: facts(wifi: true))
        s.indexer.update()
        await s.indexer.settle()
        let found = try await sources(s)
        XCTAssertEqual(found, [.transcript])
    }

    func testAFailureIsTriedAgainOnlyWhenTheAppOpens() async throws {
        let s = try await setup()
        for bad in [Result<String, any Error>.failure(FeedError.status(404)), .success("  \n"), .success("{\"segments\":[]}"), .success("[ {\"otters\": 1}]"), .success("<!DOCTYPE html><p>otters</p>")] {
            s.reader.set(bad)
            let before = s.reader.count
            s.indexer.appOpened()
            s.indexer.update()
            await s.indexer.settle()
            s.indexer.update()
            await s.indexer.settle()
            XCTAssertEqual(s.reader.count, before + 1)
            let found = try await sources(s)
            XCTAssertEqual(found, [.showNotes])
        }
    }

    func testAPlainTranscriptMayStartWithABracket() async throws {
        let s = try await setup()
        s.reader.set(.success("[Music] The ferry leaves."))
        s.indexer.appOpened()
        await s.indexer.settle()
        let found = try await sources(s)
        XCTAssertEqual(found, [.transcript])
    }

    func testWaitingForTheNetworkIsNotAFailure() async throws {
        let s = try await setup()
        s.reader.set(.failure(NetworkWait()))
        s.indexer.appOpened()
        await s.indexer.settle()
        s.indexer.update()
        await s.indexer.settle()
        XCTAssertEqual(s.reader.count, 2)
    }

    func testLeavingTheAppStopsTheFetch() async throws {
        let s = try await setup()
        s.reader.hang()
        s.indexer.appOpened()
        for _ in 0..<500 where s.reader.count == 0 { try await Task.sleep(for: .milliseconds(10)) }
        XCTAssertEqual(s.reader.count, 1)
        await s.indexer.stop()
        s.indexer.update()
        await s.indexer.settle()
        XCTAssertEqual(s.reader.count, 1, "nothing is fetched while the app is away")
        let found = try await sources(s)
        XCTAssertEqual(found, [.showNotes])
    }

    // MARK: - Fetching

    private func fetch(_ path: String, maxBytes: Int = 1000, gate: NetworkGate? = nil) async -> Result<String, any Error> {
        let open = NetworkGate()
        open.set(facts: facts(wifi: true))
        let downloader = TranscriptDownloader(gate: gate ?? open, maxBytes: maxBytes) {
            let configuration = URLSessionConfiguration.ephemeral
            configuration.protocolClasses = [FakeServer.self]
            return configuration
        }
        do { return .success(try await downloader.read(FeedAddress("https://feeds.example/\(path)"))) } catch { return .failure(error) }
    }

    func testTheDownloaderReadsTextAndRefusesTheRest() async throws {
        let text = await fetch("text")
        XCTAssertEqual(try text.get(), "Café otters")
        for (path, limit, expected) in [("404", 1000, FeedError.status(404)), ("text", 5, .tooLarge)] {
            guard case .failure(let error) = await fetch(path, maxBytes: limit) else { XCTFail(path); continue }
            XCTAssertEqual(error as? FeedError, expected)
        }
    }

    func testTheDownloaderAsksTheNetworkRuleBeforeAndDuringTheTransfer() async throws {
        let closed = NetworkGate()
        closed.set(facts: facts(wifi: false))
        guard case .failure(let before) = await fetch("text", gate: closed) else { return XCTFail("fetched on mobile data") }
        XCTAssertTrue(before is NetworkWait)

        let gate = NetworkGate()
        gate.set(facts: facts(wifi: true))
        FakeServer.gate.set(gate)
        defer { FakeServer.gate.set(nil) }
        guard case .failure(let during) = await fetch("leaves-wifi", gate: gate) else { return XCTFail("went on without Wi-Fi") }
        XCTAssertTrue(during is NetworkWait)
    }
}

private final class GateBox: @unchecked Sendable {
    private let lock = NSLock()
    private var gate: NetworkGate?
    func set(_ new: NetworkGate?) { lock.withLock { gate = new } }
    func leaveWifi() {
        lock.withLock { gate }?.set(facts: NetworkFacts(usable: true, wifi: false, cellular: true, wired: false, otherTransport: false, expensive: true, constrained: false))
    }
}

private final class FakeServer: URLProtocol {
    static let gate = GateBox()
    override class func canInit(with request: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }
    override func stopLoading() {}

    override func startLoading() {
        guard let url = request.url,
              let response = HTTPURLResponse(url: url, statusCode: url.lastPathComponent == "404" ? 404 : 200, httpVersion: "HTTP/1.1", headerFields: [:]) else { return }
        client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
        if url.lastPathComponent == "leaves-wifi" { Self.gate.leaveWifi() }
        client?.urlProtocol(self, didLoad: Data("\u{FEFF}Café otters".utf8))
        client?.urlProtocolDidFinishLoading(self)
    }
}
