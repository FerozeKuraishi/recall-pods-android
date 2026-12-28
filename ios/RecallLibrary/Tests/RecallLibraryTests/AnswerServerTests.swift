import Foundation
import XCTest
@testable import RecallLibrary
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

final class AnswerServerTests: XCTestCase {
    // MARK: - Addresses

    func testAddressesThatMayBeUsed() throws {
        for (text, base, origin, label) in [
            ("https://Models.example", "https://models.example", "https://models.example:443", "models.example"),
            (" models.example:443/ \n", "https://models.example", "https://models.example:443", "models.example"),
            ("https://models.example:8443/v1/", "https://models.example:8443", "https://models.example:8443", "models.example:8443"),
            ("https://models.example/ollama/", "https://models.example/ollama", "https://models.example:443", "models.example"),
            ("https://models.example/api/v1", "https://models.example/api", "https://models.example:443", "models.example"),
            ("https://192.168.1.20:11434", "https://192.168.1.20:11434", "https://192.168.1.20:11434", "192.168.1.20:11434"),
            ("HTTPS://nas.local", "https://nas.local", "https://nas.local:443", "nas.local"),
            ("https://[fd12::1]:8443", "https://[fd12::1]:8443", "https://[fd12::1]:8443", "[fd12::1]:8443"),
        ] {
            let address = try ServerAddress(text)
            XCTAssertEqual([address.base, address.origin, address.label], [base, origin, label], text)
        }
    }

    func testAddressesThatMayNotBeUsed() {
        for (text, expected) in [
            ("", ServerAddressError.empty), ("  ", .empty), ("http://192.168.1.20:11434", .notSecure), ("HTTP://models.example", .notSecure),
            ("ftp://models.example", .notSecure), ("https://", .invalid), ("https://a b.example", .invalid), ("https://models.example:99999", .invalid),
            ("https://models.example:0", .invalid), ("https://m\u{F6}dels.example", .invalid),
            ("https://me:secret@models.example", .hasPassword), ("https://token@models.example", .hasPassword),
            ("https://models.example/?key=1", .hasExtra), ("https://models.example/#x", .hasExtra),
        ] {
            XCTAssertThrowsError(try ServerAddress(text), text) { XCTAssertEqual($0 as? ServerAddressError, expected, text) }
        }
    }

    // MARK: - Requests

    private func server(_ log: Log) -> AnswerServer {
        AnswerServer(configuration: {
            let configuration = URLSessionConfiguration.ephemeral
            configuration.protocolClasses = [FakeModels.self]
            configuration.httpAdditionalHeaders = ["X-Test-Log": log.id]
            return configuration
        })
    }

    private func access(_ host: String, key: String? = nil) throws -> ServerAccess {
        ServerAccess(address: try ServerAddress("https://\(host).example"), key: key)
    }

    private func ask(_ host: String, key: String? = nil, log: Log = Log()) async throws -> [String] {
        var seen: [String] = []
        for try await text in server(log).answer(try access(host, key: key), model: "m", system: "rules", prompt: "words") { seen.append(text) }
        return seen
    }

    private func assertFails(_ host: String, _ expected: AnswerError, log: Log = Log(), line: UInt = #line) async {
        do {
            let seen = try await ask(host, key: "secret", log: log)
            XCTFail("\(host) gave \(seen)", line: line)
        } catch { XCTAssertEqual(error as? AnswerError, expected, host, line: line) }
    }

    func testAnAnswerGrowsAndEnds() async throws {
        let log = Log()
        let seen = try await ask("stream", key: "secret", log: log)
        XCTAssertEqual(seen.last, "A river 🌊 runs.")
        XCTAssertFalse(seen.contains { $0.contains("think") || $0.contains("Hm") || $0.isEmpty })
        let sent = log.requests
        XCTAssertEqual(sent.map(\.line), ["POST https://stream.example/v1/chat/completions"])
        XCTAssertEqual(sent.first?.authorization, "Bearer secret")
    }

