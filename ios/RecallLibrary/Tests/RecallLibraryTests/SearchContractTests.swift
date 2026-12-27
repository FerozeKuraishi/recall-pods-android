import Foundation
import XCTest
@testable import RecallLibrary

final class SearchContractTests: XCTestCase {
    private struct File<Case: Decodable>: Decodable { let rule: String, version: Int, cases: [Case] }
    private struct Piece: Decodable { let startS: Double, text: String }
    private struct TextCase: Decodable { let id: String, raw: String, target: Int, expected: [Piece] }
    private struct RankCase: Decodable { let id: String, query: String, texts: [String], limit: Int, expected: [Int] }

    private func cases<Case: Decodable>(_ name: String, rule: String) throws -> [Case] {
        var root = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { root.deleteLastPathComponent() }
        let file = try JSONDecoder().decode(File<Case>.self, from: Data(contentsOf: root.appendingPathComponent("contracts/v1/\(name).json")))
        XCTAssertEqual(file.rule, rule)
        XCTAssertEqual(file.version, 1)
        XCTAssertFalse(file.cases.isEmpty)
        return file.cases
    }

    func testSwiftCutsEverySharedTranscript() throws {
        for one: TextCase in try cases("transcript", rule: "chunkTranscript") {
            let pieces = Transcripts.chunk(Transcripts.parse(one.raw), target: one.target)
            XCTAssertEqual(pieces, one.expected.map { Transcripts.Segment(startS: $0.startS, text: $0.text) }, one.id)
        }
    }

    func testSwiftRanksEverySharedQuestion() throws {
        for one: RankCase in try cases("search", rule: "rankText") {
            XCTAssertEqual(Bm25.rank(query: one.query, texts: one.texts, limit: one.limit), one.expected, one.id)
        }
    }

    /// Android can cut an emoji in half here. Swift must not.
    func testAnEmojiIsNeverCutInHalf() {
        let long = "abc🌊🌊🌊🌊" // 3 + 4 × 2 units
        let pieces = Transcripts.chunk([.init(startS: 0, text: long)], target: 4).map(\.text)
        XCTAssertEqual(pieces, ["abc", "🌊🌊", "🌊🌊"])
        XCTAssertEqual(Transcripts.chunk([.init(startS: 0, text: "🌊🌊")], target: 1).map(\.text).joined(), "🌊🌊", "a tiny target must still end")
    }

    func testPlainAndOtherTextAreCountedAlike() {
        for text in ["The River's edge, 42 otters; a B xy", "RIVER river RiVeR 'tis podcasts", "", "x", "--", "the of and", "river"] {
            // An accented word at the end switches to the slow way and adds the word "caf".
            XCTAssertEqual(Bm25.tokens(text + " café"), Bm25.tokens(text) + ["caf"], text)
            for query in ["river", "otters 42", "river's 'tis"] {
                var fast = Bm25.Scorer(query: query), slow = Bm25.Scorer(query: query)
                fast.add(id: 1, text + " caf"); fast.add(id: 2, "river otters")
                slow.add(id: 1, text + " café"); slow.add(id: 2, "river otters")
                XCTAssertEqual(fast.top(5), slow.top(5), "\(text) | \(query)")
            }
        }
    }

    func testScoringManyTextsIsQuick() {
        let text = String(repeating: "The boat leaves the old harbour before noon and returns with the tide. ", count: 17)
        var scorer = Bm25.Scorer(query: "which harbour has the ferry")
        let started = Date()
        for id in 0..<5_000 { scorer.add(id: Int64(id), id == 4_000 ? text + "ferry" : text) }
        XCTAssertEqual(scorer.top(1), [4_000])
        XCTAssertLessThan(Date().timeIntervalSince(started), 10) // debug build, shared computer
    }
}
