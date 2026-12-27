import Observation

/// Search for the screen. The question is kept only here, never saved or logged.
@MainActor
@Observable
public final class Search {
    public enum State: Equatable, Sendable {
        case idle, searching, nothing, failed
        /// The question has only short or very common words.
        case noWords
        case results([SearchHit])
    }

    public private(set) var state = State.idle
    public private(set) var searchableEpisodes = 0

    @ObservationIgnored private let store: LibraryStore

    public init(store: LibraryStore) { self.store = store }

    public func run(_ question: String) async {}

    /// The library changed: counts again and drops passages whose episode or text is gone.
    public func refresh() async {}

    /// The episode to play or open for a passage, or nil when it is out of date. Then the passage is dropped.
    public func current(_ hit: SearchHit) async -> Episode? { nil }
}
