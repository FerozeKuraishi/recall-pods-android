import Observation

/// The answer on the screen. It is never saved or logged (IOS-ADR-014).
@MainActor
@Observable
public final class Answers {
    public enum State: Equatable, Sendable {
        case idle, waiting, stopped
        case writing(String)
        case done(String)
        case failed(AnswerError)
    }

    public private(set) var state = State.idle
    /// The passages that were sent. The first is number 1 in the answer.
    public private(set) var sources: [SearchHit] = []
    /// The model that is writing or wrote the answer.
    public private(set) var model: String?

    /// Large enough for five passages, small enough for common servers. The same as on Android.
    nonisolated static let contextTokens = 8192

    @ObservationIgnored private let store: LibraryStore
    @ObservationIgnored private let server: any AnswerServing
    @ObservationIgnored private let connection: AnswerConnection
    @ObservationIgnored private var work: Task<Void, Never>?
    /// Counts answers. Text for an older one is dropped.
    @ObservationIgnored private var number = 0

    public init(store: LibraryStore, server: any AnswerServing, connection: AnswerConnection) {
        self.store = store
        self.server = server
        self.connection = connection
    }

    /// Sends the question and the text around these passages.
    public func write(_ question: String, from hits: [SearchHit]) {
        clear()
        guard !hits.isEmpty else { return }
        let target: (access: ServerAccess, model: String)
        do {
            guard let found = try connection.access() else { return }
            target = found
        } catch { return state = .failed(.keyMissing) }
        let mine = number
        state = .waiting
        self.model = target.model
        work = Task { await run(question, hits, target.access, model: target.model, mine) }
    }

    private func run(_ question: String, _ hits: [SearchHit], _ access: ServerAccess, model: String, _ mine: Int) async {
        do {
            guard let texts = try? await store.passages(of: hits) else { throw AnswerError.outdated }
            let plan = AnswerText.plan(question: question, passages: texts, contextTokens: Self.contextTokens)
            // Checked again right before sending, because the listener can have turned AI off meanwhile.
            guard mine == number else { return }
            let sent = Array(hits.prefix(plan.passages.count))
            sources = sent
            var text = ""
            for try await partial in server.answer(access, model: model, system: AnswerText.system, prompt: AnswerText.prompt(plan)) {
                guard mine == number else { return }
                text = partial
                state = .writing(partial)
            }
            guard mine == number else { return }
            guard !text.isEmpty else { throw AnswerError.empty }
            guard (try? await store.passages(of: sent)) != nil else { throw AnswerError.outdated }
            if mine == number { state = .done(text) }
        } catch {
            guard mine == number else { return }
            sources = []
            self.model = nil
            state = .failed(error as? AnswerError ?? .unreachable)
        }
    }

    /// The listener stopped it or left the app.
    public func stop() {
        switch state {
        case .waiting, .writing:
            clear()
            state = .stopped
        default: break
        }
    }

    /// The question or the server changed.
    public func clear() {
        number += 1
        work?.cancel()
        sources = []
        model = nil
        state = .idle
    }

    /// Waits until the last answer has ended.
    func settle() async { await work?.value }
}

extension LibraryStore {
    /// The whole text of each passage with its episode's title. Throws when one of them has changed or is gone.
    func passages(of hits: [SearchHit]) throws -> [AnswerText.Passage] {
        try hits.map { hit in
            guard let episode = try current(hit),
                  let text = try db.rows("SELECT text FROM chunks WHERE id=?", [.int(hit.id)], { $0.text(0) }).first else { throw AnswerError.outdated }
            return AnswerText.Passage(title: episode.title, text: text)
        }
    }
}
