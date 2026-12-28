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

    private static func maxUnits(_ contextTokens: Int) -> Int {
        if contextTokens <= 2048 { return 450 }
        if contextTokens <= 4096 { return 700 }
        return 900
    }

    /// Passage 0 gets number 1, like the sources on the screen.
    static func prompt(_ plan: Plan) -> String {
        var result = "Question: \(plan.question)\n\nExcerpts:\n"
        for (i, passage) in plan.passages.enumerated() {
            if i > 0 { result += "\n\n" }
            result += header(i + 1, passage.title) + passage.text
        }
        return result
    }

    /// Fits the question and as many passages as the context allows, best first.
    static func plan(question: String, passages: [Passage], contextTokens: Int) -> Plan {
        let q = PromptBudget.takeTokens(question.trimmingCharacters(in: .whitespacesAndNewlines), contextTokens / 5)
        if passages.isEmpty { return Plan(question: q, passages: []) }
        let available = contextTokens - PromptBudget.replyTokens(contextTokens) - PromptBudget.formatTokens
            - PromptBudget.estimateTokens(system) - PromptBudget.estimateTokens(prompt(Plan(question: q, passages: [])))
        let maxChars = maxUnits(contextTokens)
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

    /// Whole blocks first. A closing tag that is left over ends a block whose start the server didn't send.
    private static let blocks = ["think", "thought"].map { regex("<\($0)>.*?</\($0)>") } + ["think", "thought"].map { regex("^.*?</\($0)>") }
    /// A block that hasn't ended yet.
    private static let openBlock = regex("<(think|thought)>.*")

    private static func regex(_ pattern: String) -> NSRegularExpression {
        try! NSRegularExpression(pattern: pattern, options: [.caseInsensitive, .dotMatchesLineSeparators]) // fixed patterns, covered by tests
    }

    /// Removes the model's thinking. Safe on a reply that is still growing.
    static func clean(_ raw: String) -> String {
        (blocks + [openBlock]).reduce(raw) { text, pattern in
            pattern.stringByReplacingMatches(in: text, range: NSRange(text.startIndex..., in: text), withTemplate: "")
        }.trimmingCharacters(in: .whitespacesAndNewlines)
    }
}
