import Foundation
import XCTest
@testable import RecallLibrary

final class AnswerReportTests: XCTestCase {
    private struct Piece: Decodable { let t: String, n: Int? }
    private struct File: Decodable { let rule: String, version: Int, reasons: [Reason], cases: [Case] }
    private struct Reason: Decodable { let id: String, label: String }
    private struct Case: Decodable { let id: String, kind: String, reason: String, note: [Piece], output: [Piece], model: String, appVersion: String, expected: Expected }
    private struct Expected: Decodable { let note: [Piece], output: [Piece], subject: String, body: [Piece] }

    private func file() throws -> File {
        var root = URL(fileURLWithPath: #filePath)
        for _ in 0..<5 { root.deleteLastPathComponent() }
        let file = try JSONDecoder().decode(File.self, from: Data(contentsOf: root.appendingPathComponent("contracts/v1/report.json")))
        XCTAssertEqual(file.rule, "answerReport")
        XCTAssertEqual(file.version, 1)
        return file
    }

    private func text(_ pieces: [Piece]) -> String { pieces.map { String(repeating: $0.t, count: $0.n ?? 1) }.joined() }

    private func report(note: String = "", output: String = "Text", model: String = "river") -> AnswerReport {
        AnswerReport(kind: .answer, reason: .other, note: note, output: output, model: model, appVersion: "1")
    }

    func testSwiftOffersTheSharedReasons() throws {
        let reasons = try file().reasons
        XCTAssertEqual(ReportReason.allCases.map(\.rawValue), reasons.map(\.id))
        XCTAssertEqual(ReportReason.allCases.map(\.label), reasons.map(\.label))
    }

    func testSwiftWritesEverySharedReport() throws {
        let cases = try file().cases
        XCTAssertFalse(cases.isEmpty)
        for one in cases {
            let made = AnswerReport(kind: try XCTUnwrap(.init(rawValue: one.kind)), reason: try XCTUnwrap(.init(rawValue: one.reason)),
                                    note: text(one.note), output: text(one.output), model: one.model, appVersion: one.appVersion)
            XCTAssertEqual(made.fields, ["kind": one.kind, "reason": one.reason, "note": text(one.expected.note), "output": text(one.expected.output),
                                         "model": one.model, "appVersion": one.appVersion], one.id)
            XCTAssertEqual(made.subject, one.expected.subject, one.id)
            XCTAssertEqual(Array(made.body.utf8), Array(text(one.expected.body).utf8), one.id)
        }
    }

    func testAnEmojiIsNeverCutInHalf() {
        let made = report(note: "n" + String(repeating: "😀", count: 500), output: "n" + String(repeating: "😀", count: 2000))
        XCTAssertEqual(made.note, "n" + String(repeating: "😀", count: 499))
        XCTAssertEqual(made.output, "n" + String(repeating: "😀", count: 1999))
    }

    func testTheEmailDraftHoldsExactlyTheReviewedText() throws {
        let made = report(note: "50% & more?\ncc=x@y.example#1", output: "a+b = \"c\"\n水 😀 e\u{301}")
        let link = try XCTUnwrap(made.mailto(" help@pods.example "))
        XCTAssertTrue(link.absoluteString.hasPrefix("mailto:help@pods.example?subject=Recall%20Pods%20AI%20report%20%28answer%20-%20Something%20else%29&body=Type%3A%20answer%0D%0A"), link.absoluteString)
        let query = try XCTUnwrap(link.absoluteString.split(separator: "?", maxSplits: 1).last)
        let values = query.split(separator: "&").map { $0.split(separator: "=", maxSplits: 1).map(String.init) }
        XCTAssertEqual(values.map(\.first), ["subject", "body"], "the note must not add a field")
        XCTAssertEqual(values[0].last?.removingPercentEncoding, made.subject)
        XCTAssertEqual(values[1].last?.removingPercentEncoding.map { Array($0.utf8) }, Array(made.body.replacingOccurrences(of: "\n", with: "\r\n").utf8))
    }

    func testEveryKindOfLineEndBecomesOneInTheDraft() throws {
        let link = try XCTUnwrap(report(output: "a\r\nb\nc").mailto("help@pods.example"))
        XCTAssertTrue(link.absoluteString.hasSuffix("AI%20response%3A%0D%0Aa%0D%0Ab%0D%0Ac"), link.absoluteString)
    }

    func testWithoutARealAddressThereIsNoDraft() {
        for address in ["", " ", "help", "@pods.example", "help@", "a@b@c.example"] { XCTAssertNil(report().mailto(address), address) }
        XCTAssertEqual(report().mailto("a?cc=b@c.example")?.absoluteString.hasPrefix("mailto:a%3Fcc%3Db@c.example?subject="), true)
    }
}
