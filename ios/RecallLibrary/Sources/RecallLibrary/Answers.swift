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

    public init(store: LibraryStore, server: any AnswerServing, connection: AnswerConnection) {}

    /// Sends the question and the text around these passages.
    public func write(_ question: String, from hits: [SearchHit]) {}
    /// The listener stopped it or left the app.
    public func stop() {}
    /// The question or the server changed.
    public func clear() {}
    func settle() async {}
}
