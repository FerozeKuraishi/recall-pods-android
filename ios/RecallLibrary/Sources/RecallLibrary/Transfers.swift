import RecallRules

/// One saved audio download. `generation` is never reused, so a late reply can't touch a newer download.
public struct Transfer: Equatable, Sendable {
    public enum Phase: String, Sendable {
        case queued, downloading, waiting, failed
        /// The listener cancelled it. Kept so that it isn't downloaded again by itself.
        case cancelled
        /// All bytes have arrived and the file is being moved into place.
        case promoting
    }
    /// Why a download waits. Saved as text, and never counts as a failure.
    public enum Wait: String, Sendable { case wifi, connection, appClosed }

    public var episodeId: Int64
    public var generation: Int64
    public var phase: Phase
    public var bytes: Int64
    /// The server's strong validator, needed to resume.
    public var validator: String?
    public var attempts: Int
    public var wait: Wait?
}

extension LibraryStore {
    /// In the order they were asked for.
    public func transfers() throws -> [Transfer] {
        try db.rows("""
            SELECT owner_id,generation,phase,bytes,validator,attempts,wait_code FROM transfers WHERE kind='audio' ORDER BY generation
            """) {
            Transfer(episodeId: $0.int(0), generation: $0.int(1), phase: Transfer.Phase(rawValue: $0.text(2)) ?? .failed, bytes: $0.int(3),
                     validator: $0.optionalText(4), attempts: Int($0.int(5)), wait: $0.optionalText(6).flatMap(Transfer.Wait.init))
        }
    }

    /// Asks for an episode's audio. Asking again returns the same download, or restarts one that waits, failed or was cancelled.
    @discardableResult
    public func queueDownload(_ episodeId: Int64) throws -> Transfer {
        try db.transaction {
            guard let hasAudio = try db.rows("SELECT audio_key IS NOT NULL FROM episodes WHERE id=?", [.int(episodeId)], { $0.int(0) == 1 }).first
            else { throw LibraryError.episodeNotFound }
            guard !hasAudio else { throw LibraryError.alreadyDownloaded }
            if let known = try transfers().first(where: { $0.episodeId == episodeId }) {
                if [.waiting, .failed, .cancelled].contains(known.phase) {
                    try change(known.generation, "phase='queued', wait_code=NULL")
                }
            } else {
                let generation = try newId("transfers", column: "generation")
                try db.run("INSERT INTO transfers(kind,owner_id,generation,phase) VALUES('audio',?,?,'queued')", [.int(episodeId), .int(generation)])
            }
            guard let saved = try transfers().first(where: { $0.episodeId == episodeId }) else { throw LibraryError.staleTransfer }
            return saved
        }
    }

    /// Read from the episode at the start of each try, because a feed can move its audio.
    func audioAddress(_ generation: Int64) throws -> String {
        guard let address = try db.rows("SELECT e.audio_url FROM transfers t JOIN episodes e ON e.id=t.owner_id WHERE t.kind='audio' AND t.generation=?",
                                        [.int(generation)], { $0.text(0) }).first else { throw LibraryError.staleTransfer }
        return address
    }

    public func recordProgress(_ generation: Int64, bytes: Int64, validator: String?) throws {
        try change(generation, "phase='downloading', wait_code=NULL, bytes=?, validator=?", [.int(bytes), .optional(validator)])
    }

    public func wait(_ generation: Int64, for reason: Transfer.Wait) throws {
        try change(generation, "phase='waiting', wait_code=?", [.text(reason.rawValue)])
    }

    public func fail(_ generation: Int64) throws {
        try change(generation, "phase='failed', wait_code=NULL, attempts=attempts+1")
    }

    /// Remembers that the listener doesn't want it. A new number makes late news about the old try stale.
    /// The partial file is removed by whoever is writing it, or at the next launch.
    public func cancelDownload(_ episodeId: Int64) throws {
        try db.transaction {
            guard let known = try transfers().first(where: { $0.episodeId == episodeId }) else { return }
            let generation = try newId("transfers", column: "generation")
            try db.run("DELETE FROM transfers WHERE generation=?", [.int(known.generation)])
            try db.run("INSERT INTO transfers(kind,owner_id,generation,phase) VALUES('audio',?,?,'cancelled')", [.int(episodeId), .int(generation)])
        }
    }

    /// Episodes the retention rule wants that have no download yet, newest first.
    public func wantedDownloads(now: Int64) throws -> [Int64] {
        let asked = Set(try transfers().map(\.episodeId))
        var found: [EpisodeState] = []
        for show in try shows() {
            let (states, download) = try wanted(by: show, now: now)
            found += states.filter { download.contains($0.id) && !asked.contains($0.id) }
        }
        return found.sorted { ($0.pubTs, $0.id) > ($1.pubTs, $1.id) }.map(\.id)
    }

    /// On unless the listener turned it off.
    public func wifiOnly() throws -> Bool {
        try db.rows("SELECT value FROM settings WHERE name='wifi_only'") { $0.text(0) }.first != "0"
    }

    public func setWifiOnly(_ on: Bool) throws {
        try db.run("INSERT OR REPLACE INTO settings(name,value) VALUES('wifi_only',?)", [.text(on ? "1" : "0")])
    }

    /// Changes one download, or throws when it no longer exists. `columns` is always written in this package.
    func change(_ generation: Int64, _ columns: String, _ values: [Database.Value] = []) throws {
        guard try db.number("SELECT COUNT(*) FROM transfers WHERE generation=?", [.int(generation)]) > 0 else { throw LibraryError.staleTransfer }
        try db.run("UPDATE transfers SET \(columns) WHERE generation=?", values + [.int(generation)])
    }
}
