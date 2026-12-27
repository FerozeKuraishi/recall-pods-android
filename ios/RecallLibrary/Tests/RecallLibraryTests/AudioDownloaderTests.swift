import Foundation
import RecallRules
import XCTest
@testable import RecallLibrary
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

final class AudioDownloaderTests: XCTestCase {
    private var folder = URL(fileURLWithPath: "/")

    override func setUpWithError() throws {
        folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
    }

    override func tearDownWithError() throws { try FileManager.default.removeItem(at: folder) }

    private struct Setup {
        let store: LibraryStore, files: MediaFiles, episode: Int64, transfer: Transfer

        /// `allowedChecks` is how many network checks pass before Wi-Fi is lost: one before the request, then one per half. The clock moves a second at each look.
        func run(allowedChecks: Int = .max, then: NetworkDecision = .waitForWifi, maxBytes: Int64 = 1_000_000) async throws -> DownloadOutcome {
            let checks = Counter(), clock = Counter()
            let downloader = AudioDownloader(
                store: store, files: files, decision: { checks.next() <= allowedChecks ? .allowed : then },
                now: { Int64(clock.next()) * 1000 }, maxBytes: maxBytes,
                configuration: {
                    let configuration = URLSessionConfiguration.ephemeral
                    configuration.protocolClasses = [AudioServer.self]
                    return configuration
                })
            return await downloader.run(try await store.queueDownload(episode))
        }

        func partialBytes() -> Int64 { files.size(files.partial(transfer.generation)) ?? 0 }

        func audio() async throws -> Data? {
            let key = MediaFiles.audioKey(episodeId: episode, generation: transfer.generation)
            guard try await store.number("SELECT COUNT(*) FROM episodes WHERE audio_key='\(key)'") == 1, let file = files.audio(key) else { return nil }
            return try Data(contentsOf: file)
        }
    }

    private func setup(_ path: String, name: String = "one", scheme: String = "https") async throws -> Setup {
        let store = try LibraryStore(path: folder.appendingPathComponent("\(name).db").path)
        let files = try MediaFiles(folder: folder.appendingPathComponent(name))
        let feed = ParsedFeed(title: "T", episodes: [ParsedEpisode(guid: "g", title: "E", pubTs: 1, audioUrl: "\(scheme)://audio.example/\(path)")])
        let show = try await store.follow(feedUrl: "https://feeds.example/t", feed: feed, now: 1)
        let saved = try await store.episodes(showId: show)
        let episode = try XCTUnwrap(saved.first).id
        return Setup(store: store, files: files, episode: episode, transfer: try await store.queueDownload(episode))
    }

    func testDownloadsAWholeFile() async throws {
        for (name, path, scheme) in [("sized", "good", "https"), ("unsized", "unsized", "https"), ("http", "good", "http")] {
            let it = try await setup(path, name: name, scheme: scheme)
            let outcome = try await it.run()
            XCTAssertEqual(outcome, .finished, name)
            let audio = try await it.audio()
            XCTAssertEqual(audio, AudioServer.body, name)
            let left = try await it.store.transfers()
            XCTAssertEqual(left, [], name)
        }
    }

    func testNothingIsRequestedWhileTheNetworkDoesNotQualify() async throws {
        // The server would answer 404, which would show up as a failure.
        for (decision, wait) in [(NetworkDecision.waitForWifi, Transfer.Wait.wifi), (.waitForConnection, .connection)] {
            let it = try await setup("404", name: "\(wait)")
            let outcome = try await it.run(allowedChecks: 0, then: decision)
            XCTAssertEqual(outcome, .waiting(wait))
            let saved = try await it.store.transfers().first
            XCTAssertEqual(saved?.phase, .waiting)
            XCTAssertEqual(saved?.wait, wait)
            XCTAssertEqual(saved?.attempts, 0)
        }
    }

    func testLosingWifiStopsTheBytesAndTheRestResumesLater() async throws {
        let it = try await setup("good")
        let outcome = try await it.run(allowedChecks: 2)
        XCTAssertEqual(outcome, .waiting(.wifi))
        let kept = it.partialBytes(), all = Int64(AudioServer.body.count)
        XCTAssertGreaterThan(kept, 0)
        XCTAssertLessThan(kept, all, "bytes kept arriving after Wi-Fi was lost")
        let saved = try await it.store.transfers().first
        XCTAssertEqual(saved, Transfer(episodeId: it.episode, generation: it.transfer.generation, phase: .waiting, bytes: kept,
                                       validator: "\"v1\"", attempts: 0, wait: .wifi))
        let early = try await it.audio()
        XCTAssertNil(early)

        // "good" answers 206 only when asked for exactly the missing part with the right validator.
        let second = try await it.run()
        XCTAssertEqual(second, .finished)
        let audio = try await it.audio()
        XCTAssertEqual(audio, AudioServer.body)
    }

    func testAChangedFileStartsAgain() async throws {
        let it = try await setup("always-200")
        try Data(repeating: 9, count: 5000).write(to: it.files.partial(it.transfer.generation))
        try await it.store.recordProgress(it.transfer.generation, bytes: 5000, validator: "\"old\"")
        let outcome = try await it.run()
        XCTAssertEqual(outcome, .finished)
        let audio = try await it.audio()
        XCTAssertEqual(audio, AudioServer.body, "old bytes must not be mixed with new ones")
    }

    func testAPartFromTheWrongPlaceIsRefused() async throws {
        let it = try await setup("wrong-range")
        try Data(repeating: 9, count: 5000).write(to: it.files.partial(it.transfer.generation))
        try await it.store.recordProgress(it.transfer.generation, bytes: 5000, validator: "\"v1\"")
        let outcome = try await it.run()
        XCTAssertEqual(outcome, .failed(.badReply))
        let saved = try await it.store.transfers().first
        XCTAssertEqual(saved?.bytes, 0, "the next try must start from the beginning")
        XCTAssertNil(saved?.validator)
    }

