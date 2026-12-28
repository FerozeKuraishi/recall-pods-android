import XCTest
import RecallRules
import RecallLibrary
@testable import RecallPods

final class AppShellTests: XCTestCase {
    func testTabsMatchAndroidInOrder() {
        let titles = AppTab.allCases.map { $0.title }
        XCTAssertEqual(titles, ["Latest", "Shows", "Add", "Ask", "Storage"])
    }

    func testEveryTabHasSymbolAndEmptyText() {
        for tab in AppTab.allCases {
            XCTAssertFalse(tab.symbol.isEmpty, "\(tab) has an empty symbol")
            XCTAssertFalse(tab.emptyTitle.isEmpty, "\(tab) has an empty emptyTitle")
            XCTAssertFalse(tab.emptyMessage.isEmpty, "\(tab) has an empty emptyMessage")
        }
    }

    func testDefaultRulesKeepThreeNewestAndProtectTheLoadedEpisode() {
        let episodes: [EpisodeState] = (1...6).map { i in
            EpisodeState(
                id: Int64(i),
                pubTs: Int64(i),
                downloaded: i <= 3,
                played: false,
                playedAt: nil,
                kept: false
            )
        }
        let plan = LibraryRules.plan(for: episodes, loadedEpisode: 2, now: 8_640_000_000)
        XCTAssertEqual(plan.download, [6, 5, 4])
        XCTAssertEqual(plan.delete, [1, 3])
    }

    func testPlayedEpisodeIsDeletedOnlyAfterADay() {
        let episodes: [EpisodeState] = [
            EpisodeState(id: 1, pubTs: 1, downloaded: true, played: true, playedAt: 8_553_600_000, kept: false),
            EpisodeState(id: 2, pubTs: 2, downloaded: true, played: true, playedAt: 8_553_600_001, kept: false),
        ]
        let plan = LibraryRules.plan(for: episodes, loadedEpisode: nil, now: 8_640_000_000)
        XCTAssertEqual(plan.download, [])
        XCTAssertEqual(plan.delete, [1])
    }

    func testAddTabExplainsFeedLinks() {
        let tab = AppTab.add
        XCTAssertEqual(tab.emptyTitle, "Follow a podcast")
        XCTAssertEqual(tab.emptyMessage, "Paste the address of the show's RSS feed.")
    }

    func testTheKeychainKeepsOneKeyPerServer() throws {
        let keychain = Keychain(service: "test-\(UUID().uuidString)"), other = Keychain(service: "test-other")
        defer { try? keychain.deleteAll() }
        XCTAssertNil(try keychain.key(for: "https://a.example:443"))
        try keychain.deleteAll() // nothing to delete is fine
        try keychain.save("first", for: "https://a.example:443")
        XCTAssertEqual(try keychain.key(for: "https://a.example:443"), "first")
        XCTAssertNil(try keychain.key(for: "https://a.example:8443"))
        XCTAssertNil(try other.key(for: "https://a.example:443"))
        try keychain.save("second", for: "https://b.example:443")
        XCTAssertNil(try keychain.key(for: "https://a.example:443"), "the old server's key is still there")
        try keychain.deleteAll()
        XCTAssertNil(try keychain.key(for: "https://b.example:443"))
    }

    func testTheLocalNetworkQuestionIsExplained() {
        XCTAssertNotNil(Bundle.main.object(forInfoDictionaryKey: "NSLocalNetworkUsageDescription"))
    }
}
