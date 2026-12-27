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

    public static let playedDays = [1, 7, 30]
    public static let downloadDays = [7, 30, 90]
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

    public var message: String {
        var parts = [removed == 0 ? "Nothing was removed." : "Removed \(removed) download\(removed == 1 ? "" : "s")."]
        if skipped > 0 { parts.append(skipped == 1 ? "1 was skipped because it changed." : "\(skipped) were skipped because they changed.") }
        if failed > 0 { parts.append("\(failed) couldn't be removed. Try again.") }
        return parts.joined(separator: " ")
    }
}

extension LibraryStore {
    /// A missing or damaged value falls back to the default, never to a stricter rule.
    public func cleanupSettings() throws -> CleanupSettings {
        let saved = Dictionary(uniqueKeysWithValues: try db.rows("SELECT name,value FROM settings WHERE name LIKE 'cleanup_%'") { ($0.text(0), $0.text(1)) })
        func number(_ name: String, in allowed: [Int]) -> Int? { saved[name].flatMap { Int($0) }.flatMap { allowed.contains($0) ? $0 : nil } }
        var settings = CleanupSettings()
        settings.automatic = saved["cleanup_automatic"] == "1"
        settings.deletePlayed = saved["cleanup_played"] != "0"
        settings.playedAfterDays = number("cleanup_played_days", in: CleanupSettings.playedDays) ?? settings.playedAfterDays
        settings.deleteOutsideLatest = saved["cleanup_outside"] != "0"
        settings.downloadedBeforeDays = number("cleanup_download_days", in: CleanupSettings.downloadDays)
        return settings
    }

    public func setCleanupSettings(_ new: CleanupSettings) throws {
        let values = [
            "cleanup_automatic": new.automatic ? "1" : "0", "cleanup_played": new.deletePlayed ? "1" : "0",
            "cleanup_played_days": "\(new.playedAfterDays)", "cleanup_outside": new.deleteOutsideLatest ? "1" : "0",
            "cleanup_download_days": new.downloadedBeforeDays.map { "\($0)" } ?? "never",
        ]
        try db.transaction {
            for (name, value) in values { try db.run("INSERT OR REPLACE INTO settings(name,value) VALUES(?,?)", [.text(name), .text(value)]) }
        }
    }

    /// Protected episodes are skipped by cleanup. The listener can still remove them.
    public func setKept(_ episodeId: Int64, _ kept: Bool) throws {
        try db.run("UPDATE episodes SET kept=? WHERE id=?", [.int(kept ? 1 : 0), .int(episodeId)])
    }

    public func keptEpisodes() throws -> Set<Int64> {
        Set(try db.rows("SELECT id FROM episodes WHERE kept=1") { $0.int(0) })
    }

    /// Whether cleanup looks at this show at all.
    public func setAutoDelete(showId: Int64, _ on: Bool) throws {
        try db.run("UPDATE shows SET auto_delete=? WHERE id=?", [.int(on ? 1 : 0), .int(showId)])
    }

    /// What the rules would remove now, oldest episode first. Removes nothing.
    public func cleanupCandidates(_ files: MediaFiles, now: Int64) throws -> [CleanupCandidate] {
        let settings = try cleanupSettings()
        var found: [(pubTs: Int64, candidate: CleanupCandidate)] = []
        for show in try shows() {
            let states = try db.rows(
                "SELECT id,pub_ts,audio_key IS NOT NULL,played,played_at,kept,downloaded_at FROM episodes WHERE show_id=?", [.int(show.id)]
            ) {
                EpisodeState(id: $0.int(0), pubTs: $0.int(1), downloaded: $0.int(2) == 1, played: $0.int(3) == 1,
                             playedAt: $0.optionalInt(4), kept: $0.int(5) == 1, downloadedAt: $0.optionalInt(6))
            }
            func plan(played: Bool, outside: Bool, days: Int?) -> Set<Int64> {
                Set(Retention.plan(
                    episodes: states, keepLatest: show.keepLatest, autoDelete: show.autoDelete,
                    graceMs: Int64(settings.playedAfterDays) * Retention.dayMs, now: now, deletePlayed: played, deleteOutsideLatest: outside,
                    downloadedBeforeDays: days, protectedIds: loadedEpisode.map { [$0] } ?? []).delete)
            }
            // Each rule alone, to say which one matched.
            let played = plan(played: settings.deletePlayed, outside: false, days: nil)
            let outside = plan(played: false, outside: settings.deleteOutsideLatest, days: nil)
            for id in plan(played: settings.deletePlayed, outside: settings.deleteOutsideLatest, days: settings.downloadedBeforeDays) {
                guard let row = try db.rows("SELECT title,pub_ts,audio_key FROM episodes WHERE id=?", [.int(id)], {
                    (title: $0.text(0), pubTs: $0.int(1), key: $0.optionalText(2))
                }).first, let key = row.key, let file = files.audio(key), let facts = files.facts(file) else { continue }
                let reason = played.contains(id) ? "Played"
                    : outside.contains(id) ? "Beyond the newest \(show.keepLatest)"
                    : "Downloaded \(settings.downloadedBeforeDays ?? 0) days ago or earlier"
                found.append((row.pubTs, CleanupCandidate(id: id, title: row.title, showTitle: show.title, reason: reason, key: key,
                                                          bytes: facts.bytes, modifiedAt: facts.modifiedAt)))
            }
        }
        return found.sorted { ($0.pubTs, $0.candidate.id) < ($1.pubTs, $1.candidate.id) }.map(\.candidate)
    }

