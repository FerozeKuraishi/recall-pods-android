import Foundation
import XCTest
@testable import RecallLibrary

final class LibrarySnapshotTests: XCTestCase {
    private struct AddressCase: Decodable { let address: String, check: String }

    static func contract() throws -> [String: Any] {
        var root = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { root.deleteLastPathComponent() }
        let data = try Data(contentsOf: root.appendingPathComponent("contracts/v1/library.json"))
        return try XCTUnwrap(JSONSerialization.jsonObject(with: data) as? [String: Any])
    }

    /// The contract's document, with everything in the wrong order.
    private let snapshot = LibrarySnapshot(
        settings: .init(wifiOnly: false, cleanupEnabled: true, playedAfterDays: 7, deletePlayed: true, deleteOutsideLatest: false,
                        downloadedBeforeDays: nil, deleteUnfinished: false),
        shows: [
            .init(feed: "https://feeds.example/b", title: "Empty show", keepLatest: 3, autoDelete: true, episodes: []),
            .init(feed: "https://feeds.example/a", title: "Älvar & \"floods\"", keepLatest: -1, autoDelete: false, episodes: [
                .init(guid: "é-2", title: "Accents sort last", positionMs: 0, played: false, playedAtMs: nil, kept: false,
                      autoDownloadBlocked: false, summary: "Written before models were saved.", summaryModel: nil),
                .init(guid: "a-1", title: "Played", positionMs: 0, played: true, playedAtMs: 1_798_480_000_000, kept: false,
                      autoDownloadBlocked: true, summary: "Two lines\nand a 🦦.", summaryModel: "river-small"),
                .init(guid: "Z-last-in-capitals", title: "Capitals sort before small letters", positionMs: 9_007_199_254_740_993,
                      played: false, playedAtMs: nil, kept: true, autoDownloadBlocked: false, summary: nil, summaryModel: nil),
            ]),
        ])

    func testTheFileIsTheSharedDocument() throws {
        let made = try XCTUnwrap(JSONSerialization.jsonObject(with: snapshot.json()) as? NSDictionary)
        let expected = try XCTUnwrap(Self.contract()["document"] as? NSDictionary)
        XCTAssertEqual(made, expected) // also compares the order of shows and episodes, and every null
    }

    func testTheSameLibraryGivesTheSameReadableBytes() throws {
        var other = snapshot
        other.shows.reverse()
        XCTAssertEqual(try snapshot.json(), try other.json())
        let text = String(decoding: try snapshot.json(), as: UTF8.self)
        XCTAssertTrue(text.contains("https://feeds.example/a"), "Slashes must stay readable")
        XCTAssertTrue(text.contains("\n"), "It must have lines")
    }

    func testAddressesThatMayBePrivateAreFound() throws {
        let data = try JSONSerialization.data(withJSONObject: XCTUnwrap(Self.contract()["addresses"]))
        let cases = try JSONDecoder().decode([AddressCase].self, from: data)
        XCTAssertGreaterThan(cases.count, 10)
        for one in cases { XCTAssertEqual(ExportCheck.of(one.address).rawValue, one.check, one.address) }
    }
}
