import Foundation
import Observation

/// Writes episode summaries, one at a time, and saves the complete ones (IOS-ADR-015).
@MainActor
@Observable
public final class Summaries {
    public enum State: Equatable, Sendable {
        case idle, waiting, stopped
        /// One part of a long episode. Its text isn't shown.
        case reading(Int, of: Int)
        case writing(String)
        case failed(AnswerError)
    }

    /// What an episode's page shows.
    public struct Page: Equatable, Sendable {
        public var saved: String?
        /// Which model wrote it. Nil for a summary from before this was recorded.
        public var model: String?
        /// What a new summary would be made from.
        public var source: TextSource
    }

    /// Episodes whose page was opened.
    public private(set) var pages: [Int64: Page] = [:]
    /// The episode that was last asked for, and how that is going.
    private var current: (episodeId: Int64, state: State)?

    nonisolated static let contextTokens = Answers.contextTokens

    @ObservationIgnored private let store: LibraryStore
    @ObservationIgnored private let server: any AnswerServing
    @ObservationIgnored private let connection: AnswerConnection
    @ObservationIgnored private var work: Task<Void, Never>?
    /// Counts summaries. Text for an older one is dropped.
    @ObservationIgnored private var number = 0

    public init(store: LibraryStore, server: any AnswerServing, connection: AnswerConnection) {
        self.store = store
        self.server = server
        self.connection = connection
    }

    public func state(of episodeId: Int64) -> State {
        guard let current, current.episodeId == episodeId else { return .idle }
        return current.state
    }

    public func load(_ episodeId: Int64) async {
        let page = (try? await store.summaryPage(episodeId)) ?? nil
        if pages[episodeId] != page { pages[episodeId] = page }
    }

    /// The library or an episode's text changed.
    public func refresh() async {
        for id in Array(pages.keys) { await load(id) }
    }

    /// Sends the episode's text. A summary that is still being written stops, also one for another episode.
    public func write(_ episodeId: Int64) {
        clear()
        let target: (access: ServerAccess, model: String)
        do {
            guard let found = try connection.access() else { return }
            target = found
        } catch { return current = (episodeId, .failed(.keyMissing)) }
        let mine = number
        current = (episodeId, .waiting)
        work = Task {
            do {
                guard try await run(episodeId, target.access, model: target.model, mine), mine == number else { return }
                current = nil
            } catch {
                guard mine == number else { return }
                current = (episodeId, .failed(error as? AnswerError ?? .unreachable))
            }
        }
    }

    /// False when it was stopped. The server and key are the ones from the start, for every part.
    private func run(_ episodeId: Int64, _ access: ServerAccess, model: String, _ mine: Int) async throws -> Bool {
        guard let input = (try? await store.summaryInput(episodeId)) ?? nil else { throw AnswerError.outdated }
        let parts = await Self.parts(of: input)
        guard let first = parts.first else { throw AnswerError.outdated }

        /// Nil when it was stopped.
        func ask(_ prompt: String, isShown: Bool) async throws -> String? {
            // Checked right before sending, because the text or the server can have changed meanwhile.
            guard (try? await store.isCurrent(input)) == true else { throw AnswerError.outdated }
            guard mine == number else { return nil }
            var text = ""
            for try await partial in server.answer(access, model: model, system: SummaryText.system, prompt: prompt) {
                guard mine == number else { return nil }
                text = partial.trimmingCharacters(in: .whitespacesAndNewlines)
                if isShown, !text.isEmpty { current = (episodeId, .writing(text)) }
            }
            guard mine == number else { return nil }
            guard !text.isEmpty else { throw AnswerError.empty }
            return text
        }

        var prompt = SummaryText.prompt(title: input.title, part: first, isWhole: true)
        if parts.count > 1 {
            var summaries: [String] = []
            for (index, part) in parts.enumerated() {
                guard mine == number else { return false }
                current = (episodeId, .reading(index + 1, of: parts.count))
                guard let text = try await ask(SummaryText.prompt(title: input.title, part: part, isWhole: false), isShown: false) else { return false }
                summaries.append(text)
            }
            current = (episodeId, .waiting)
            prompt = SummaryText.joinPrompt(summaries, contextTokens: Self.contextTokens)
        }
        guard let text = try await ask(prompt, isShown: true) else { return false }
        let isSaved: Bool
        do { isSaved = try await store.saveSummary(text, by: model, for: input) } catch { throw AnswerError.notSaved }
        await load(episodeId)
        guard isSaved else { throw AnswerError.outdated }
        return true
    }