    /// Removes the approved files that are still candidates and still the same.
    /// Nothing else can happen in the store between this check and the removal.
    public func clean(_ approved: [CleanupCandidate], files: MediaFiles, now: Int64) throws -> CleanupResult {
        let current = try cleanupCandidates(files, now: now)
        var result = CleanupResult()
        for candidate in approved {
            guard current.contains(where: { $0.isSameFile(as: candidate) }) else {
                result.skipped += 1
                continue
            }
            do {
                try removeDownload(candidate.id, files: files)
                result.removed += 1
            } catch { result.failed += 1 }
        }
        return result
    }
}

extension CleanupCandidate {
    /// A renamed show or another reason doesn't matter. The file does.
    func isSameFile(as other: Self) -> Bool {
        id == other.id && key == other.key && bytes == other.bytes && modifiedAt == other.modifiedAt
    }
}

/// Cleanup for the screens.
@MainActor
@Observable
public final class Cleanup {
    public private(set) var settings = CleanupSettings()
    public private(set) var candidates: [CleanupCandidate] = []
    public private(set) var protected: Set<Int64> = []
    public private(set) var isBusy = false

    @ObservationIgnored private let store: LibraryStore
    @ObservationIgnored private let files: MediaFiles
    @ObservationIgnored private let now: @Sendable () -> Int64
    @ObservationIgnored private let onFinish: @MainActor () async -> Void

    /// `onFinish` runs after files or a show's choice changed, so the other screens can read the library again.
    public init(store: LibraryStore, files: MediaFiles, now: @escaping @Sendable () -> Int64, onFinish: @escaping @MainActor () async -> Void) {
        self.store = store
        self.files = files
        self.now = now
        self.onFinish = onFinish
    }

    /// Reads the rules and works out the candidates. Removes nothing.
    public func refresh() async {
        settings = (try? await store.cleanupSettings()) ?? settings
        protected = (try? await store.keptEpisodes()) ?? protected
        candidates = (try? await store.cleanupCandidates(files, now: now())) ?? []
    }

    /// The app came to the front. The only moment when files are removed without asking, and only if the listener chose that.
    public func appOpened() async {
        await refresh()
        // Read again: `settings` keeps its old value when the library can't be read.
        guard !candidates.isEmpty, (try? await store.cleanupSettings())?.automatic == true else { return }
        _ = await remove(candidates)
    }

    public func set(_ new: CleanupSettings) async {
        try? await store.setCleanupSettings(new)
        await refresh()
    }

    public func remove(_ approved: [CleanupCandidate]) async -> CleanupResult {
        guard !isBusy else { return CleanupResult(skipped: approved.count) }
        isBusy = true
        defer { isBusy = false }
        let result = (try? await store.clean(approved, files: files, now: now())) ?? CleanupResult(failed: approved.count)
        await refresh()
        await onFinish()
        return result
    }

    public func setProtected(_ episodeId: Int64, _ on: Bool) async {
        try? await store.setKept(episodeId, on)
        await refresh()
    }

    public func setIncluded(_ showId: Int64, _ on: Bool) async {
        try? await store.setAutoDelete(showId: showId, on)
        await refresh()
        await onFinish()
    }
}
