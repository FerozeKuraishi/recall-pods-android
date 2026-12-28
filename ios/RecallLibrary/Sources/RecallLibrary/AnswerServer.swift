import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

/// Where requests go, with the key for exactly that place.
public struct ServerAccess: Equatable, Sendable {
    public var address: ServerAddress
    public var key: String?
    public init(address: ServerAddress, key: String? = nil) {
        self.address = address
        self.key = key
    }
}

/// Carries no text from the server, which could repeat private words.
public enum AnswerError: Error, Equatable, Sendable {
    case refused, notFound, busy, status(Int), redirected, unreachable, unreadable
    /// The connection ended early or the answer reached a length limit.
    case incomplete
    case empty
    /// The saved key is gone, for example on a restored phone.
    case keyMissing
    /// A passage or an episode's text changed meanwhile.
    case outdated
    /// The phone couldn't save a finished summary.
    case notSaved
}

/// Writes answers. Tests and the debug sample replace it.
public protocol AnswerServing: Sendable {
    /// Names of the models on the server. Throws `AnswerError` or `CancellationError`.
    func models(_ access: ServerAccess) async throws -> [String]
    /// The whole answer so far, again and again. Ends without an error only when the server says the answer is complete.
    func answer(_ access: ServerAccess, model: String, system: String, prompt: String) -> AsyncThrowingStream<String, any Error>
}

/// Talks to any server with the common chat interface. Redirects are refused.
public struct AnswerServer: AnswerServing {
    let configuration: @Sendable () -> URLSessionConfiguration

    public init() { self.init(configuration: { .ephemeral }) }
    init(configuration: @escaping @Sendable () -> URLSessionConfiguration) { self.configuration = configuration }

    // MARK: - Models

    public func models(_ access: ServerAccess) async throws -> [String] {
        do {
            let names = try await names(access, path: "/api/tags", list: "models", name: "name") // Ollama
            if !names.isEmpty { return names }
        } catch let error as AnswerError {
            // Anything else can simply mean that this is another kind of server.
            if [.unreachable, .redirected, .refused].contains(error) { throw error }
        }
        return try await names(access, path: "/v1/models", list: "data", name: "id")
    }

    private func names(_ access: ServerAccess, path: String, list: String, name: String) async throws -> [String] {
        guard let url = access.address.url(path) else { throw AnswerError.unreachable }
        var request = URLRequest(url: url, timeoutInterval: 15)
        Self.authorize(&request, access)
        var body = Data()
        for try await event in events(request, maxBytes: 1_048_576) { if case .bytes(let piece) = event { body.append(piece) } }
        try Task.checkCancellation()
        guard let json = try? JSONSerialization.jsonObject(with: body) as? [String: Any] else { throw AnswerError.unreadable }
        var seen = Set<String>()
        return (json[list] as? [[String: Any]] ?? []).compactMap { $0[name] as? String }.filter { model in
            // These only compare texts and can't write.
            let isForComparing = ["embed", "bge-", "e5-"].contains { model.lowercased().contains($0) }
            return !model.isEmpty && !isForComparing && seen.insert(model).inserted
        }
    }

    // MARK: - Answers

    public func answer(_ access: ServerAccess, model: String, system: String, prompt: String) -> AsyncThrowingStream<String, any Error> {
        AsyncThrowingStream { continuation in
            let work = Task {
                do {
                    guard let request = Self.request(access, model: model, system: system, prompt: prompt) else { throw AnswerError.unreachable }
                    var reader = ReplyReader(), shown = "", cleaned = 0
                    for try await event in events(request, maxBytes: 4_194_304) {
                        switch event {
                        case .type(let type): reader.isStream = type.lowercased().hasPrefix("text/event-stream")
                        case .bytes(let piece): try reader.add(piece)
                        }
                        // Cleaning reads everything again, so a long reply waits for a little more text each time.
                        let length = reader.text.utf8.count
                        guard length <= 524_288 else { throw AnswerError.unreadable }
                        guard reader.isStream, !reader.isFinished, length > cleaned + cleaned / 256 else {
                            if reader.isFinished { break }
                            continue
                        }
                        cleaned = length
                        let text = AnswerText.clean(reader.text)
                        if !text.isEmpty, text != shown {
                            shown = text
                            continuation.yield(text)
                        }
                    }
                    // A cancelled loop ends quietly, as if the server were done.
                    try Task.checkCancellation()
                    let text = AnswerText.clean(try reader.finish())
                    guard !text.isEmpty else { throw AnswerError.empty }
                    if text != shown { continuation.yield(text) }
                    continuation.finish()
                } catch { continuation.finish(throwing: error) }
            }
            continuation.onTermination = { _ in work.cancel() }
        }
    }

    static func request(_ access: ServerAccess, model: String, system: String, prompt: String) -> URLRequest? {
        let messages = [["role": "system", "content": system], ["role": "user", "content": prompt]]
        let fields: [String: Any] = ["model": model, "messages": messages, "temperature": 0.3, "stream": true]
        guard let url = access.address.url("/v1/chat/completions"), let body = try? JSONSerialization.data(withJSONObject: fields) else { return nil }
        // A model that is still loading or thinking can be silent for a long time.
        var request = URLRequest(url: url, timeoutInterval: 180)
        request.httpMethod = "POST"
        request.httpBody = body
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        authorize(&request, access)
        return request
    }

    private static func authorize(_ request: inout URLRequest, _ access: ServerAccess) {
        if let key = access.key { request.setValue("Bearer \(key)", forHTTPHeaderField: "Authorization") }
    }