    /// Not isolated, because cutting a long transcript would hold up the screen.
    nonisolated private static func parts(of input: SummaryInput) async -> [String] {
        SummaryText.parts(input.text, title: input.title, contextTokens: contextTokens)
    }

    /// The listener stopped it or left the app. The saved summary stays.
    public func stop() {
        guard let current else { return }
        switch current.state {
        case .waiting, .reading, .writing:
            clear()
            self.current = (current.episodeId, .stopped)
        default: break
        }
    }

    /// The server changed.
    public func clear() {
        number += 1
        work?.cancel()
        current = nil
    }

    /// Waits until the last summary has ended.
    func settle() async { await work?.value }
}

/// An episode's text, and what must still be true when its summary is saved.
struct SummaryInput: Equatable, Sendable {
    var id: Int64, showId: Int64, guid: String, revision: Int64
    var title: String, text: String
}

extension LibraryStore {
    /// Nil when the episode is gone.
    func summaryPage(_ episodeId: Int64) throws -> Summaries.Page? {
        try db.rows("SELECT summary,text_source,description,summary_model FROM episodes WHERE id=?", [.int(episodeId)]) {
            let source = TextSource(rawValue: $0.text(1)) ?? .none
            return Summaries.Page(saved: $0.optionalText(0), model: $0.optionalText(3), source: source == .none && Self.hasWords($0.text(2)) ? .showNotes : source)
        }.first
    }

    /// Nil when the episode is gone. Its text is empty when there is nothing to summarize.
    func summaryInput(_ episodeId: Int64) throws -> SummaryInput? {
        let found = try db.rows("SELECT show_id,guid,text_revision,title,description FROM episodes WHERE id=?", [.int(episodeId)]) {
            (input: SummaryInput(id: episodeId, showId: $0.int(0), guid: $0.text(1), revision: $0.int(2), title: $0.text(3), text: ""), notes: $0.text(4))
        }.first
        guard let (episode, notes) = found else { return nil }
        var input = episode
        input.text = try db.rows("SELECT text FROM chunks WHERE episode_id=? ORDER BY id", [.int(episodeId)]) { $0.text(0) + "\n" }.joined()
        // Notes are only cut into chunks once the audio is on the phone.
        if input.text.isEmpty, Self.hasWords(notes) { input.text = input.title + ". " + notes }
        return input
    }

    private static func hasWords(_ text: String) -> Bool { text.contains { !$0.isWhitespace } }

    func summary(_ episodeId: Int64) throws -> String? { try summaryPage(episodeId)?.saved }

    func isCurrent(_ input: SummaryInput) throws -> Bool {
        try db.number("SELECT COUNT(*) FROM episodes WHERE id=? AND show_id=? AND guid=? AND text_revision=?",
                      [.int(input.id), .int(input.showId), .text(input.guid), .int(input.revision)]) > 0
    }

    /// False when the episode is gone or its text has changed.
    func saveSummary(_ text: String, by model: String, for input: SummaryInput) throws -> Bool {
        try db.transaction {
            guard try isCurrent(input) else { return false }
            try db.run("UPDATE episodes SET summary=?, summary_model=? WHERE id=?", [.text(text), .text(model), .int(input.id)])
            return true
        }
    }
}
