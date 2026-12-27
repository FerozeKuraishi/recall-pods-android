import Foundation
import Observation
import RecallRules

/// Which downloads may go. Android's rules, but automatic cleanup starts off (IOS-ADR-011).
public struct CleanupSettings: Equatable, Sendable {
    public var automatic = false
    public var deletePlayed = true
    public var playedAfterDays = 1
    public var deleteOutsideLatest = true
    /// Nil turns this rule off.
    public var downloadedBeforeDays: Int?
    public init() {}
}

/// A file that the rules would remove, exactly as the listener saw it. If anything differs later, it isn't approved.
public struct CleanupCandidate: Identifiable, Equatable, Sendable {
    public var id: Int64
    public var title: String
    public var showTitle: String
    public var reason: String
    public var key: String
    public var bytes: Int64
    public var modifiedAt: Int64
}

public struct CleanupResult: Equatable, Sendable {
    public var removed = 0
    /// Changed, protected or loaded since they were shown.
    public var skipped = 0
    public var failed = 0

    public var message: String { "" }
}

extension LibraryStore {
    public func cleanupSettings() throws -> CleanupSettings { CleanupSettings() }

    public func setCleanupSettings(_ new: CleanupSettings) throws {}

    /// Protected episodes are skipped by cleanup. The listener can still remove them.
    public func setKept(_ episodeId: Int64, _ kept: Bool) throws {}

    public func keptEpisodes() throws -> Set<Int64> { [] }

    /// Whether cleanup looks at this show at all.
    public func setAutoDelete(showId: Int64, _ on: Bool) throws {}

    /// What the rules would remove now, oldest episode first. Removes nothing.
    public func cleanupCandidates(_ files: MediaFiles, now: Int64) throws -> [CleanupCandidate] { [] }

    /// Removes the approved files that are still candidates and still the same.
    public func clean(_ approved: [CleanupCandidate], files: MediaFiles, now: Int64) throws -> CleanupResult { CleanupResult() }
}

/// Cleanup for the screens.
@MainActor
@Observable
public final class Cleanup {
    public private(set) var settings = CleanupSettings()
    public private(set) var candidates: [CleanupCandidate] = []
    public private(set) var protected: Set<Int64> = []
    public private(set) var isBusy = false

    /// `onFinish` runs after files or a show's choice changed, so the other screens can read the library again.
    public init(store: LibraryStore, files: MediaFiles, now: @escaping @Sendable () -> Int64, onFinish: @escaping @MainActor () async -> Void) {
    }

    /// Reads the rules and works out the candidates. Removes nothing.
    public func refresh() async {}

    /// The app came to the front. The only moment when files are removed without asking, and only if the listener chose that.
    public func appOpened() async {}

    public func set(_ new: CleanupSettings) async {}

    public func remove(_ approved: [CleanupCandidate]) async -> CleanupResult { CleanupResult() }

    public func setProtected(_ episodeId: Int64, _ on: Bool) async {}

    public func setIncluded(_ showId: Int64, _ on: Bool) async {}
}
