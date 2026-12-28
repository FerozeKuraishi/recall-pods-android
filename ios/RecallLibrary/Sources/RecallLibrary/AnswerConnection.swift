import Foundation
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
    func serverChoice() throws -> ServerChoice? {
        let saved = Dictionary(uniqueKeysWithValues: try db.rows("SELECT name,value FROM settings WHERE name LIKE 'ai_%'") { ($0.text(0), $0.text(1)) })
        guard let address = saved["ai_address"].flatMap({ try? ServerAddress($0) }), let model = saved["ai_model"], !model.isEmpty,
              let needsKey = saved["ai_needs_key"] else { return nil }
        return ServerChoice(address: address, model: model, needsKey: needsKey != "0")
    }

    func setServerChoice(_ choice: ServerChoice?) throws {
        try db.transaction {
            try db.run("DELETE FROM settings WHERE name LIKE 'ai_%'")
            guard let choice else { return }
            for (name, value) in [("ai_address", choice.address.base), ("ai_model", choice.model), ("ai_needs_key", choice.needsKey ? "1" : "0")] {
                try db.run("INSERT INTO settings(name,value) VALUES(?,?)", [.text(name), .text(value)])
            }
        }
    }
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

    @ObservationIgnored private let store: LibraryStore
    @ObservationIgnored private let server: any AnswerServing
    @ObservationIgnored private let secrets: any SecretStoring
    /// What the models on the screen belong to.
    @ObservationIgnored private var checked: ServerAccess?
    /// Counts checks and changes. News about an older one is dropped.
    @ObservationIgnored private var number = 0

    public init(store: LibraryStore, server: any AnswerServing, secrets: any SecretStoring) {
        self.store = store
        self.server = server
        self.secrets = secrets
    }

    /// Reads the saved choice. No network.
    public func load() async {
        let saved: ServerChoice?
        do { saved = try await store.serverChoice() } catch { return set(.off) } // unreadable, so nothing is deleted either
        guard let choice = saved else {
            // Keys outlive the app when it is deleted. Without a server they are no permission (IOS-ADR-014).
            try? secrets.deleteAll()
            return set(.off)
        }
        set(choice.needsKey && savedKey(choice) == nil ? .keyMissing(choice) : .on(choice))
    }

    private func set(_ new: State) {
        guard new != state else { return }
        state = new
        onChange?()
    }

    private func savedKey(_ choice: ServerChoice) -> String? { (try? secrets.key(for: choice.address.origin)) ?? nil }

    /// Nil when AI is off. Throws `AnswerError.keyMissing` rather than sending without the key.
    func access() throws -> (access: ServerAccess, model: String)? {
        switch state {
        case .off: return nil
        case .keyMissing: throw AnswerError.keyMissing
        case .on(let choice):
            guard choice.needsKey else { return (ServerAccess(address: choice.address), choice.model) }
            guard let key = savedKey(choice) else { throw AnswerError.keyMissing }
            return (ServerAccess(address: choice.address, key: key), choice.model)
        }
    }

    /// Asks the server for its models. Turns nothing on.
    public func check(address: String, key: String) async {
        dropCheck()
        let mine = number, access: ServerAccess
        do { access = ServerAccess(address: try ServerAddress(address), key: try Self.key(key)) } catch {
            return check = (error as? ServerAddressError).map(Check.badAddress) ?? .badKey
        }
        check = .checking
        let result: Check
        do { result = .models(try await server.models(access)) } catch is CancellationError { result = .idle } catch {
            result = .failed(error as? AnswerError ?? .unreachable)
        }
        guard mine == number else { return }
        checked = access
        check = result
    }

    private struct BadKey: Error {}

    /// Only plain visible letters, because the key becomes part of a request header.
    private static func key(_ typed: String) throws -> String? {
        let key = typed.trimmingCharacters(in: .whitespacesAndNewlines)
        guard key.utf8.count <= 4096, key.utf8.allSatisfy({ (0x21...0x7E).contains($0) }) else { throw BadKey() }
        return key.isEmpty ? nil : key
    }

    /// The address or key was edited, so the models shown belong to something else.
    public func dropCheck() {
        number += 1
        checked = nil
        check = .idle
    }

    /// Saves the server that was just checked.
    public func turnOn(model: String) async {
        guard case .models(let models) = check, models.contains(model), let access = checked else { return }
        dropCheck()
        let choice = ServerChoice(address: access.address, model: model, needsKey: access.key != nil)
        set(.off) // the old server's answer stops before anything is replaced
        do {
            // In this order a crash leaves AI off, never a new server with an old key.
            try await store.setServerChoice(nil)
            if let key = access.key { try secrets.save(key, for: access.address.origin) } else { try secrets.deleteAll() }
            try await store.setServerChoice(choice)
            set(.on(choice))
        } catch { check = .notSaved }
    }

    public func turnOff() async {
        dropCheck()
        set(.off)
        do {
            try await store.setServerChoice(nil)
            try secrets.deleteAll()
        } catch { check = .notSaved }
    }
}
