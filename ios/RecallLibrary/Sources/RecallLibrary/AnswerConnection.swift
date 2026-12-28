import Observation

/// Keeps keys. The app uses the Keychain, tests use memory.
public protocol SecretStoring: Sendable {
    func key(for origin: String) throws -> String?
    /// Replaces every saved key.
    func save(_ key: String, for origin: String) throws
    func deleteAll() throws
}

public struct ServerChoice: Equatable, Sendable {
    public var address: ServerAddress
    public var model: String
    public var needsKey: Bool
}

extension LibraryStore {
    /// Nil when AI is off, and also when something is missing or damaged.
    func serverChoice() throws -> ServerChoice? { nil }
    func setServerChoice(_ choice: ServerChoice?) throws {}
}

/// The one server the listener chose, and setting it up (IOS-ADR-014).
@MainActor
@Observable
public final class AnswerConnection {
    public enum State: Equatable, Sendable {
        case off
        case on(ServerChoice)
        /// Nothing is sent until the listener types the key again.
        case keyMissing(ServerChoice)
    }

    public enum Check: Equatable, Sendable {
        case idle, checking, badKey
        case badAddress(ServerAddressError)
        case failed(AnswerError)
        case models([String])
        case notSaved
    }

    public private(set) var state = State.off
    public private(set) var check = Check.idle
    /// Runs on every change, so that a running answer stops.
    @ObservationIgnored public var onChange: (@MainActor () -> Void)?

    public init(store: LibraryStore, server: any AnswerServing, secrets: any SecretStoring) {}

    public func load() async {}
    /// Asks the server for its models. Turns nothing on.
    public func check(address: String, key: String) async {}
    /// The address or key was edited, so the models shown belong to something else.
    public func dropCheck() {}
    /// Saves the server that was just checked.
    public func turnOn(model: String) async {}
    public func turnOff() async {}
}