    func testARequestHoldsOnlyWhatWasAgreed() throws {
        let request = try XCTUnwrap(AnswerServer.request(try access("a"), model: "m", system: "rules", prompt: "words"))
        XCTAssertNil(request.value(forHTTPHeaderField: "Authorization"))
        let body = try XCTUnwrap(try JSONSerialization.jsonObject(with: XCTUnwrap(request.httpBody)) as? [String: Any])
        XCTAssertEqual(body.keys.sorted(), ["messages", "model", "stream", "temperature"])
        XCTAssertEqual(body["model"] as? String, "m")
        XCTAssertEqual(body["stream"] as? Bool, true)
        XCTAssertEqual(body["messages"] as? [[String: String]], [["role": "system", "content": "rules"], ["role": "user", "content": "words"]])
    }

    func testAServerThatDoesNotStreamWorksToo() async throws {
        let whole = try await ask("whole"), done = try await ask("doneonly")
        XCTAssertEqual(whole, ["A river."])
        XCTAssertEqual(done.last, "A river.")
    }

    func testOnlyACompleteAnswerCounts() async {
        await assertFails("cutoff", .incomplete) // the connection just ends
        await assertFails("length", .incomplete) // a length limit, followed by [DONE]
        await assertFails("wholelength", .incomplete)
        await assertFails("errorinside", .incomplete)
        await assertFails("silent", .empty)
        await assertFails("onlythinking", .empty)
        await assertFails("page", .unreadable)
        await assertFails("endless", .unreadable)
        await assertFails("offline", .unreachable)
        await assertFails("status401", .refused)
        await assertFails("status403", .refused)
        await assertFails("status404", .notFound)
        await assertFails("status429", .busy)
        await assertFails("status503", .busy)
        await assertFails("status500", .status(500))
    }

    func testARedirectGetsNeitherKeyNorWords() async {
        let log = Log()
        await assertFails("moved", .redirected, log: log)
        await assertFails("movedport", .redirected, log: log)
        do {
            _ = try await server(log).models(try access("moved", key: "secret"))
            XCTFail("Models came from another server")
        } catch { XCTAssertEqual(error as? AnswerError, .redirected) }
        XCTAssertEqual(Set(log.requests.map(\.host)), ["moved.example", "movedport.example"])
        XCTAssertFalse(log.requests.contains { $0.line.contains(":8443") })
    }

    func testStoppingEndsTheRequestWithoutAnAnswer() async throws {
        let stream = server(Log()).answer(try access("hanging"), model: "m", system: "", prompt: "")
        let reader = Task { () -> Bool in
            var isComplete = true
            do { for try await _ in stream {} } catch { isComplete = false }
            return isComplete && !Task.isCancelled
        }
        try await Task.sleep(for: .milliseconds(100))
        reader.cancel()
        let complete = await reader.value
        XCTAssertFalse(complete)
    }

    // MARK: - Models

    func testModelsFromBothKindsOfServer() async throws {
        let log = Log()
        let ollama = try await server(log).models(try access("tags", key: "secret"))
        XCTAssertEqual(ollama, ["river:8b", "lake:4b"])
        let other = try await server(log).models(try access("openai", key: "secret"))
        XCTAssertEqual(other, ["river", "lake"])
        XCTAssertEqual(log.requests.map(\.line), ["GET https://tags.example/api/tags", "GET https://openai.example/api/tags", "GET https://openai.example/v1/models"])
        XCTAssertEqual(Set(log.requests.map(\.authorization)), ["Bearer secret"])
        let none = try await server(log).models(try access("nomodels"))
        XCTAssertEqual(none, [])
    }

    func testModelFailures() async throws {
        for (host, expected) in [("offline", AnswerError.unreachable), ("status401", .refused), ("status404", .notFound), ("page", .unreadable)] {
            do {
                _ = try await server(Log()).models(try access(host))
                XCTFail(host)
            } catch { XCTAssertEqual(error as? AnswerError, expected, host) }
        }
    }
}

/// What the fake servers were sent.
private final class Log: @unchecked Sendable {
    struct Request: Sendable { var line: String, host: String, authorization: String? }
    private static let lock = NSLock()
    nonisolated(unsafe) private static var all: [String: [Request]] = [:]
    let id = UUID().uuidString
    var requests: [Request] { Self.lock.withLock { Self.all[id] ?? [] } }

