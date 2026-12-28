import Foundation

/// How an episode's text is cut and what the server is asked (IOS-ADR-015).
/// Android must pass the same cases in `contracts/v1/summary.json`.
enum SummaryText {
    static let system = "You summarize podcast episodes. Be faithful to the text and do not add facts. " +
        "Write 3 to 5 plain sentences, then a short bullet list of key topics. No preamble."

    private static let maxWindows = 6
    private static let maxTitleTokens = 40

    private static let mergeInstruction = "These are summaries of consecutive parts of one episode. Merge them into one summary " +
        "(3 to 5 sentences, then key topics). Do not mention parts or merging.\n\n"
    private static let mergeSeparator = "\n\n---\n\n"

    /// Consecutive pieces within both limits that join back to exactly `text`. Never cuts an emoji in half.
    static func split(_ text: String, maxUnits: Int, maxTokens: Int) -> [String] {
        if text.isEmpty { return [] }
        var result: [String] = []
        var scalars = Array(text.unicodeScalars)
        var offset = 0
        while offset < scalars.count {
            let remaining = String(String.UnicodeScalarView(scalars[offset...]))
            let piece: String
            if let taken = takePiece(remaining, maxUnits: maxUnits, maxTokens: maxTokens), !taken.isEmpty {
                piece = taken
            } else {
                // Not even one scalar fits within the budget; take one scalar to make progress.
                let count = scalars[offset].utf16.count
                piece = String(String.UnicodeScalarView(scalars[offset..<(offset + count)]))
            }
            result.append(piece)
            offset += Array(piece.unicodeScalars).count
        }
        return result
    }

    private static func takePiece(_ text: String, maxUnits: Int, maxTokens: Int) -> String? {
        let unitLimited = PromptBudget.takeUnits(text, maxUnits)
        let tokenLimited = PromptBudget.takeTokens(unitLimited, maxTokens)
        return tokenLimited.isEmpty ? nil : tokenLimited
    }

    /// The character cap for one window, unchanged for larger models. `windowTokensFor` decides what fits.
    static func windowCharsForContext(_ contextTokens: Int) -> Int {
        (min(max(contextTokens, 1968), 4518) - 768) * 2
    }

    /// Estimated tokens left for transcript text in one window prompt, never below `minPieceTokens`.
    static func windowTokensFor(_ contextTokens: Int, title: String) -> Int {
        max(contextTokens - PromptBudget.replyTokens(contextTokens) - PromptBudget.formatTokens
            - PromptBudget.estimateTokens(system) - PromptBudget.estimateTokens(prompt(title: title, part: "", isWhole: false)),
            PromptBudget.minPieceTokens)
    }

    /// At most six parts of the text, spread from beginning to end.
    static func parts(_ text: String, title: String, contextTokens: Int) -> [String] {
        let pieces = split(text, maxUnits: windowCharsForContext(contextTokens), maxTokens: windowTokensFor(contextTokens, title: title))
        if pieces.count <= maxWindows { return pieces }
        return (0..<maxWindows).map { pieces[$0 * (pieces.count - 1) / (maxWindows - 1)] }
    }

    /// The question for one part, or for the whole text when it fits in one.
    static func prompt(title: String, part: String, isWhole: Bool) -> String {
        let t = PromptBudget.takeTokens(title, maxTitleTokens)
        if isWhole {
            return "Summarize this episode \"\(t)\":\n\n\(part)"
        } else {
            return "Summarize this part of the episode \"\(t)\":\n\n\(part)"
        }
    }

    /// The question that makes one summary out of the parts' summaries. Each gets an equal share of the room.
    static func joinPrompt(_ parts: [String], contextTokens: Int) -> String {
        let available = contextTokens - PromptBudget.replyTokens(contextTokens) - PromptBudget.formatTokens
            - PromptBudget.estimateTokens(system) - PromptBudget.estimateTokens(mergeInstruction)
            - PromptBudget.estimateTokens(mergeSeparator) * max(parts.count - 1, 0)
        let each = max(available / max(parts.count, 1), 0)
        return mergeInstruction + parts.map { PromptBudget.takeTokens($0.trimmingCharacters(in: .whitespacesAndNewlines), each) }.joined(separator: mergeSeparator)
    }
}