    func testAWeakValidatorIsNotUsedToResume() async throws {
        let it = try await setup("weak")
        _ = try await it.run(allowedChecks: 2)
        let saved = try await it.store.transfers().first
        XCTAssertEqual(saved?.phase, .waiting)
        XCTAssertNil(saved?.validator)
        XCTAssertEqual(saved?.bytes, 0)
    }

    func testFailuresAreCountedAndNeverLookDownloaded() async throws {
        for (path, problem) in [("404", DownloadProblem.status(404)), ("503", .status(503)), ("page", .notAudio), ("short", .incomplete),
                                ("offline", .unreachable), ("empty", .incomplete)] {
            let it = try await setup(path, name: path)
            let outcome = try await it.run()
            XCTAssertEqual(outcome, .failed(problem), path)
            let saved = try await it.store.transfers().first
            XCTAssertEqual(saved?.phase, .failed, path)
            XCTAssertEqual(saved?.attempts, 1, path)
            let audio = try await it.audio()
            XCTAssertNil(audio, path)
        }
        for path in ["good", "unsized"] {
            let it = try await setup(path, name: "large-\(path)")
            let outcome = try await it.run(maxBytes: 5000)
            XCTAssertEqual(outcome, .failed(.tooLarge), path)
            XCTAssertLessThanOrEqual(it.partialBytes(), 5000, path)
        }
    }

    func testCancellingStopsWithoutCountingAFailure() async throws {
        let it = try await setup("hang")
        let task = Task { try await it.run() }
        try await Task.sleep(nanoseconds: 200_000_000)
        task.cancel()
        let outcome = try await task.value
        XCTAssertEqual(outcome, .stopped)
        let saved = try await it.store.transfers().first
        XCTAssertEqual(saved?.attempts, 0)
        XCTAssertNotEqual(saved?.phase, .failed)
    }

    func testARemovedDownloadLeavesNoFile() async throws {
        let it = try await setup("good")
        let downloader = AudioDownloader(store: it.store, files: it.files, decision: { .allowed }, now: { 0 }, maxBytes: 1_000_000, configuration: {
            let configuration = URLSessionConfiguration.ephemeral
            configuration.protocolClasses = [AudioServer.self]
            return configuration
        })
        try await it.store.cancelDownload(it.episode)
        let outcome = await downloader.run(it.transfer)
        XCTAssertEqual(outcome, .stopped)
        XCTAssertEqual(try it.files.names(), [])
    }
}

/// Counts from 1. Shared between the test and the downloader's closures.
private final class Counter: @unchecked Sendable {
    private let lock = NSLock()
    private var count = 0
    func next() -> Int { lock.withLock { count += 1; return count } }
}

/// Answers from the address alone, so nothing leaves the computer.
private final class AudioServer: URLProtocol {
    static let body = Data((0..<10_000).map { UInt8($0 % 251) })

    override class func canInit(with request: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }
    override func stopLoading() {}

    override func startLoading() {
        guard let url = request.url else { return }
        func answer(_ status: Int, _ body: Data, _ headers: [String: String]) {
            guard let response = HTTPURLResponse(url: url, statusCode: status, httpVersion: "HTTP/1.1", headerFields: headers) else { return }
            client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
            // Two halves with a pause. Apple's URLSession joins pieces that arrive close together into one.
            let half = body.count / 2
            if half > 0 {
                client?.urlProtocol(self, didLoad: Data(body.prefix(half)))
                Thread.sleep(forTimeInterval: 0.3)
            }
            if !body.isEmpty { client?.urlProtocol(self, didLoad: Data(body.dropFirst(half))) }
            client?.urlProtocolDidFinishLoading(self)
        }
        let body = Self.body, audio = ["Content-Type": "audio/mpeg"]
        func whole(_ tag: String) { answer(200, body, audio.merging(["ETag": tag, "Content-Length": "\(body.count)"]) { $1 }) }
        switch url.lastPathComponent {
        case "good":
            guard url.scheme == "https" else { return answer(500, Data(), [:]) }
            guard let range = request.value(forHTTPHeaderField: "Range") else { return whole("\"v1\"") }
            guard request.value(forHTTPHeaderField: "If-Range") == "\"v1\"", range.hasPrefix("bytes="), range.hasSuffix("-"),
                  let start = Int(range.dropFirst(6).dropLast()), start > 0, start < body.count else { return answer(400, Data(), [:]) }
            answer(206, body.subdata(in: start..<body.count), audio.merging([
                "ETag": "\"v1\"", "Content-Range": "bytes \(start)-\(body.count - 1)/\(body.count)", "Content-Length": "\(body.count - start)"]) { $1 })
        case "always-200": whole("\"v2\"")
        case "weak": whole("W/\"v1\"")
        case "unsized": answer(200, body, audio)
        case "wrong-range": answer(206, body, audio.merging(["ETag": "\"v1\"", "Content-Range": "bytes 0-9999/10000"]) { $1 })
        case "short": answer(200, body.prefix(3000), audio.merging(["Content-Length": "10000"]) { $1 })
        case "empty": answer(200, Data(), audio)
        case "page": answer(200, Data("<html>Sign in</html>".utf8), ["Content-Type": "text/html; charset=utf-8"])
        case "404": answer(404, Data(), [:])
        case "503": answer(503, Data(), [:])
        case "offline": client?.urlProtocol(self, didFailWithError: URLError(.notConnectedToInternet))
        default: break // "hang" never answers
        }
    }
}
