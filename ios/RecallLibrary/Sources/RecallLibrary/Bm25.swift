import Foundation

/// Keyword ranking for the text on one phone (POD-ADR-003).
/// Android's `Bm25.kt` must give the same order for `contracts/v1/search.json`.
enum Bm25 {
    static func tokens(_ text: String) -> [String] {
        []
    }

    /// Positions of the matching texts, best first.
    static func rank(query: String, texts: [String], limit: Int) -> [Int] {
        var scorer = Scorer(query: query)
        for (position, text) in texts.enumerated() { scorer.add(id: Int64(position), text) }
        return scorer.top(limit).map(Int.init)
    }

    /// Scores texts one at a time, so a large library is never in memory at once.
    struct Scorer: Sendable {
        /// True when the question has no word to look for.
        var isEmpty: Bool { true }

        init(query: String) {}

        mutating func add(id: Int64, _ text: String) {}

        /// IDs of the best matches, best first. Equal scores keep the order they were added in.
        func top(_ limit: Int) -> [Int64] {
            []
        }
    }
}
