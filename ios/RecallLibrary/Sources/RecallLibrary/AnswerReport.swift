import Foundation

public enum ReportReason: String, CaseIterable, Sendable {
    case offensive = "OFFENSIVE", harmful = "HARMFUL", sexual = "SEXUAL", inaccurate = "INACCURATE", other = "OTHER"

    public var label: String { "" }
}

/// Everything a report of a bad answer or summary contains (IOS-ADR-016). The listener's question is deliberately not part of it.
/// Android must pass the same cases in `contracts/v1/report.json`.
public struct AnswerReport: Equatable, Sendable {
    public enum Kind: String, Sendable { case answer, summary }

    public let kind: Kind
    public let reason: ReportReason
    public let note: String
    public let output: String
    public let model: String
    public let appVersion: String

    /// Cuts the note and the output, so every way of sending gets the same text.
    public init(kind: Kind, reason: ReportReason, note: String, output: String, model: String, appVersion: String) {
        self.kind = kind
        self.reason = reason
        self.note = note
        self.output = output
        self.model = model
        self.appVersion = appVersion
    }

    var fields: [String: String] { [:] }

    public var subject: String { "" }

    /// What the listener reviews, and exactly what is emailed, shared or copied.
    public var body: String { "" }

    /// Opens a draft in the listener's email app. Nil when the address isn't one.
    public func mailto(_ address: String) -> URL? { nil }
}
