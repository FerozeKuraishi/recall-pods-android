import Foundation

/// Prompt sizes, estimated on the safe side. Android's `PromptBudget.kt` must count the same.
enum PromptBudget {
    /// What the server adds around a prompt.
    static let formatTokens = 48
    /// The smallest passage worth sending.
    static let minPieceTokens = 48

    /// Room kept free for the reply.
    static func replyTokens(_ contextTokens: Int) -> Int { 0 }

    static func estimateTokens(_ text: String) -> Int { 0 }

    /// The longest start of `text` whose estimate is at most `limit`.
    static func takeTokens(_ text: String, _ limit: Int) -> String { "" }

    /// The longest start of `text` with at most `limit` UTF-16 units. Never cuts an emoji in half.
    static func takeUnits(_ text: String, _ limit: Int) -> String { "" }
}

/// What the server is asked, and what the listener sees of its reply (IOS-ADR-014).
/// Android must pass the same cases in `contracts/v1/answer.json`.
enum AnswerText {
    struct Passage: Equatable, Sendable { var title: String, text: String }
    struct Plan: Equatable, Sendable { var question: String, passages: [Passage] }

    static let system = ""

    /// Fits the question and as many passages as the context allows, best first.
    static func plan(question: String, passages: [Passage], contextTokens: Int) -> Plan { Plan(question: "", passages: []) }

    /// Passage 0 gets number 1, like the sources on the screen.
    static func prompt(_ plan: Plan) -> String { "" }

    /// Removes the model's thinking. Safe on a reply that is still growing.
    static func clean(_ raw: String) -> String { "" }
}
