import XCTest
import Foundation
@testable import RecallLibrary

private struct FeedContractFile: Decodable {
    let rule: String
    let version: Int
    let cases: [FeedContractCase]
}

private struct FeedContractCase: Decodable {
    let id: String
    let xml: String
    let rejected: Bool?
    let expected: FeedContractExpected?
}

private struct FeedContractExpected: Decodable {
    let title: String
    let author: String
    let artUrl: String?
    let episodes: [FeedContractEpisode]
}

private struct FeedContractEpisode: Decodable {
    let guid: String
    let title: String
    let pubTs: Int64
    let audioUrl: String
    let durationS: Int
    let description: String
    let artUrl: String?
    let transcriptUrl: String?

    private enum CodingKeys: String, CodingKey {
        case guid, title, pubTs, audioUrl, durationS, description, artUrl, transcriptUrl
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        guid = try c.decode(String.self, forKey: .guid)
        title = try c.decode(String.self, forKey: .title)
        pubTs = try c.decode(Int64.self, forKey: .pubTs)
        audioUrl = try c.decode(String.self, forKey: .audioUrl)
        durationS = try c.decodeIfPresent(Int.self, forKey: .durationS) ?? 0
        description = try c.decodeIfPresent(String.self, forKey: .description) ?? ""
        artUrl = try c.decodeIfPresent(String.self, forKey: .artUrl)
        transcriptUrl = try c.decodeIfPresent(String.self, forKey: .transcriptUrl)
    }
}

final class FeedContractTests: XCTestCase {
    func testSwiftReadsEverySharedFeed() throws {
        let root = URL(fileURLWithPath: #filePath)
            .deletingLastPathComponent()
            .deletingLastPathComponent()
            .deletingLastPathComponent()
            .deletingLastPathComponent()
            .deletingLastPathComponent()
        let url = root.appendingPathComponent("contracts/v1/feed.json")
        let data = try Data(contentsOf: url)
        let contract = try JSONDecoder().decode(FeedContractFile.self, from: data)

        XCTAssertEqual(contract.rule, "parseFeed")
        XCTAssertEqual(contract.version, 1)
        XCTAssertFalse(contract.cases.isEmpty)

        var seenIDs = Set<String>()
        for c in contract.cases {
            XCTAssertTrue(seenIDs.insert(c.id).inserted, "Duplicate case ID: \(c.id)")
        }

        for c in contract.cases {
            if c.rejected == true {
                XCTAssertThrowsError(
                    try FeedParser.parse(Data(c.xml.utf8)),
                    "\(c.id): expected parse to throw"
                )
                continue
            }

            guard let expected = c.expected else {
                XCTFail("\(c.id): rejected is not true but expected is missing")
                continue
            }

            do {
                let result = try FeedParser.parse(Data(c.xml.utf8))
                let expectedFeed = ParsedFeed(
                    title: expected.title,
                    author: expected.author,
                    artUrl: expected.artUrl,
                    episodes: expected.episodes.map { ep in
                        ParsedEpisode(
                            guid: ep.guid,
                            title: ep.title,
                            pubTs: ep.pubTs,
                            audioUrl: ep.audioUrl,
                            durationS: ep.durationS,
                            description: ep.description,
                            artUrl: ep.artUrl,
                            transcriptUrl: ep.transcriptUrl
                        )
                    }
                )
                XCTAssertEqual(result, expectedFeed, "\(c.id)")
            } catch {
                XCTFail("\(c.id): unexpected throw: \(error)")
            }
        }
    }

    func testOddDurationsNeverCrash() throws {
        let oddValues = ["1e30", "nan", "inf", "-5", "99999999999999999999:00:00"]
        for value in oddValues {
            let xml = """
            <rss xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd"><channel><title>T</title><item><enclosure url="https://feeds.example/a.mp3"/><itunes:duration>\(value)</itunes:duration></item></channel></rss>
            """
            let feed = try FeedParser.parse(Data(xml.utf8))
            XCTAssertEqual(feed.episodes.count, 1, "Duration '\(value)': expected 1 episode")
            XCTAssertEqual(feed.episodes.first?.durationS, 0, "Duration '\(value)': expected durationS == 0")
        }
    }

    func testLargeFeedIsQuick() throws {
        var xml = "<rss><channel><title>Big</title>"
        for i in 0..<3000 {
            xml += "<item><title>Ep \(i)</title><guid>g\(i)</guid><enclosure url=\"https://feeds.example/\(i).mp3\"/><pubDate>Tue, 01 Sep 2026 10:00:00 +0000</pubDate></item>"
        }
        xml += "</channel></rss>"

        let start = Date()
        let feed = try FeedParser.parse(Data(xml.utf8))
        let elapsed = Date().timeIntervalSince(start)

        XCTAssertEqual(feed.episodes.count, 3000)
        for ep in feed.episodes {
            XCTAssertEqual(ep.pubTs, 1788256800000)
        }
        XCTAssertLessThan(elapsed, 10.0, "Parsing 3000 items took \(elapsed)s, expected < 10s")
    }
}
