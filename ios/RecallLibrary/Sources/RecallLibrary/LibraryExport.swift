import Foundation
import Observation

/// A show as the listener sees it before an export.
public struct ExportShow: Identifiable, Equatable, Sendable {
    public var id: Int64
    public var title: String
    public var episodes: Int
    public var summaries: Int
    /// Episodes whose ID holds a password. They are never exported.
    public var leftOut: Int
    public var check: ExportCheck
}

/// Makes the export file from the shows the listener picked (IOS-ADR-017).
@MainActor
@Observable
public final class LibraryExport {
    public private(set) var shows: [ExportShow] = []
    public private(set) var picked: Set<Int64> = []
    public private(set) var hasFailed = false
    private let store: LibraryStore

    public init(store: LibraryStore) { self.store = store }

    /// Reads the shows again and picks those without a warning.
    public func load() async {}

    public func toggle(_ id: Int64) {}

    /// The whole file, only in memory. Nil when it can't be made.
    public func file() async -> Data? { nil }
}

extension LibraryStore {
    func snapshot(of showIds: Set<Int64>) throws -> LibrarySnapshot { throw LibraryError.showNotFound }
}
