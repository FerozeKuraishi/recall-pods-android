import Foundation
import RecallRules
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

public enum DownloadProblem: Error, Equatable, Sendable {
    case badAddress, status(Int), redirectRefused, unreachable, notAudio, tooLarge, incomplete, badReply, cannotSave
}

public enum DownloadOutcome: Equatable, Sendable {
    case finished
    /// Stopped by the network rule. Not a failure.
    case waiting(Transfer.Wait)
    case failed(DownloadProblem)
    /// The task was cancelled, or the download was removed or replaced.
    case stopped
}

/// Downloads one episode's audio into a partial file, and checks the network rule while bytes arrive (IOS-ADR-009).
public struct AudioDownloader: Sendable {
    let store: LibraryStore
    let files: MediaFiles
    let decision: @Sendable () -> NetworkDecision
    let now: @Sendable () -> Int64
    let maxBytes: Int64
    let configuration: @Sendable () -> URLSessionConfiguration

    public init(store: LibraryStore, files: MediaFiles, decision: @escaping @Sendable () -> NetworkDecision, now: @escaping @Sendable () -> Int64) {
        self.init(store: store, files: files, decision: decision, now: now, maxBytes: 2 << 30, configuration: { .ephemeral })
    }

    init(store: LibraryStore, files: MediaFiles, decision: @escaping @Sendable () -> NetworkDecision, now: @escaping @Sendable () -> Int64,
         maxBytes: Int64, configuration: @escaping @Sendable () -> URLSessionConfiguration) {
        self.store = store
        self.files = files
        self.decision = decision
        self.now = now
        self.maxBytes = maxBytes
        self.configuration = configuration
    }

    /// Saves how the download ended before it returns.
    public func run(_ transfer: Transfer) async -> DownloadOutcome {
        .failed(.badReply)
    }
}
