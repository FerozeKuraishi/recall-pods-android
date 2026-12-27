import Foundation
import XCTest
@testable import RecallLibrary
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

@MainActor
final class PodcastDirectoryTests: XCTestCase {
    private let river = FoundPodcast(title: "River Journal", author: "Example Radio", feedUrl: "https://feeds.example/river")

    // MARK: - What is sent

    func testNamesAreToldFromLinks() {
        let long = String(repeating: "a", count: 300)
        for (text, expected) in [
            ("", DirectoryRequest.empty), (" \n", .empty),
            ("  river journal ", .name("river journal")), ("Mr.Ballen", .name("Mr.Ballen")), ("24/7", .name("24/7")),
            ("S.H.I.E.L.D.", .name("S.H.I.E.L.D.")), ("news / talk", .name("news / talk")), (long, .name(String(long.prefix(200)))),
            ("https://podcasts.apple.com/us/podcast/river-journal/id123456789?i=1000", .id("123456789")),
            ("podcasts.apple.com/podcast/id42", .id("42")), ("http://itunes.apple.com/podcast/id42", .id("42")),
            ("https://podcasts.apple.com/us/browse", .link), ("https://podcasts.apple.com/podcast/id42x", .link),
            ("https://feeds.example/private?key=secret", .link), ("feeds.example/private/secret", .link), ("feeds.example?key=secret", .link), ("Who?", .name("Who?")), ("FEED:feeds.example", .link),
            ("feed://feeds.example/a b", .link), ("https://apple.example/podcast/id42", .link), ("me:secret@feeds.example", .link),
        ] {
            XCTAssertEqual(DirectoryRequest(text), expected, String(text.prefix(60)))
        }
    }

    func testOnlyTheWordsOrTheNumberAreInTheAddress() {
        let base = "https://itunes.apple.com/"
        XCTAssertEqual(AppleDirectory.url(for: .name("Rock + Roll & caf\u{E9}"))?.absoluteString,
                       base + "search?media=podcast&entity=podcast&limit=8&term=Rock%20%2B%20Roll%20%26%20caf%C3%A9")
        XCTAssertEqual(AppleDirectory.url(for: .id("42"))?.absoluteString, base + "lookup?entity=podcast&id=42")
        XCTAssertNil(AppleDirectory.url(for: .empty))
        XCTAssertNil(AppleDirectory.url(for: .link))
    }

    // MARK: - What comes back

