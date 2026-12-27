import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

/// Fetches and reads a feed. Tests and the debug sample replace it.
public protocol FeedReading: Sendable {
    /// Throws `FeedError`, or `CancellationError` when the task is cancelled.
    func read(_ address: FeedAddress) async throws -> ParsedFeed
}

/// Fetches a feed with no cookies, cache or saved passwords, over https only, up to a size limit.
public struct FeedDownloader: FeedReading {
    let maxBytes: Int
    let configuration: @Sendable () -> URLSessionConfiguration

    public init() { self.init(maxBytes: 24 * 1024 * 1024) }

    init(maxBytes: Int, configuration: @escaping @Sendable () -> URLSessionConfiguration = { .ephemeral }) {
        self.maxBytes = maxBytes
        self.configuration = configuration
    }

    public func read(_ address: FeedAddress) async throws -> ParsedFeed {
        try Task.checkCancellation()
        let data = try await fetch(address.url)
        try Task.checkCancellation()
        do { return try FeedParser.parse(data) } catch { throw FeedError.notAFeed }
    }

    private func fetch(_ url: URL) async throws -> Data {
        let settings = configuration()
        settings.httpCookieStorage = nil
        settings.httpShouldSetCookies = false
        settings.urlCache = nil
        settings.urlCredentialStorage = nil
        settings.timeoutIntervalForRequest = 60
        settings.timeoutIntervalForResource = 300

        let receiver = Receiver(maxBytes: maxBytes)
        let queue = OperationQueue()
        queue.maxConcurrentOperationCount = 1
        let session = URLSession(configuration: settings, delegate: receiver, delegateQueue: queue)
        defer { session.finishTasksAndInvalidate() }
        var request = URLRequest(url: url)
        request.setValue("RecallPods/0.1 (personal podcast app)", forHTTPHeaderField: "User-Agent")
        let task = session.dataTask(with: request)
        return try await withTaskCancellationHandler {
            try await withCheckedThrowingContinuation { continuation in
                receiver.continuation = continuation
                task.resume()
            }
        } onCancel: { task.cancel() }
    }
}

/// Unchecked because the continuation is set before the task starts, and everything after that runs on one serial queue.
private final class Receiver: NSObject, URLSessionDataDelegate, @unchecked Sendable {
    var continuation: CheckedContinuation<Data, any Error>?
    private let maxBytes: Int
    private var data = Data()
    private var refusal: FeedError?
    private var hops = 0

    init(maxBytes: Int) { self.maxBytes = maxBytes }

    private func refuse(_ reason: FeedError, _ task: URLSessionTask) {
        if refusal == nil { refusal = reason }
        task.cancel()
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest, completionHandler: @escaping @Sendable (URLRequest?) -> Void) {
        hops += 1
        if FeedAddress.allowsRedirect(to: request.url, hop: hops) {
            completionHandler(request)
        } else {
            refuse(.redirectRefused, task)
            completionHandler(nil)
        }
    }

    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive response: URLResponse,
                    completionHandler: @escaping @Sendable (URLSession.ResponseDisposition) -> Void) {
        let status = (response as? HTTPURLResponse)?.statusCode ?? 0
        if !(200...299).contains(status) {
            refuse(.status(status), dataTask)
        } else if response.expectedContentLength > Int64(maxBytes) {
            refuse(.tooLarge, dataTask)
        }
        completionHandler(refusal == nil ? .allow : .cancel)
    }

    // The bytes arrive already decompressed, so a small zipped reply can't grow past the limit unnoticed.
    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive piece: Data) {
        guard refusal == nil else { return }
        guard data.count + piece.count <= maxBytes else {
            data = Data()
            return refuse(.tooLarge, dataTask)
        }
        data.append(piece)
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: (any Error)?) {
        if let refusal {
            continuation?.resume(throwing: refusal)
        } else if let error {
            // The system's error text can contain the address, so only the kind is passed on.
            let cancelled = (error as? URLError)?.code == .cancelled || (error as NSError).code == NSURLErrorCancelled
            continuation?.resume(throwing: cancelled ? CancellationError() : FeedError.unreachable)
        } else {
            continuation?.resume(returning: data)
        }
        continuation = nil
    }
}
