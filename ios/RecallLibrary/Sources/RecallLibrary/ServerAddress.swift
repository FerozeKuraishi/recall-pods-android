import Foundation

public enum ServerAddressError: Error, Equatable { case empty, notSecure, invalid, hasPassword, hasExtra }

/// An https address of a server that writes answers.
public struct ServerAddress: Hashable, Sendable {
    /// Without a slash or `/v1` at the end.
    public let base: String
    /// Scheme, host and port. A key belongs to exactly one origin.
    public let origin: String
    /// Host, and the port when it is unusual. For the screens.
    public let label: String

    public init(_ pasted: String) throws { throw ServerAddressError.invalid }

    func url(_ path: String) -> URL? { URL(string: base + path) }
}
