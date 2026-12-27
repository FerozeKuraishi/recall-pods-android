import Foundation
import RecallRules
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

/// Fetches a publisher's transcript. Tests and the debug sample replace it.
public protocol TranscriptReading: Sendable {
    /// Throws `NetworkWait` when the network rule stops it, `FeedError`, or `CancellationError`.
    func read(_ address: FeedAddress) async throws -> String
}

/// The network rule stopped a transfer. Not a failure.
public struct NetworkWait: Error, Equatable {
    public init() {}
}

/// Fetches a transcript over https, up to 8 MiB, and only while the network rule allows it.
public struct TranscriptDownloader: TranscriptReading {
    let maxBytes: Int
    let gate: NetworkGate
    let configuration: @Sendable () -> URLSessionConfiguration

    public init(gate: NetworkGate) { self.init(gate: gate, maxBytes: 8 * 1024 * 1024) }

    init(gate: NetworkGate, maxBytes: Int, configuration: @escaping @Sendable () -> URLSessionConfiguration = { .ephemeral }) {
        self.gate = gate
        self.maxBytes = maxBytes
        self.configuration = configuration
    }

    public func read(_ address: FeedAddress) async throws -> String { "" }
}

/// Makes downloaded episodes searchable while the app is open: show notes at once, then transcripts one at a time.
@MainActor
public final class TextIndexer {
    /// `onChange` runs after an episode's text was saved.
    public init(store: LibraryStore, reader: any TranscriptReading, gate: NetworkGate, onChange: @escaping @MainActor () async -> Void) {}

    /// The app came to the front. Transcripts that failed before are tried again.
    public func appOpened() {}

    /// A download finished, a feed was read or the network changed.
    public func update() {}

    /// The app is leaving the front. Returns once nothing is being fetched.
    public func stop() async {}

    /// Waits until there is nothing left to do.
    func settle() async {}
}
