import Foundation
import XCTest
@testable import RecallLibrary

final class AnswerContractTests: XCTestCase {
    private struct File: Decodable { let rule: String, version: Int, system: String, cases: [Case], replies: [Reply] }
    private struct Passage: Decodable { let title: String, text: String }
    private struct Case: Decodable { let id: String, question: String, contextTokens: Int, passages: [Passage], expected: String }
    private struct Reply: Decodable { let id: String, raw: String, expected: String }

    private func file() throws -> File {
        var root = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { root.deleteLastPathComponent() }
        let file = try JSONDecoder().decode(File.self, from: Data(contentsOf: root.appendingPathComponent("contracts/v1/answer.json")))
        XCTAssertEqual(file.rule, "answerText")
        XCTAssertEqual(file.version, 1)
        return file
    }

    func testSwiftWritesEverySharedPrompt() throws {
        let file = try file()
        XCTAssertEqual(AnswerText.system, file.system)
        XCTAssertFalse(file.cases.isEmpty)
        for one in file.cases {
            let passages = one.passages.map { AnswerText.Passage(title: $0.title, text: $0.text) }
            let plan = AnswerText.plan(question: one.question, passages: passages, contextTokens: one.contextTokens)
            // Compared as bytes: "==" would treat an accent written in two ways as the same.
            XCTAssertEqual(Array(AnswerText.prompt(plan).utf8), Array(one.expected.utf8), one.id)
        }
    }

    func testSwiftCleansEverySharedReply() throws {
        let replies = try file().replies
        XCTAssertFalse(replies.isEmpty)
        for one in replies { XCTAssertEqual(AnswerText.clean(one.raw), one.expected, one.id) }
    }

    func testEstimatesAndCuts() {
        for (text, tokens) in [("", 0), ("abc", 1), ("abcd", 2), ("你好", 4), ("😀", 2), ("é", 1), ("\r\n\r\n", 2)] {
            XCTAssertEqual(PromptBudget.estimateTokens(text), tokens, text)
        }
        XCTAssertEqual([1536, 1537].map(PromptBudget.replyTokens), [320, 512])
        XCTAssertEqual(PromptBudget.takeTokens("a😀b", 2), "a")
        XCTAssertEqual(PromptBudget.takeTokens("abc", 0), "")
        XCTAssertEqual(PromptBudget.takeTokens("abc", -1), "")
        XCTAssertEqual(PromptBudget.takeUnits("a😀b", 2), "a")
        XCTAssertEqual(PromptBudget.takeUnits("a😀b", 3), "a😀")
        XCTAssertEqual(PromptBudget.takeUnits("ab", -1), "")
    }

    func testWithoutPassagesOnlyTheQuestionIsLeft() {
        let plan = AnswerText.plan(question: " Why? ", passages: [], contextTokens: 8192)
        XCTAssertEqual(plan, .init(question: "Why?", passages: []))
    }
}
