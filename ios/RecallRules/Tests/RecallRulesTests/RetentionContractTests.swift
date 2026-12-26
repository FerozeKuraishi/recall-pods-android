import XCTest
import Foundation
@testable import RecallRules

private struct ContractFile: Decodable {
    let rule: String
    let version: Int
    let cases: [ContractCase]
}

private struct ContractCase: Decodable {
    let id: String
    let now: Int64
    let keepLatest: Int
    let autoDelete: Bool
    let graceMs: Int64
    let deletePlayed: Bool
    let deleteOutsideLatest: Bool
    let protectedIds: [Int64]
    let downloadedBeforeDays: Int?
    let episodes: [ContractEpisode]
    let expected: ContractExpected
}

private struct ContractEpisode: Decodable {
    let id: Int64
    let pubTs: Int64
    let downloaded: Bool
    let played: Bool
    let playedAt: Int64?
    let kept: Bool
    let downloadedAt: Int64?
    let autoDownloadBlocked: Bool

    private enum CodingKeys: String, CodingKey {
        case id, pubTs, downloaded, played, playedAt, kept, downloadedAt, autoDownloadBlocked
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(Int64.self, forKey: .id)
        pubTs = try c.decode(Int64.self, forKey: .pubTs)
        downloaded = try c.decodeIfPresent(Bool.self, forKey: .downloaded) ?? false
        played = try c.decodeIfPresent(Bool.self, forKey: .played) ?? false
        playedAt = try c.decodeIfPresent(Int64.self, forKey: .playedAt)
        kept = try c.decodeIfPresent(Bool.self, forKey: .kept) ?? false
        downloadedAt = try c.decodeIfPresent(Int64.self, forKey: .downloadedAt)
        autoDownloadBlocked = try c.decodeIfPresent(Bool.self, forKey: .autoDownloadBlocked) ?? false
    }
}

private struct ContractExpected: Decodable {
    let download: [Int64]
    let delete: [Int64]
}

final class RetentionContractTests: XCTestCase {
    func testSwiftMatchesEverySharedCase() throws {
        let root = URL(fileURLWithPath: #filePath)
            .deletingLastPathComponent()
            .deletingLastPathComponent()
            .deletingLastPathComponent()
            .deletingLastPathComponent()
            .deletingLastPathComponent()
        let url = root.appendingPathComponent("contracts/v1/retention.json")
        let data = try Data(contentsOf: url)
        let contract = try JSONDecoder().decode(ContractFile.self, from: data)

        XCTAssertEqual(contract.rule, "planRetention")
        XCTAssertEqual(contract.version, 1)
        XCTAssertFalse(contract.cases.isEmpty)

        var seenIDs = Set<String>()
        for c in contract.cases {
            XCTAssertTrue(seenIDs.insert(c.id).inserted, "Duplicate case ID: \(c.id)")
        }

        for c in contract.cases {
            let episodes = c.episodes.map { ep in
                EpisodeState(
                    id: ep.id,
                    pubTs: ep.pubTs,
                    downloaded: ep.downloaded,
                    played: ep.played,
                    playedAt: ep.playedAt,
                    kept: ep.kept,
                    downloadedAt: ep.downloadedAt,
                    autoDownloadBlocked: ep.autoDownloadBlocked
                )
            }
            let plan = Retention.plan(
                episodes: episodes,
                keepLatest: c.keepLatest,
                autoDelete: c.autoDelete,
                graceMs: c.graceMs,
                now: c.now,
                deletePlayed: c.deletePlayed,
                deleteOutsideLatest: c.deleteOutsideLatest,
                downloadedBeforeDays: c.downloadedBeforeDays,
                protectedIds: Set(c.protectedIds)
            )
            XCTAssertEqual(plan.download, c.expected.download, "\(c.id)")
            XCTAssertEqual(plan.delete, c.expected.delete, "\(c.id)")
        }
    }
}
