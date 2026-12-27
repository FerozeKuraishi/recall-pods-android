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
        let generation = transfer.generation
        do {
            do {
                return try await download(transfer)
            } catch let problem as DownloadProblem {
                try await store.fail(generation)
                return .failed(problem)
            }
        } catch LibraryError.staleTransfer {
            try? FileManager.default.removeItem(at: files.partial(generation))
            return .stopped
        } catch is CancellationError {
            return .stopped
        } catch {
            try? await store.fail(generation)
            return .failed(.cannotSave)
        }
    }

    private var waitReason: Transfer.Wait? {
        switch decision() {
        case .allowed: nil
        case .waitForWifi: .wifi
        case .waitForConnection: .connection
        }
    }

    private func download(_ transfer: Transfer) async throws -> DownloadOutcome {
        let generation = transfer.generation
        let link = try await store.audioAddress(generation)
        guard let address = try? FeedAddress(link) else { throw DownloadProblem.badAddress }
        if let reason = waitReason {
            try await store.wait(generation, for: reason)
            return .waiting(reason)
        }

        let partial = files.partial(generation)
        if files.size(partial) == nil { try Data().write(to: partial) }
        var validator = transfer.validator
        var bytes = validator == nil ? 0 : files.size(partial) ?? 0
        var request = URLRequest(url: address.url)
        request.setValue("RecallPods/0.1 (personal podcast app)", forHTTPHeaderField: "User-Agent")
        request.setValue("identity", forHTTPHeaderField: "Accept-Encoding") // byte counts must match the file
        if bytes > 0, let validator {
            request.setValue("bytes=\(bytes)-", forHTTPHeaderField: "Range")
            request.setValue(validator, forHTTPHeaderField: "If-Range")
        }

        let file = try FileHandle(forWritingTo: partial)
        defer { try? file.close() }
        var total: Int64?
        var gate = TransferGate()
        _ = gate.isDue(now: now())
        do {
            for try await event in events(request, wifiOnly: try await store.wifiOnly()) {
                switch event {
                case .response(let reply):
                    let start = try firstByte(of: reply, resumingAt: bytes)
                    validator = strongValidator(reply)
                    total = expectedTotal(reply, from: start)
                    if let total, total > maxBytes { throw DownloadProblem.tooLarge }
                    // Cut old bytes off before saving the new validator, so the two can never be mixed.
                    bytes = start
                    try file.truncate(atOffset: UInt64(start))
                    try file.seek(toOffset: UInt64(start))
                    try await store.recordProgress(generation, bytes: start, validator: validator)
                case .data(let piece):
                    if gate.isDue(now: now()), let reason = waitReason {
                        try await save(generation, bytes, validator)
                        try await store.wait(generation, for: reason)
                        return .waiting(reason)
                    }
                    guard bytes + Int64(piece.count) <= maxBytes else { throw DownloadProblem.tooLarge }
                    try file.write(contentsOf: piece)
                    bytes += Int64(piece.count)
                }
            }
            try Task.checkCancellation() // a cancelled stream ends as if it were complete
            guard bytes > 0, total == nil || bytes == total else { throw DownloadProblem.incomplete }
        } catch let problem as DownloadProblem {
            switch problem {
            case .tooLarge, .notAudio, .badReply, .status(416): // these bytes can't be continued
                try file.truncate(atOffset: 0)
                try await save(generation, 0, nil)
            default: try await save(generation, bytes, validator)
            }
            throw problem
        } catch is CancellationError {
            try await save(generation, bytes, validator)
            throw CancellationError()
        }
        try file.synchronize()
        try await store.promote(generation, bytes: bytes, files: files, now: now())
        return .finished
    }

    /// Without a validator the bytes can't be used again, so none are claimed.
    private func save(_ generation: Int64, _ bytes: Int64, _ validator: String?) async throws {
        try await store.recordProgress(generation, bytes: validator == nil ? 0 : bytes, validator: bytes > 0 ? validator : nil)
    }

    // MARK: - Reading the reply

    /// Where the reply's bytes belong. Zero when the server sent the whole file.
    private func firstByte(of reply: HTTPURLResponse, resumingAt bytes: Int64) throws -> Int64 {
        guard (200...299).contains(reply.statusCode) else { throw DownloadProblem.status(reply.statusCode) }
        // A sign-in page or an error page, not an episode.
        if let type = reply.value(forHTTPHeaderField: "Content-Type")?.lowercased(), type.hasPrefix("text/") { throw DownloadProblem.notAudio }
        if reply.statusCode == 200 { return 0 }
        guard reply.statusCode == 206, bytes > 0,
              reply.value(forHTTPHeaderField: "Content-Range")?.lowercased().hasPrefix("bytes \(bytes)-") == true else { throw DownloadProblem.badReply }
        return bytes
    }

    private func expectedTotal(_ reply: HTTPURLResponse, from start: Int64) -> Int64? {
        if let coding = reply.value(forHTTPHeaderField: "Content-Encoding"), coding.lowercased() != "identity" { return nil }
        return reply.value(forHTTPHeaderField: "Content-Length").flatMap { Int64($0) }.map { start + $0 }
    }

    private func strongValidator(_ reply: HTTPURLResponse) -> String? {
        reply.value(forHTTPHeaderField: "ETag").flatMap { $0.hasPrefix("\"") ? $0 : nil }
    }

    // MARK: - Network

    private func events(_ request: URLRequest, wifiOnly: Bool) -> AsyncThrowingStream<AudioEvent, any Error> {
        let settings = configuration()
        settings.httpCookieStorage = nil
        settings.httpShouldSetCookies = false
        settings.urlCache = nil
        settings.urlCredentialStorage = nil
        settings.timeoutIntervalForRequest = 60
        // A second barrier under the rule: the system itself refuses these paths.
        settings.allowsCellularAccess = !wifiOnly
        #if canImport(Darwin)
        settings.allowsExpensiveNetworkAccess = !wifiOnly
        settings.allowsConstrainedNetworkAccess = !wifiOnly
        #endif
        return AsyncThrowingStream { continuation in
            let queue = OperationQueue()
            queue.maxConcurrentOperationCount = 1
            let session = URLSession(configuration: settings, delegate: AudioReceiver(continuation), delegateQueue: queue)
            continuation.onTermination = { _ in session.invalidateAndCancel() }
            session.dataTask(with: request).resume()
        }
    }
}

