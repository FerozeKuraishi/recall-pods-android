import Foundation
import XCTest
@testable import RecallLibrary

final class SummaryContractTests: XCTestCase {
    private struct Piece: Decodable { let t: String, n: Int? }
    private struct File: Decodable { let rule: String, version: Int, system: String, cases: [Case], joins: [Join] }
    private struct Case: Decodable { let id: String, title: [Piece], contextTokens: Int, text: [Piece], prompts: [[Piece]] }
    private struct Join: Decodable { let id: String, contextTokens: Int, parts: [[Piece]], expected: [Piece] }

    private func file() throws -> File {
        var root = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { root.deleteLastPathComponent() }
        let file = try JSONDecoder().decode(File.self, from: Data(contentsOf: root.appendingPathComponent("contracts/v1/summary.json")))
        XCTAssertEqual(file.rule, "summaryText")
        XCTAssertEqual(file.version, 1)
        return file
    }

    private func text(_ pieces: [Piece]) -> String { pieces.map { String(repeating: $0.t, count: $0.n ?? 1) }.joined() }

    /// Compared as bytes: "==" would treat an accent written in two ways as the same.
    private func assertSame(_ found: [String], _ expected: [String], _ id: String) {
        XCTAssertEqual(found.map(\.utf8.count), expected.map(\.utf8.count), "\(id): lengths")
        XCTAssertTrue(found.map { Array($0.utf8) } == expected.map { Array($0.utf8) }, "\(id): text")
    }

    func testSwiftWritesEverySharedPrompt() throws {
        let file = try file()
        XCTAssertEqual(SummaryText.system, file.system)
        XCTAssertFalse(file.cases.isEmpty)
        for one in file.cases {
            let title = text(one.title), parts = SummaryText.parts(text(one.text), title: title, contextTokens: one.contextTokens)
            assertSame(parts.map { SummaryText.prompt(title: title, part: $0, isWhole: parts.count == 1) }, one.prompts.map(text), one.id)
        }
    }

    func testSwiftJoinsEverySharedSummary() throws {
        let joins = try file().joins
        XCTAssertFalse(joins.isEmpty)
        for one in joins { assertSame([SummaryText.joinPrompt(one.parts.map(text), contextTokens: one.contextTokens)], [text(one.expected)], one.id) }
    }

    func testPiecesAlwaysMoveOnAndJoinBack() {
        for (units, tokens) in [(1, 1), (0, 0), (3, 1), (2, 100), (100, 2)] {
            let whole = "a😀\r\ne\u{301}水b"
            let pieces = SummaryText.split(whole, maxUnits: units, maxTokens: tokens)
            XCTAssertEqual(Array(pieces.joined().utf8), Array(whole.utf8), "\(units), \(tokens)")
            XCTAssertFalse(pieces.contains(""), "\(units), \(tokens)")
        }
        XCTAssertEqual(SummaryText.split("", maxUnits: 5, maxTokens: 5), [])
    }

    /// Copying the rest of the text for every piece would take minutes here.
    func testAVeryLongTextIsCutQuickly() {
        let start = Date()
        XCTAssertEqual(SummaryText.split(String(repeating: "水", count: 1_000_000), maxUnits: 100, maxTokens: 100).count, 20_000)
        XCTAssertLessThan(Date().timeIntervalSince(start), 20)
    }
}
