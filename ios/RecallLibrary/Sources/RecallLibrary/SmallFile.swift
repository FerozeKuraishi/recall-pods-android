import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

/// Fetches a feed or transcript into memory with no cookies, cache or saved passwords, over https only, up to a size limit.
enum SmallFile {
    /// `mayContinue` is asked again whenever bytes arrive. When it says no, this throws `NetworkWait`.
    /// With `sameHostOnly`, a redirect to another host is refused.
    /// Throws `FeedError` for the rest, or `CancellationError`.
    static func fetch(_ url: URL, maxBytes: Int, configuration settings: URLSessionConfiguration,
                      sameHostOnly: Bool = false, mayContinue: @escaping @Sendable () -> Bool = { true }) async throws -> Data {
        settings.httpCookieStorage = nil
        settings.httpShouldSetCookies = false
        settings.urlCache = nil
        settings.urlCredentialStorage = nil
        settings.timeoutIntervalForRequest = 60
        settings.timeoutIntervalForResource = 300

        let receiver = Receiver(maxBytes: maxBytes, onlyHost: sameHostOnly ? url.host : nil, mayContinue: mayContinue)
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
    private let onlyHost: String?
    private let mayContinue: @Sendable () -> Bool
    private var refusal: (any Error)?
    private var hops = 0

    init(maxBytes: Int, onlyHost: String?, mayContinue: @escaping @Sendable () -> Bool) {
        self.onlyHost = onlyHost
        self.maxBytes = maxBytes
        self.mayContinue = mayContinue
    }

    private func refuse(_ reason: any Error, _ task: URLSessionTask) {
        if refusal == nil { refusal = reason }
        task.cancel()
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest, completionHandler: @escaping @Sendable (URLRequest?) -> Void) {
        hops += 1
        if FeedAddress.allowsRedirect(to: request.url, hop: hops), onlyHost == nil || request.url?.host == onlyHost {
            completionHandler(request)
        } else {
            refuse(FeedError.redirectRefused, task)
            completionHandler(nil)
        }
    }

    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive response: URLResponse,
                    completionHandler: @escaping @Sendable (URLSession.ResponseDisposition) -> Void) {
        let status = (response as? HTTPURLResponse)?.statusCode ?? 0
        if !(200...299).contains(status) {
            refuse(FeedError.status(status), dataTask)
        } else if response.expectedContentLength > Int64(maxBytes) {
            refuse(FeedError.tooLarge, dataTask)
        }
        completionHandler(refusal == nil ? .allow : .cancel)
    }

    // The bytes arrive already decompressed, so a small zipped reply can't grow past the limit unnoticed.
    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive piece: Data) {
        guard refusal == nil else { return }
        guard mayContinue() else { return refuse(NetworkWait(), dataTask) }
        guard data.count + piece.count <= maxBytes else {
            data = Data()
            return refuse(FeedError.tooLarge, dataTask)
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
