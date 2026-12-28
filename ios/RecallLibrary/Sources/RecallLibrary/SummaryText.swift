import Foundation

/// How an episode's text is cut and what the server is asked (IOS-ADR-015).
/// Android must pass the same cases in `contracts/v1/summary.json`.
enum SummaryText {
    static let system = ""

    /// Consecutive pieces within both limits that join back to exactly `text`. Never cuts an emoji in half.
    static func split(_ text: String, maxUnits: Int, maxTokens: Int) -> [String] { [] }

    /// At most six parts of the text, spread from beginning to end.
    static func parts(_ text: String, title: String, contextTokens: Int) -> [String] { [] }

    /// The question for one part, or for the whole text when it fits in one.
    static func prompt(title: String, part: String, isWhole: Bool) -> String { "" }

    /// The question that makes one summary out of the parts' summaries. Each gets an equal share of the room.
    static func joinPrompt(_ parts: [String], contextTokens: Int) -> String { "" }
}
