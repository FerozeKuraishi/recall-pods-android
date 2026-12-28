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

    /// What the results belong to. The text field can hold something else by now.
    public private(set) var question = ""
    /// Runs when the results are replaced or a passage is dropped, so that an answer made from them goes too.
    @ObservationIgnored public var onChange: (@MainActor () -> Void)?

    @ObservationIgnored private let store: LibraryStore
    /// Counts questions. An answer to an older one is dropped.
    @ObservationIgnored private var number = 0

    public init(store: LibraryStore) { self.store = store }

    public func run(_ question: String) async {
        number += 1
        let mine = number
        self.question = question
        onChange?()
        guard question.contains(where: { !$0.isWhitespace }) else { return state = .idle }
        guard !Bm25.tokens(question).isEmpty else { return state = .noWords }
        state = .searching
        let answer: State
        do {
            let hits = try await store.search(question)
            answer = hits.isEmpty ? .nothing : .results(hits)
        } catch is CancellationError { answer = .idle } catch { answer = .failed }
        if mine == number { state = answer }
    }

    /// The library changed: counts again and drops passages whose episode or text is gone.
    public func refresh() async {
        searchableEpisodes = (try? await store.searchableEpisodes()) ?? searchableEpisodes
        guard case .results(let hits) = state else { return }
        let mine = number
        var left: [SearchHit] = []
        for hit in hits where (try? await store.current(hit)) != nil { left.append(hit) }
        guard mine == number, left.count < hits.count else { return }
        state = left.isEmpty ? .idle : .results(left)
        onChange?()
    }

    /// The episode to play or open for a passage, or nil when it is out of date. Then the passage is dropped.
    public func current(_ hit: SearchHit) async -> Episode? {
        if let episode = try? await store.current(hit) { return episode }
        await refresh()
        return nil
    }
}
