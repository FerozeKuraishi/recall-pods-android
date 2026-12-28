import Foundation

public enum ReportReason: String, CaseIterable, Sendable {
    case offensive = "OFFENSIVE", harmful = "HARMFUL", sexual = "SEXUAL", inaccurate = "INACCURATE", other = "OTHER"

    public var label: String {
        switch self {
        case .offensive: return "Offensive or hateful"
        case .harmful: return "Dangerous or harmful"
        case .sexual: return "Sexual content"
        case .inaccurate: return "Wrong or misleading"
        case .other: return "Something else"
        }
    }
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
        self.note = PromptBudget.takeUnits(note.trimmingCharacters(in: .whitespacesAndNewlines), 1000)
        self.output = PromptBudget.takeUnits(output, 4000)
        self.model = model
        self.appVersion = appVersion
    }

    var fields: [String: String] {
        [
            "kind": kind.rawValue,
            "reason": reason.rawValue,
            "note": note,
            "output": output,
            "model": model,
            "appVersion": appVersion,
        ]
    }

    public var subject: String {
        "Recall Pods AI report (\(kind.rawValue) - \(reason.label))"
    }

    /// What the listener reviews, and exactly what is emailed, shared or copied.
    public var body: String {
        let start = "Type: \(kind.rawValue)\nReason: \(reason.label) (\(reason.rawValue))\nModel: \(model)\nApp version: \(appVersion)\n"
        return start + (note.isEmpty ? "" : "\nNote:\n\(note)\n") + "\nAI response:\n\(output)"
    }

    /// Opens a draft in the listener's email app. Nil when the address isn't one.
    public func mailto(_ address: String) -> URL? {
        let parts = address.trimmingCharacters(in: .whitespaces).components(separatedBy: "@")
        guard parts.count == 2, !parts.contains("") else { return nil }
        let to = parts.map(Self.encoded).joined(separator: "@")
        // Email drafts end lines with CR LF. Text that has those already must not get two.
        let text = Self.encoded(body).replacingOccurrences(of: "%0D%0A", with: "%0A").replacingOccurrences(of: "%0A", with: "%0D%0A")
        return URL(string: "mailto:\(to)?subject=\(Self.encoded(subject))&body=\(text)")
    }

    /// Only these characters stay as they are, so nothing in the text can end or change a part of the link.
    private static let plain = CharacterSet(charactersIn: "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-._~")

    private static func encoded(_ text: String) -> String { text.addingPercentEncoding(withAllowedCharacters: plain) ?? "" }
}
