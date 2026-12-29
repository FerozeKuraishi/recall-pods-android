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
    public func load() async {
        hasFailed = false
        do {
            shows = try await store.exportShows()
            picked = Set(shows.filter { $0.check == .ready }.map(\.id))
        } catch {
            shows = []
            picked = []
            hasFailed = true
        }
    }

    public func toggle(_ id: Int64) {
        guard let show = shows.first(where: { $0.id == id }), show.check != .hasPassword else { return }
        if picked.remove(id) == nil { picked.insert(id) }
    }

    /// The whole file, only in memory. Nil when it can't be made.
    public func file() async -> Data? {
        hasFailed = false
        do { return try await store.snapshot(of: picked).json() } catch {
            hasFailed = true
            return nil
        }
    }
}

extension LibraryStore {
    func exportShows() throws -> [ExportShow] {
        try db.transaction {
            try shows().map { show in
                let ids = try db.rows("SELECT guid,guid=audio_url,summary IS NOT NULL FROM episodes WHERE show_id=?", [.int(show.id)]) {
                    (check: ExportCheck.of($0.text(0)), isAudioAddress: $0.int(1) == 1, hasSummary: $0.int(2) == 1)
                }
                let kept = ids.filter { $0.check != .hasPassword }
                var check = ExportCheck.of(show.feedUrl)
                // Many public IDs are web addresses with a query. Only one that is really the audio address can hold a key.
                if check == .ready, kept.contains(where: { $0.isAudioAddress && $0.check == .mayBePrivate }) { check = .mayBePrivate }
                return ExportShow(id: show.id, title: show.title, episodes: kept.count, summaries: kept.filter(\.hasSummary).count,
                                  leftOut: ids.count - kept.count, check: check)
            }
        }
    }

    /// One moment of the library. Addresses with a password are left out, whatever was asked for.
    func snapshot(of showIds: Set<Int64>) throws -> LibrarySnapshot {
        try db.transaction {
            let rules = try cleanupSettings()
            return LibrarySnapshot(
                settings: .init(wifiOnly: try wifiOnly(), cleanupEnabled: rules.automatic, playedAfterDays: rules.playedAfterDays,
                                deletePlayed: rules.deletePlayed, deleteOutsideLatest: rules.deleteOutsideLatest,
                                downloadedBeforeDays: rules.downloadedBeforeDays, deleteUnfinished: false),
                shows: try shows().filter { showIds.contains($0.id) && ExportCheck.of($0.feedUrl) != .hasPassword }.map { show in
                    let episodes = try db.rows(
                        "SELECT guid,title,position_ms,played,played_at,kept,auto_download_blocked,summary,summary_model FROM episodes WHERE show_id=?",
                        [.int(show.id)]
                    ) {
                        LibrarySnapshot.SavedEpisode(
                            guid: $0.text(0), title: $0.text(1), positionMs: $0.int(2), played: $0.int(3) == 1, playedAtMs: $0.optionalInt(4),
                            kept: $0.int(5) == 1, autoDownloadBlocked: $0.int(6) == 1, summary: $0.optionalText(7), summaryModel: $0.optionalText(8))
                    }
                    return .init(feed: show.feedUrl, title: show.title, keepLatest: show.keepLatest, autoDelete: show.autoDelete,
                                 episodes: episodes.filter { ExportCheck.of($0.guid) != .hasPassword })
                })
        }
    }
}
