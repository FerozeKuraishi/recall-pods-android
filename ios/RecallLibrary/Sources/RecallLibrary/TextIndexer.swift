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

    public func read(_ address: FeedAddress) async throws -> String {
        guard gate.decision == .allowed else { throw NetworkWait() }
        let settings = configuration()
        // A second barrier under the rule: the system itself refuses these paths.
        let wifiOnly = gate.isWifiOnly
        settings.allowsCellularAccess = !wifiOnly
        #if canImport(Darwin)
        settings.allowsExpensiveNetworkAccess = !wifiOnly
        settings.allowsConstrainedNetworkAccess = !wifiOnly
        #endif
        let data = try await SmallFile.fetch(address.url, maxBytes: maxBytes, configuration: settings, mayContinue: { [gate] in gate.decision == .allowed })
        let text = String(decoding: data, as: UTF8.self)
        return text.hasPrefix("\u{FEFF}") ? String(text.dropFirst()) : text // some files start with this invisible mark
    }
}

/// Makes downloaded episodes searchable while the app is open: show notes at once, then transcripts one at a time.
@MainActor
public final class TextIndexer {
    private let store: LibraryStore
    private let reader: any TranscriptReading
    private let gate: NetworkGate
    private let onChange: @MainActor () async -> Void

    private var isActive = false
    private var worker: Task<Void, Never>?
    private var lookAgain = false
    /// Links that didn't work since the app was opened.
    private var failed: Set<String> = []

    /// `onChange` runs after an episode's text was saved.
    public init(store: LibraryStore, reader: any TranscriptReading, gate: NetworkGate, onChange: @escaping @MainActor () async -> Void) {
        self.store = store
        self.reader = reader
        self.gate = gate
        self.onChange = onChange
    }

    /// The app came to the front. Transcripts that failed before are tried again.
    public func appOpened() {
        isActive = true
        failed = []
        update()
    }

    /// A download finished, a feed was read or the network changed.
    public func update() {
        guard isActive else { return }
        if worker != nil {
            lookAgain = true
            return
        }
        worker = Task {
            repeat {
                lookAgain = false
                await work()
            } while lookAgain && isActive && !Task.isCancelled
            worker = nil
        }
    }

    /// The app is leaving the front. Returns once nothing is being fetched.
    public func stop() async {
        isActive = false
        worker?.cancel()
        await settle()
        if isActive { update() } // the listener came back meanwhile
    }

    /// Waits until there is nothing left to do.
    func settle() async {
        while let worker { await worker.value }
    }

    private func work() async {
        if let added = try? await store.indexNotes(), added > 0 { await onChange() }
        while !Task.isCancelled, gate.decision == .allowed {
            // Read again each time, because the library can change during a fetch.
            guard let next = try? await store.missingTranscripts().first(where: { !failed.contains($0.transcriptUrl ?? "") }),
                  let link = next.transcriptUrl else { return }
            do {
                let pieces = try await Self.pieces(of: reader.read(FeedAddress(link)))
                if pieces.isEmpty {
                    failed.insert(link)
                } else if try await store.saveTranscript(pieces, episodeId: next.id, link: link) {
                    await onChange()
                }
            } catch is NetworkWait { return } catch is CancellationError { return } catch { failed.insert(link) }
        }
    }

    /// Not isolated, because a long transcript would hold up the screen. JSON and web pages have no text we can read yet.
    nonisolated private static func pieces(of text: String) async -> [Transcripts.Segment] {
        let start = String(text.prefix(200).filter { !$0.isWhitespace }.prefix(2)) // "[Music]" is text, "[{" isn't
        guard !start.hasPrefix("{"), !start.hasPrefix("<"), start != "[{" else { return [] }
        return Transcripts.chunk(Transcripts.parse(text))
    }
}
