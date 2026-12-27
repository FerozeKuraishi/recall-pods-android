import Foundation
import XCTest
@testable import RecallLibrary
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

final class FeedAddressTests: XCTestCase {
    func testPastedLinksBecomeHttps() throws {
        for (pasted, expected) in [
            ("https://feeds.example/show?id=7", "https://feeds.example/show?id=7"),
            ("  http://feeds.example/show \n", "https://feeds.example/show"),
            ("http://feeds.example:80/show", "https://feeds.example/show"),
            ("https://feeds.example:8443/show", "https://feeds.example:8443/show"),
            ("feed://feeds.example/show", "https://feeds.example/show"),
            ("feed:https://feeds.example/show", "https://feeds.example/show"),
            ("feeds.example/show", "https://feeds.example/show"),
            ("HTTPS://Feeds.Example/Show#top", "https://feeds.example/Show"),
        ] {
            XCTAssertEqual(try? FeedAddress(pasted).text, expected, pasted)
        }
    }

    func testOtherTextIsRefused() {
        for pasted in ["", "   ", "river journal", "journal", "ftp://feeds.example/show", "file:///etc/hosts", "https://", "javascript:alert(1)", "https://feeds.example/a b"] {
            XCTAssertThrowsError(try FeedAddress(pasted), pasted) { XCTAssertEqual($0 as? FeedError, .badAddress, pasted) }
        }
        for pasted in ["https://me:secret@feeds.example/show", "me@feeds.example/show"] {
            XCTAssertThrowsError(try FeedAddress(pasted), pasted) { XCTAssertEqual($0 as? FeedError, .hasPassword, pasted) }
        }
    }

    func testRedirectsStayOnHttpsAndStopAfterFive() {
        let good = URL(string: "https://other.example/feed")
        XCTAssertTrue(FeedAddress.allowsRedirect(to: good, hop: 1))
        XCTAssertTrue(FeedAddress.allowsRedirect(to: good, hop: 5))
        XCTAssertFalse(FeedAddress.allowsRedirect(to: good, hop: 6))
        XCTAssertFalse(FeedAddress.allowsRedirect(to: URL(string: "http://other.example/feed"), hop: 1))
        XCTAssertFalse(FeedAddress.allowsRedirect(to: URL(string: "https://me:secret@other.example/feed"), hop: 1))
        XCTAssertFalse(FeedAddress.allowsRedirect(to: nil, hop: 1))
    }
}

final class FeedDownloaderTests: XCTestCase {
    private func downloader(_ maxBytes: Int = 1000) -> FeedDownloader {
        FeedDownloader(maxBytes: maxBytes) {
            let configuration = URLSessionConfiguration.ephemeral
            configuration.protocolClasses = [FakeServer.self]
            return configuration
        }
    }

    private func result(_ path: String, maxBytes: Int = 1000) async -> Result<ParsedFeed, FeedError> {
        do { return .success(try await downloader(maxBytes).read(FeedAddress("https://feeds.example/\(path)"))) }
        catch let error as FeedError { return .failure(error) }
        catch { XCTFail("unexpected \(type(of: error))"); return .failure(.unreachable) }
    }

    func testReadsAFeedAndSaysWhichAppIsAsking() async {
        let feed = await result("agent")
        XCTAssertEqual(feed, .success(ParsedFeed(title: "RecallPods/0.1 (personal podcast app) cookies: none")))
    }

    func testFailuresAreShortCodes() async {
        for (path, expected) in [("404", FeedError.status(404)), ("503", .status(503)), ("page", .notAFeed), ("offline", .unreachable)] {
            let got = await result(path)
            XCTAssertEqual(got, .failure(expected), path)
        }
    }

    func testOversizedFeedsAreStoppedWhetherOrNotTheySayTheirSize() async {
        for path in ["declared-2000", "stream-2000"] {
            let refused = await result(path)
            XCTAssertEqual(refused, .failure(.tooLarge), path)
            let allowed = await result(path, maxBytes: 3000)
            XCTAssertEqual(allowed, .success(ParsedFeed(title: "Long")), path)
        }
    }

    func testCancellingStopsAFetchThatNeverAnswers() async throws {
        let (downloader, address) = (downloader(), try FeedAddress("https://feeds.example/hang"))
        let task = Task { try await downloader.read(address) }
        try await Task.sleep(nanoseconds: 100_000_000)
        task.cancel()
        do {
            _ = try await task.value
            XCTFail("expected cancellation")
        } catch { XCTAssertTrue(error is CancellationError, "\(type(of: error))") }
    }

    #if canImport(Darwin) // Linux doesn't pass a stubbed redirect to the delegate
    func testARedirectToHttpIsRefused() async {
        let feed = await result("downgrade")
        XCTAssertEqual(feed, .failure(.redirectRefused))
    }
    #endif
}

/// Answers from the address alone, so tests share no state and nothing leaves the computer.
private final class FakeServer: URLProtocol {
    override class func canInit(with request: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }
    override func stopLoading() {}

    override func startLoading() {
        guard let url = request.url else { return }
        let path = url.lastPathComponent
        func answer(_ status: Int, _ body: String, headers: [String: String] = [:], pieces: Int = 1) {
            guard let response = HTTPURLResponse(url: url, statusCode: status, httpVersion: "HTTP/1.1", headerFields: headers) else { return }
            client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
            let data = Data(body.utf8), size = max(1, data.count / pieces)
            for start in stride(from: 0, to: data.count, by: size) {
                client?.urlProtocol(self, didLoad: data.subdata(in: start..<min(start + size, data.count)))
            }
            client?.urlProtocolDidFinishLoading(self)
        }
        func feed(_ title: String) -> String { "<rss><channel><title>\(title)</title></channel></rss>" }
        let long = feed("Long") + String(repeating: " ", count: 2000)
        switch path {
        case "agent":
            let agent = request.value(forHTTPHeaderField: "User-Agent") ?? "none", cookies = request.value(forHTTPHeaderField: "Cookie") ?? "none"
            answer(200, feed("\(agent) cookies: \(cookies)"))
        case "404": answer(404, feed("Never read"))
        case "503": answer(503, "")
        case "page": answer(200, "<html><body>hello</body></html>")
        case "offline": client?.urlProtocol(self, didFailWithError: URLError(.notConnectedToInternet))
        case "declared-2000": answer(200, long, headers: ["Content-Length": "\(long.utf8.count)"])
        case "stream-2000": answer(200, long, pieces: 10)
        case "downgrade":
            guard let target = URL(string: "http://feeds.example/agent"),
                  let response = HTTPURLResponse(url: url, statusCode: 302, httpVersion: "HTTP/1.1", headerFields: ["Location": target.absoluteString])
            else { return }
            client?.urlProtocol(self, wasRedirectedTo: URLRequest(url: target), redirectResponse: response)
        default: break // "hang" never answers
        }
    }
}
