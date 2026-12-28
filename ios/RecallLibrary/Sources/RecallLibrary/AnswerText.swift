import Foundation

/// Prompt sizes, estimated on the safe side. Android's `PromptBudget.kt` must count the same.
enum PromptBudget {
    /// What the server adds around a prompt.
    static let formatTokens = 48
    /// The smallest passage worth sending.
    static let minPieceTokens = 48

    /// Room kept free for the reply.
    static func replyTokens(_ contextTokens: Int) -> Int {
        contextTokens <= 1536 ? 320 : 512
    }

    static func estimateTokens(_ text: String) -> Int {
        var thirds = 0
        for scalar in text.unicodeScalars {
            let v = scalar.value
            if v < 0x80 {
                thirds += 1
            } else if v < 0x800 {
                thirds += 3
            } else {
                thirds += 6
            }
        }
        return (thirds + 2) / 3
    }

    /// The longest start of `text` whose estimate is at most `limit`.
    static func takeTokens(_ text: String, _ limit: Int) -> String {
        if limit <= 0 { return "" }
        let limitThirds = limit * 3
        var thirds = 0
        var count = 0
        for scalar in text.unicodeScalars {
            let v = scalar.value
            let cost: Int = v < 0x80 ? 1 : (v < 0x800 ? 3 : 6)
            if thirds + cost > limitThirds { break }
            thirds += cost
            count += 1
        }
        return String(text.unicodeScalars.prefix(count))
    }

    /// The longest start of `text` with at most `limit` UTF-16 units. Never cuts an emoji in half.
    static func takeUnits(_ text: String, _ limit: Int) -> String {
        if limit <= 0 { return "" }
        var units = 0
        var count = 0
        for scalar in text.unicodeScalars {
            let u = scalar.utf16.count
            if units + u > limit { break }
            units += u
            count += 1
        }
        return String(text.unicodeScalars.prefix(count))
    }
}

/// What the server is asked, and what the listener sees of its reply (IOS-ADR-014).
/// Android must pass the same cases in `contracts/v1/answer.json`.
enum AnswerText {
    struct Passage: Equatable, Sendable { var title: String, text: String }
    struct Plan: Equatable, Sendable { var question: String, passages: [Passage] }

    static let system = "You answer questions about a person's podcast episodes using ONLY the numbered excerpts provided. " +
        "If they do not contain the answer, say you could not find it. Do not invent facts. " +
        "Answer in at most 4 short sentences and cite excerpt numbers like [1] after the claims they support."

    private static let maxSourceTitleTokens = 30

    private static func header(_ number: Int, _ title: String) -> String {
        "[\(number)] (\(PromptBudget.takeTokens(title, maxSourceTitleTokens)))\n"
    }

    private static func excerptCharsForContext(_ contextTokens: Int) -> Int {
        if contextTokens <= 2048 { return 450 }
        if contextTokens <= 4096 { return 700 }
        return 900
    }

    private static func buildPrompt(_ question: String, _ titledExcerpts: [(title: String, text: String)]) -> String {
        var result = "Question: \(question)\n\nExcerpts:\n"
        for (i, pair) in titledExcerpts.enumerated() {
            if i > 0 { result += "\n\n" }
            result += header(i + 1, pair.title) + pair.text
        }
        return result
    }

    /// Fits the question and as many passages as the context allows, best first.
    static func plan(question: String, passages: [Passage], contextTokens: Int) -> Plan {
        let q = PromptBudget.takeTokens(question.trimmingCharacters(in: .whitespacesAndNewlines), contextTokens / 5)
        if passages.isEmpty { return Plan(question: q, passages: []) }
        let available = contextTokens - PromptBudget.replyTokens(contextTokens) - PromptBudget.formatTokens
            - PromptBudget.estimateTokens(system) - PromptBudget.estimateTokens(buildPrompt(q, []))
        let maxChars = excerptCharsForContext(contextTokens)
        for k in stride(from: passages.count, through: 1, by: -1) {
            var headers = 0
            for i in 0..<k {
                headers += PromptBudget.estimateTokens(header(i + 1, passages[i].title))
            }
            headers += PromptBudget.estimateTokens("\n\n") * (k - 1)
            let each = (available - headers) / k
            if each >= PromptBudget.minPieceTokens || k == 1 {
                let taken = passages.prefix(k).map { p -> Passage in
                    Passage(title: p.title, text: PromptBudget.takeTokens(PromptBudget.takeUnits(p.text, maxChars), max(each, 0)))
                }
                return Plan(question: q, passages: Array(taken))
            }
        }
        return Plan(question: q, passages: [])
    }

    /// Passage 0 gets number 1, like the sources on the screen.
    static func prompt(_ plan: Plan) -> String {
        buildPrompt(plan.question, plan.passages.map { (title: $0.title, text: $0.text) })
    }

    private static let reThinkingClosed = try! NSRegularExpression(pattern: "(?is)<think>.*?```", options: [])
    private static let reThoughtClosed = try! NSRegularExpression(pattern: "(?is)<thought>.*?</thought>", options: [])
    private static let reThinkingOpen = try! NSRegularExpression(pattern: "(?is)^.*?```", options: [])
    private static let reThoughtOpen = try! NSRegularExpression(pattern: "(?is)^.*?</thought>", options: [])

    private static func replaceFirst(_ text: String, pattern: NSRegularExpression, replacement: String = "") -> String {
        let range = NSRange(text.startIndex..<text.endIndex, in: text)
        guard let match = pattern.firstMatch(in: text, options: [], range: range) else { return text }
        return String(text.prefix(match.range.lowerBound)) + replacement + String(text[Range(match.range, in: text)!].upperBound...)
    }

    private static func replaceAll(_ text: String, pattern: NSRegularExpression, replacement: String = "") -> String {
        let range = NSRange(text.startIndex..<text.endIndex, in: text)
        return pattern.stringByReplacingMatches(in: text, options: [], range: range, withTemplate: replacement)
    }

    private static func indexOf(_ text: String, _ needle: String) -> String.Index? {
        text.range(of: needle, options: .caseInsensitive)?.lowerBound
    }

    /// Removes the model's thinking. Safe on a reply that is still growing.
    static func clean(_ raw: String) -> String {
        var s = raw
        s = replaceFirst(s, pattern: reThinkingClosed)
        s = replaceFirst(s, pattern: reThoughtClosed)
        s = replaceFirst(s, pattern: reThinkingOpen)
        s = replaceFirst(s, pattern: reThoughtOpen)
        let openThinking = indexOf(s, "```")
        let openThought = indexOf(s, "<thought>")
        var openIdx: String.Index?
        if let a = openThinking, let b = openThought {
            openIdx = a < b ? a : b
        } else {
            openIdx = openThinking ?? openThought
        }
        let visible: String
        if let idx = openIdx {
            visible = String(s[..<idx])
        } else {
            visible = s
        }
        return visible.trimmingCharacters(in: .whitespacesAndNewlines)
    }
}
