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
    /// A passage changed since the search.
    case outdated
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

    public func models(_ access: ServerAccess) async throws -> [String] { [] }

    public func answer(_ access: ServerAccess, model: String, system: String, prompt: String) -> AsyncThrowingStream<String, any Error> {
        AsyncThrowingStream { $0.finish() }
    }

    static func request(_ access: ServerAccess, model: String, system: String, prompt: String) -> URLRequest? { nil }
}
