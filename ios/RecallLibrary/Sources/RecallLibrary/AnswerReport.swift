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
        var result = ""
        result += "Type: \(kind.rawValue)\n"
        result += "Reason: \(reason.label) (\(reason.rawValue))\n"
        result += "Model: \(model)\n"
        result += "App version: \(appVersion)\n"
        if !note.isEmpty {
            result += "\n"
            result += "Note:\n"
            result += note + "\n"
        }
        result += "\n"
        result += "AI response:\n"
        result += output
        return result
    }

    /// Opens a draft in the listener's email app. Nil when the address isn't one.
    public func mailto(_ address: String) -> URL? {
        let trimmed = address.trimmingCharacters(in: .whitespaces)
        let parts = trimmed.components(separatedBy: "@")
        guard parts.count == 2, !parts[0].isEmpty, !parts[1].isEmpty else { return nil }
        let encodedSubject = Self.percentEncode(subject)
        let encodedBody = Self.percentEncode(body.replacingOccurrences(of: "\n", with: "\r\n"))
        var encodedAddress = ""
        for scalar in trimmed.unicodeScalars {
            if scalar == "@" {
                encodedAddress += "@"
            } else if Self.isUnreserved(scalar) {
                encodedAddress.unicodeScalars.append(scalar)
            } else {
                for byte in String(scalar).utf8 {
                    encodedAddress += String(format: "%%%02X", byte)
                }
            }
        }
        return URL(string: "mailto:\(encodedAddress)?subject=\(encodedSubject)&body=\(encodedBody)")
    }

    private static func isUnreserved(_ scalar: Unicode.Scalar) -> Bool {
        let v = scalar.value
        if v >= 0x41 && v <= 0x5A { return true } // A-Z
        if v >= 0x61 && v <= 0x7A { return true } // a-z
        if v >= 0x30 && v <= 0x39 { return true } // 0-9
        if scalar == "-" || scalar == "." || scalar == "_" || scalar == "~" { return true }
        return false
    }

    private static func percentEncode(_ text: String) -> String {
        var result = ""
        for scalar in text.unicodeScalars {
            if isUnreserved(scalar) {
                result.unicodeScalars.append(scalar)
            } else {
                for byte in String(scalar).utf8 {
                    result += String(format: "%%%02X", byte)
                }
            }
        }
        return result
    }
}