private enum AudioEvent: Sendable {
    case response(HTTPURLResponse), data(Data)
}

/// Unchecked because every callback runs on one serial queue.
private final class AudioReceiver: NSObject, URLSessionDataDelegate, @unchecked Sendable {
    private let continuation: AsyncThrowingStream<AudioEvent, any Error>.Continuation
    private var hops = 0

    init(_ continuation: AsyncThrowingStream<AudioEvent, any Error>.Continuation) { self.continuation = continuation }

    func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest, completionHandler: @escaping @Sendable (URLRequest?) -> Void) {
        hops += 1
        // Podcast audio often passes through several counting services, so more hops than for a feed.
        if FeedAddress.allowsRedirect(to: request.url, hop: hops, limit: 10) {
            completionHandler(request)
        } else {
            continuation.finish(throwing: DownloadProblem.redirectRefused)
            completionHandler(nil)
        }
    }

    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive response: URLResponse,
                    completionHandler: @escaping @Sendable (URLSession.ResponseDisposition) -> Void) {
        if let reply = response as? HTTPURLResponse {
            continuation.yield(.response(reply))
            completionHandler(.allow)
        } else {
            continuation.finish(throwing: DownloadProblem.badReply)
            completionHandler(.cancel)
        }
    }

    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive piece: Data) { continuation.yield(.data(piece)) }

    // The system's error text can contain the address, so only the kind is passed on.
    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: (any Error)?) {
        continuation.finish(throwing: error == nil ? nil : DownloadProblem.unreachable)
    }
}
