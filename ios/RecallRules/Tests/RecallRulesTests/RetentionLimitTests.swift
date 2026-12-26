import XCTest
@testable import RecallRules

/// Swift stops the app on integer overflow, where Kotlin wraps. These calls must return normally.
final class RetentionLimitTests: XCTestCase {
    private let old = EpisodeState(id: 1, pubTs: 1, downloaded: true, played: false, playedAt: nil, kept: false, downloadedAt: 0)

    func testNoAgeLimitDoesNotCrashOrDelete() {
        let plan = Retention.plan(
            episodes: [old], keepLatest: Retention.allEpisodes, autoDelete: true, graceMs: 0, now: 8_640_000_000)
        XCTAssertEqual(plan, RetentionPlan(download: [], delete: []))
    }

    func testAHugeAgeLimitDoesNotCrashOrDelete() {
        let plan = Retention.plan(
            episodes: [old], keepLatest: Retention.allEpisodes, autoDelete: true, graceMs: 0, now: 8_640_000_000,
            downloadedBeforeDays: .max)
        XCTAssertEqual(plan, RetentionPlan(download: [], delete: []))
    }
}
