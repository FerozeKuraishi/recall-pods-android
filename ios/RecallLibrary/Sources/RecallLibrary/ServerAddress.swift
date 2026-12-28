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

    public init(_ pasted: String) throws {
        var text = pasted.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else { throw ServerAddressError.empty }
        if let end = text.range(of: "://") {
            guard text[..<end.lowerBound].lowercased() == "https" else { throw ServerAddressError.notSecure }
            text = String(text[end.upperBound...])
        }
        // Plain letters only, so that a look-alike name can't be shown as the real one.
        guard text.utf8.allSatisfy({ (0x21...0x7E).contains($0) }), let parts = URLComponents(string: "https://" + text) else { throw ServerAddressError.invalid }
        guard parts.user == nil, parts.password == nil else { throw ServerAddressError.hasPassword }
        guard parts.query == nil, parts.fragment == nil else { throw ServerAddressError.hasExtra }
        let port = parts.port ?? 443
        guard let host = parts.host?.lowercased(), !host.isEmpty, (1...65535).contains(port) else { throw ServerAddressError.invalid }
        // Some systems give an IPv6 address without its brackets.
        let name = host.contains(":") && !host.hasPrefix("[") ? "[\(host)]" : host
        var path = parts.percentEncodedPath
        func dropSlashes() { while path.hasSuffix("/") { path.removeLast() } }
        dropSlashes()
        if path.hasSuffix("/v1") { path.removeLast(3) }
        dropSlashes()
        label = port == 443 ? name : "\(name):\(port)"
        origin = "https://\(name):\(port)"
        base = "https://\(label)\(path)"
        guard url("/v1/models") != nil else { throw ServerAddressError.invalid }
    }

    func url(_ path: String) -> URL? { URL(string: base + path) }
}