    func testResultsWithoutAUsableFeedAreLeftOut() throws {
        let found = try AppleDirectory.parse(Data("""
            {"resultCount": 7, "results": [
              {"collectionName": "River Journal", "artistName": "Example Radio", "feedUrl": "http://feeds.example/river", "trackCount": 5},
              {"collectionName": "Only in one app", "artistName": "Example Radio"},
              {"collectionName": "Same feed again", "feedUrl": "https://FEEDS.example/river"},
              {"collectionName": "Not a link", "feedUrl": "nothing"},
              {"collectionName": "Has a password", "feedUrl": "https://me:secret@feeds.example/x"},
              {"collectionName": " ", "feedUrl": "https://lake.example/feed"},
              {"feedUrl": null}
            ]}
            """.utf8))
        XCTAssertEqual(found, [river, FoundPodcast(title: "lake.example", author: "", feedUrl: "https://lake.example/feed")])
        XCTAssertEqual(try AppleDirectory.parse(Data(#"{"results": []}"#.utf8)), [])
        for bad in ["", "<html>", "[]", "{}", #"{"results": 3}"#] {
            XCTAssertThrowsError(try AppleDirectory.parse(Data(bad.utf8)), bad) { XCTAssertEqual($0 as? DirectoryError, .unreadable, bad) }
        }
    }

    private func answer(_ term: String) async -> Result<[FoundPodcast], any Error> {
        let directory = AppleDirectory {
            let configuration = URLSessionConfiguration.ephemeral
            configuration.protocolClasses = [FakeApple.self]
            return configuration
        }
        do { return .success(try await directory.find(.name(term))) } catch { return .failure(error) }
    }

    func testTheAnswerIsFetchedOrExplained() async throws {
        let found = await answer("river")
        XCTAssertEqual(try found.get(), [river])
        for (term, expected) in [("403", DirectoryError.busy), ("429", .busy), ("500", .unreachable), ("offline", .unreachable), ("large", .unreachable), ("page", .unreadable)] {
            guard case .failure(let error) = await answer(term) else { XCTFail(term); continue }
            XCTAssertEqual(error as? DirectoryError, expected, term)
        }
    }

    #if canImport(Darwin) // Linux doesn't pass a stubbed redirect to the delegate
    func testTheWordsAreNotPassedOnToAnotherHost() async {
        guard case .failure(let error) = await answer("moved") else { return XCTFail("followed the redirect") }
        XCTAssertEqual(error as? DirectoryError, .unreachable)
    }
    #endif

    // MARK: - The screen's model

    private actor FakeDirectory: PodcastDirectory {
        private(set) var asked: [DirectoryRequest] = []
        private var waiting: [String: CheckedContinuation<Void, Never>] = [:]
        private let found: [FoundPodcast]
        private let error: (any Error)?
        init(_ found: [FoundPodcast] = [], error: (any Error)? = nil) {
            self.found = found
            self.error = error
        }
        func find(_ request: DirectoryRequest) async throws -> [FoundPodcast] {
            asked.append(request)
            if case .name(let name) = request, name.hasPrefix("slow") { await withCheckedContinuation { waiting[name] = $0 } }
            if let error { throw error }
            return found
        }
        func isWaiting(_ name: String) -> Bool { waiting[name] != nil }
        func release(_ name: String) { waiting.removeValue(forKey: name)?.resume() }
    }

    func testLinksAndEmptyTextAreNeverSent() async {
        let directory = FakeDirectory([river]), finder = PodcastFinder(directory: directory)
        await finder.run("https://feeds.example/private?key=secret")
        XCTAssertEqual(finder.state, .isLink)
        await finder.run("  ")
        XCTAssertEqual(finder.state, .idle)
        let asked = await directory.asked
        XCTAssertEqual(asked, [])
    }

    func testEveryOutcomeHasItsOwnState() async {
        let good = PodcastFinder(directory: FakeDirectory([river]))
        XCTAssertTrue(good.isAvailable)
        await good.run("river")
        XCTAssertEqual(good.state, .results([river]))
        for (directory, expected) in [
            (FakeDirectory(), PodcastFinder.State.nothing), (FakeDirectory(error: DirectoryError.busy), .busy),
            (FakeDirectory(error: DirectoryError.unreachable), .failed), (FakeDirectory(error: DirectoryError.unreadable), .failed),
            (FakeDirectory(error: CancellationError()), .idle),
        ] {
            let finder = PodcastFinder(directory: directory)
            await finder.run("river")
            XCTAssertEqual(finder.state, expected)
        }
    }

    func testOnlyTheLastSearchChangesTheScreen() async throws {
        let directory = FakeDirectory([river]), finder = PodcastFinder(directory: directory)
        let slow = Task { await finder.run("slow river") }
        for _ in 0..<500 {
            if await directory.isWaiting("slow river") { break }
            try await Task.sleep(for: .milliseconds(10))
        }
        XCTAssertEqual(finder.state, .searching)
        await finder.run("https://feeds.example/x")
        await directory.release("slow river")
        await slow.value
        XCTAssertEqual(finder.state, .isLink)
    }

    func testFollowingByLinkWorksWithoutADirectory() async {
        let finder = PodcastFinder(directory: nil)
        XCTAssertFalse(finder.isAvailable)
        await finder.run("river")
        XCTAssertEqual(finder.state, .failed)
    }
}

/// Answers from the search words alone. Nothing leaves the computer.
private final class FakeApple: URLProtocol {
    override class func canInit(with request: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }
    override func stopLoading() {}

    override func startLoading() {
        guard let url = request.url, let term = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems?.first(where: { $0.name == "term" })?.value else { return }
        if term == "offline" { client?.urlProtocol(self, didFailWithError: URLError(.notConnectedToInternet)); return }
        if term == "moved", let target = URL(string: "https://other.example/search?term=moved"),
           let response = HTTPURLResponse(url: url, statusCode: 302, httpVersion: "HTTP/1.1", headerFields: ["Location": target.absoluteString]) {
            client?.urlProtocol(self, wasRedirectedTo: URLRequest(url: target), redirectResponse: response)
            return
        }
        guard let response = HTTPURLResponse(url: url, statusCode: Int(term) ?? 200, httpVersion: "HTTP/1.1", headerFields: [:]) else { return }
        client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
        let good = #"{"results": [{"collectionName": "River Journal", "artistName": "Example Radio", "feedUrl": "https://feeds.example/river"}]}"#
        client?.urlProtocol(self, didLoad: Data((term == "page" ? "<html>" : term == "large" ? good + String(repeating: " ", count: 1_100_000) : good).utf8))
        client?.urlProtocolDidFinishLoading(self)
    }
}
