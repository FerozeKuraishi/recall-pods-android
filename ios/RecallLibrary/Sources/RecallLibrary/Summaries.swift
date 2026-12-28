import Observation

/// Writes episode summaries, one at a time, and saves the complete ones (IOS-ADR-015).
@MainActor
@Observable
public final class Summaries {
    public enum State: Equatable, Sendable {
        case idle, waiting, stopped
        case reading(Int, of: Int)
        case writing(String)
        case failed(AnswerError)
    }

    /// What an episode's page shows.
    public struct Page: Equatable, Sendable {
        public var saved: String?
        /// What a new summary would be made from.
        public var source: TextSource
    }

    public private(set) var pages: [Int64: Page] = [:]

    static let contextTokens = Answers.contextTokens

    public init(store: LibraryStore, server: any AnswerServing, connection: AnswerConnection) {}

    public func state(of episodeId: Int64) -> State { .idle }
    public func load(_ episodeId: Int64) async {}
    public func refresh() async {}
    public func write(_ episodeId: Int64) {}
    public func stop() {}
    public func clear() {}
    func settle() async {}
}

/// An episode's text, and what must still be true when its summary is saved.
struct SummaryInput: Equatable, Sendable {
    var id: Int64, showId: Int64, guid: String, revision: Int64
    var title: String, text: String, source: TextSource
}

extension LibraryStore {
    /// Nil when the episode is gone.
    func summaryInput(_ episodeId: Int64) throws -> SummaryInput? { nil }
    func summary(_ episodeId: Int64) throws -> String? { nil }
    func isCurrent(_ input: SummaryInput) throws -> Bool { false }
    /// False when the episode is gone or its text has changed.
    func saveSummary(_ text: String, for input: SummaryInput) throws -> Bool { false }
}