    static func add(_ request: URLRequest) {
        let id = request.value(forHTTPHeaderField: "X-Test-Log") ?? ""
        let entry = Request(line: "\(request.httpMethod ?? "") \(request.url?.absoluteString ?? "")", host: request.url?.host ?? "",
                            authorization: request.value(forHTTPHeaderField: "Authorization"))
        lock.withLock { all[id, default: []].append(entry) }
    }
}

/// Behaves as the first part of the host name says. Nothing leaves the computer.
private final class FakeModels: URLProtocol {
    override class func canInit(with request: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }
    override func stopLoading() {}

    private static func piece(_ text: String, finish: String? = nil) -> String {
        let reason = finish.map { "\"\($0)\"" } ?? "null"
        return "data: {\"choices\":[{\"delta\":{\"content\":\"\(text)\"},\"finish_reason\":\(reason)}]}\n\n"
    }

    override func startLoading() {
        Log.add(request)
        guard let url = request.url, let host = url.host else { return }
        let name = String(host.prefix { $0 != "." })
        if name == "offline" { client?.urlProtocol(self, didFailWithError: URLError(.cannotConnectToHost)); return }
        if name.hasPrefix("moved") {
            let target = name == "moved" ? "https://other.example\(url.path)" : "https://\(host):8443\(url.path)"
            if let to = URL(string: target), let response = HTTPURLResponse(url: url, statusCode: 307, httpVersion: "HTTP/1.1", headerFields: ["Location": target]) {
                client?.urlProtocol(self, wasRedirectedTo: URLRequest(url: to), redirectResponse: response)
            }
            return
        }
        let stream = "text/event-stream; charset=utf-8", json = "application/json"
        let river = Self.piece("A river.")
        let (type, body): (String, String) = switch name {
        case "stream": (stream, ": hello\r\n\n" + Self.piece("<think>Hm") + Self.piece("</think>") + Self.piece("A river 🌊")
                            + "event: x\ndata:{\"choices\":[]}\n\n" + Self.piece(" runs.", finish: "stop") + "data: [DONE]\n\n" + Self.piece(" Late."))
        case "doneonly": (stream, river + "data: [DONE]\n\n")
        case "cutoff": (stream, river)
        case "length": (stream, river + Self.piece("", finish: "length") + "data: [DONE]\n\n")
        case "errorinside": (stream, river + "data: {\"error\":{\"message\":\"private words\"}}\n\ndata: [DONE]\n\n")
        case "silent": (stream, "data: [DONE]\n\n")
        case "onlythinking": (stream, Self.piece("<think>Hm") + "data: [DONE]\n\n")
        case "endless": (stream, String(repeating: Self.piece(String(repeating: "x", count: 1000)), count: 5000))
        case "whole": (json, "{\"choices\":[{\"message\":{\"content\":\"<think>x</think>A river.\"},\"finish_reason\":\"stop\"}]}")
        case "wholelength": (json, "{\"choices\":[{\"message\":{\"content\":\"A riv\"},\"finish_reason\":\"length\"}]}")
        case "tags": (json, "{\"models\":[{\"name\":\"river:8b\"},{\"name\":\"nomic-embed-text\"},{\"name\":\"lake:4b\"},{\"name\":\"river:8b\"},{\"name\":\"\"}]}")
        case "openai", "nomodels": (json, url.path == "/v1/models" ? "{\"data\":[\(name == "openai" ? "{\"id\":\"river\"},{\"id\":\"bge-small\"},{\"id\":\"lake\"}" : "")]}" : "{}")
        default: ("text/html", "<html>private words</html>")
        }
        let status = name.hasPrefix("status") ? Int(name.dropFirst(6)) ?? 200 : 200
        guard let response = HTTPURLResponse(url: url, statusCode: status, httpVersion: "HTTP/1.1", headerFields: ["Content-Type": type]) else { return }
        client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
        if name == "hanging" { return }
        // Small odd pieces, so that lines and even an emoji arrive in parts.
        let bytes = Data(body.utf8), size = bytes.count > 10_000 ? 50_000 : 7
        for start in stride(from: 0, to: bytes.count, by: size) { client?.urlProtocol(self, didLoad: bytes[start..<min(start + size, bytes.count)]) }
        client?.urlProtocolDidFinishLoading(self)
    }
}