    // MARK: - Transport

    fileprivate enum Event: Sendable { case type(String), bytes(Data) }

    /// One request with no cookies, cache, saved passwords or redirects. Throws `AnswerError` or `CancellationError`.
    private func events(_ request: URLRequest, maxBytes: Int) -> AsyncThrowingStream<Event, any Error> {
        let settings = configuration()
        settings.httpCookieStorage = nil
        settings.httpShouldSetCookies = false
        settings.urlCache = nil
        settings.urlCredentialStorage = nil
        settings.timeoutIntervalForRequest = request.timeoutInterval
        settings.timeoutIntervalForResource = 600
        return AsyncThrowingStream { continuation in
            let queue = OperationQueue()
            queue.maxConcurrentOperationCount = 1
            let session = URLSession(configuration: settings, delegate: Receiver(maxBytes: maxBytes, continuation), delegateQueue: queue)
            let task = session.dataTask(with: request)
            continuation.onTermination = { _ in task.cancel() }
            task.resume()
            session.finishTasksAndInvalidate()
        }
    }
}

/// Puts a reply together from the bytes that arrive, and knows whether the server finished it.
private struct ReplyReader {
    var isStream = false
    private(set) var text = ""
    private(set) var isFinished = false
    /// The end of the last piece, which can stop in the middle of a line or a letter.
    private var rest = Data()

    mutating func add(_ piece: Data) throws {
        rest.append(piece)
        guard isStream else { return }
        while !isFinished, let end = rest.firstIndex(of: UInt8(ascii: "\n")) {
            let line = String(decoding: rest[..<end], as: UTF8.self).trimmingCharacters(in: .whitespacesAndNewlines)
            rest = Data(rest[rest.index(after: end)...])
            try read(line)
        }
    }

    /// The whole reply. Throws unless the server said that it is complete.
    mutating func finish() throws -> String {
        if isStream {
            if !isFinished { try read(String(decoding: rest, as: UTF8.self).trimmingCharacters(in: .whitespacesAndNewlines)) }
            guard isFinished else { throw AnswerError.incomplete }
            return text
        }
        guard let choice = Self.choice(rest), let message = choice["message"] as? [String: Any] else { throw AnswerError.unreadable }
        if let reason = choice["finish_reason"] as? String, reason != "stop" { throw AnswerError.incomplete }
        return message["content"] as? String ?? ""
    }

    private mutating func read(_ line: String) throws {
        guard line.hasPrefix("data:") else { return }
        let data = line.dropFirst(5).trimmingCharacters(in: .whitespaces)
        if data == "[DONE]" { return isFinished = true }
        guard let json = Self.json(Data(data.utf8)) else { throw AnswerError.unreadable }
        if let problem = json["error"], !(problem is NSNull) { throw AnswerError.incomplete }
        guard let choice = Self.choice(json) else { return }
        text += (choice["delta"] as? [String: Any])?["content"] as? String ?? ""
        if let reason = choice["finish_reason"] as? String, !reason.isEmpty {
            guard reason == "stop" else { throw AnswerError.incomplete }
            isFinished = true
        }
    }

    private static func json(_ data: Data) -> [String: Any]? { try? JSONSerialization.jsonObject(with: data) as? [String: Any] }
    private static func choice(_ data: Data) -> [String: Any]? { json(data).flatMap(choice) }
    private static func choice(_ json: [String: Any]) -> [String: Any]? { (json["choices"] as? [[String: Any]])?.first }
}

/// Unchecked because everything runs on one serial queue.
private final class Receiver: NSObject, URLSessionDataDelegate, @unchecked Sendable {
    private let continuation: AsyncThrowingStream<AnswerServer.Event, any Error>.Continuation
    private let maxBytes: Int
    private var received = 0
    private var problem: AnswerError?

    init(maxBytes: Int, _ continuation: AsyncThrowingStream<AnswerServer.Event, any Error>.Continuation) {
        self.maxBytes = maxBytes
        self.continuation = continuation
    }

    private func refuse(_ reason: AnswerError, _ task: URLSessionTask) {
        if problem == nil { problem = reason }
        task.cancel()
    }

    // A redirect could carry the key and the words to another server.
    func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest, completionHandler: @escaping @Sendable (URLRequest?) -> Void) {
        refuse(.redirected, task)
        completionHandler(nil)
    }

    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive response: URLResponse,
                    completionHandler: @escaping @Sendable (URLSession.ResponseDisposition) -> Void) {
        let http = response as? HTTPURLResponse
        switch http?.statusCode ?? 0 {
        case 200...299: continuation.yield(.type(http?.value(forHTTPHeaderField: "Content-Type") ?? ""))
        case 300...399: refuse(.redirected, dataTask)
        case 401, 403: refuse(.refused, dataTask)
        case 404: refuse(.notFound, dataTask)
        case 429, 503: refuse(.busy, dataTask)
        case let other: refuse(.status(other), dataTask)
        }
        completionHandler(problem == nil ? .allow : .cancel)
    }

    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive piece: Data) {
        guard problem == nil else { return }
        received += piece.count
        guard received <= maxBytes else { return refuse(.unreadable, dataTask) }
        continuation.yield(.bytes(piece))
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: (any Error)?) {
        // The system's error text can contain the address, so only the kind is passed on.
        // Losing the connection halfway is an answer cut short, not a server that can't be reached.
        continuation.finish(throwing: problem ?? (error == nil ? nil : received > 0 ? .incomplete : .unreachable))
    }
}
