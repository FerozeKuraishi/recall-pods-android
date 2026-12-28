import RecallRules

public enum LibraryError: Error, Equatable {
    /// The file can't be opened or isn't a library. It is left as it was.
    case cannotOpen
    /// A newer version of the app wrote this library. It is left as it was.
    case madeByNewerVersion
    /// SQLite's result code. Never carries SQLite's message: it can quote titles and links.
    case database(Int32)
    case showNotFound
    case invalidEpisodeCount
    case episodeLoaded
    case hasDownloads
    case episodeNotFound
    case alreadyDownloaded
    /// The download was cancelled or replaced. Its late news must change nothing.
    case staleTransfer
    case incompleteFile
    /// The audio file couldn't be deleted. The episode still points to it.
    case cannotRemove
}

/// The saved library: followed shows and their episodes. One writer, one file.
public actor LibraryStore {
    static let schemaVersion: Int64 = 4
    let db: Database
    /// In the player, also while paused. Its audio and its show can't be removed (IOS-ADR-010).
    var loadedEpisode: Int64?

    public init(path: String) throws {
        let db: Database
        do { db = try Database(path: path) } catch { throw LibraryError.cannotOpen }
        let version: Int64
        // The first read is what notices a damaged file.
        do { version = try db.number("PRAGMA user_version") } catch { throw LibraryError.cannotOpen }
        guard version <= Self.schemaVersion else { throw LibraryError.madeByNewerVersion }
        try db.run("PRAGMA foreign_keys=ON")
        if version < 1 {
            try db.transaction {
                for statement in Self.version1 { try db.run(statement) }
                try db.run("PRAGMA user_version=1")
            }
        }
        if version < 2 {
            try db.transaction {
                for statement in Self.version2 { try db.run(statement) }
                try db.run("PRAGMA user_version=2")
            }
        }
        if version < 3 {
            try db.transaction {
                for statement in Self.version3 { try db.run(statement) }
                try db.run("PRAGMA user_version=3")
            }
        }
        if version < 4 {
            try db.transaction {
                try db.run("ALTER TABLE episodes ADD COLUMN summary_model TEXT")
                try db.run("PRAGMA user_version=4")
            }
        }
        self.db = db
    }

    // Columns are described in specs/ios/data-schema.okf.md. Later features add their tables in a new version.
    private static let version1 = [
        """
        CREATE TABLE shows(
            id INTEGER PRIMARY KEY, title TEXT NOT NULL, author TEXT NOT NULL DEFAULT '',
            feed_url TEXT NOT NULL UNIQUE, art_url TEXT,
            keep_latest INTEGER NOT NULL DEFAULT 3, auto_delete INTEGER NOT NULL DEFAULT 1,
            added_at INTEGER NOT NULL)
        """,
        """
        CREATE TABLE episodes(
            id INTEGER PRIMARY KEY, show_id INTEGER NOT NULL REFERENCES shows(id) ON DELETE CASCADE,
            guid TEXT NOT NULL, title TEXT NOT NULL, pub_ts INTEGER NOT NULL, audio_url TEXT NOT NULL,
            duration_s INTEGER NOT NULL DEFAULT 0, description TEXT NOT NULL DEFAULT '',
            art_url TEXT, transcript_url TEXT,
            played INTEGER NOT NULL DEFAULT 0, played_at INTEGER, position_ms INTEGER NOT NULL DEFAULT 0,
            kept INTEGER NOT NULL DEFAULT 0, audio_key TEXT, downloaded_at INTEGER,
            auto_download_blocked INTEGER NOT NULL DEFAULT 0,
            text_source TEXT NOT NULL DEFAULT 'NONE', text_revision INTEGER NOT NULL DEFAULT 0, summary TEXT,
            UNIQUE(show_id, guid))
        """,
        "CREATE INDEX idx_episodes_show ON episodes(show_id, pub_ts DESC, id DESC)",
        "CREATE TABLE id_counters(name TEXT PRIMARY KEY, last_id INTEGER NOT NULL)",
    ]

    private static let version2 = [
        """
        CREATE TABLE transfers(
            kind TEXT NOT NULL, owner_id INTEGER NOT NULL, generation INTEGER NOT NULL UNIQUE, phase TEXT NOT NULL,
            bytes INTEGER NOT NULL DEFAULT 0, validator TEXT, attempts INTEGER NOT NULL DEFAULT 0, wait_code TEXT,
            PRIMARY KEY(kind, owner_id))
        """,
        "CREATE TABLE settings(name TEXT PRIMARY KEY, value TEXT NOT NULL)",
    ]

    private static let version3 = [
        // AUTOINCREMENT, so that a search result can never point to newer text that took over its number.
        """
        CREATE TABLE chunks(
            id INTEGER PRIMARY KEY AUTOINCREMENT, episode_id INTEGER NOT NULL REFERENCES episodes(id) ON DELETE CASCADE,
            start_s REAL NOT NULL, text TEXT NOT NULL)
        """,
        "CREATE INDEX idx_chunks_episode ON chunks(episode_id, id)",
    ]

    // MARK: - Shows

    /// Saves a show and its episodes together. Following a known address refreshes it and keeps the listener's settings.
    @discardableResult
    public func follow(feedUrl: String, feed: ParsedFeed, keepLatest: Int = 3, now: Int64) throws -> Int64 {
        try checkCount(keepLatest)
        return try db.transaction {
            let known = try db.rows("SELECT id FROM shows WHERE feed_url=?", [.text(feedUrl)]) { $0.int(0) }
            if let id = known.first {
                try save(feed.episodes, showId: id)
                return id
            }
            let id = try newId("shows")
            try db.run(
                "INSERT INTO shows(id,title,author,feed_url,art_url,keep_latest,added_at) VALUES(?,?,?,?,?,?,?)",
                [.int(id), .text(feed.title), .text(feed.author), .text(feedUrl), .optional(feed.artUrl), .int(Int64(keepLatest)), .int(now)])
            try save(feed.episodes, showId: id)
            return id
        }
    }

    /// Returns how many episodes are new. Episodes that left the feed stay in the library.
    @discardableResult
    public func refresh(showId: Int64, feed: ParsedFeed) throws -> Int {
        try db.transaction {
            try checkShow(showId)
            return try save(feed.episodes, showId: showId)
        }
    }

    public func shows() throws -> [Show] {
        try db.rows("SELECT id,title,author,feed_url,art_url,keep_latest,auto_delete FROM shows ORDER BY title COLLATE NOCASE, id") {
            Show(id: $0.int(0), title: $0.text(1), author: $0.text(2), feedUrl: $0.text(3), artUrl: $0.optionalText(4),
                 keepLatest: Int($0.int(5)), autoDelete: $0.int(6) == 1)
        }
    }

    public func setKeepLatest(showId: Int64, count: Int) throws {
        try checkCount(count)
        try checkShow(showId)
        try db.run("UPDATE shows SET keep_latest=? WHERE id=?", [.int(Int64(count)), .int(showId)])
    }

    /// Removes a show and its episodes. Audio must be deleted first, so a file is never left without an owner.
    public func unfollow(showId: Int64) throws {
        try db.transaction {
            try checkShow(showId)
            if let loadedEpisode, try db.number("SELECT COUNT(*) FROM episodes WHERE id=? AND show_id=?", [.int(loadedEpisode), .int(showId)]) > 0 {
                throw LibraryError.episodeLoaded
            }
            guard try db.number("SELECT COUNT(*) FROM episodes WHERE show_id=? AND audio_key IS NOT NULL", [.int(showId)]) == 0 else {
                throw LibraryError.hasDownloads
            }
            try db.run("DELETE FROM transfers WHERE kind='audio' AND owner_id IN (SELECT id FROM episodes WHERE show_id=?)", [.int(showId)])
            try db.run("DELETE FROM shows WHERE id=?", [.int(showId)])
        }
    }

    // MARK: - Episodes

    public func episodes(showId: Int64) throws -> [Episode] {
        try db.rows("SELECT \(Self.episodeColumns) FROM episodes WHERE show_id=? ORDER BY pub_ts DESC, id DESC", [.int(showId)], Self.episode)
    }

    func episode(_ id: Int64) throws -> Episode? {
        try db.rows("SELECT \(Self.episodeColumns) FROM episodes WHERE id=?", [.int(id)], Self.episode).first
    }

    /// The home screen: what is on the phone or wanted next, newest first. Uses the retention rule itself (IOS-ADR-008).
    public func latest(now: Int64) throws -> [Episode] {
        var found: [Episode] = []
        for show in try shows() {
            let (states, wanted) = try wanted(by: show, now: now)
            for id in states.filter(\.downloaded).map(\.id) + wanted {
                if let episode = try episode(id) { found.append(episode) }
            }
        }
        return found.sorted { ($0.pubTs, $0.id) > ($1.pubTs, $1.id) }
    }

    /// The show's episodes, and the IDs that the retention rule would download.
    func wanted(by show: Show, now: Int64) throws -> (states: [EpisodeState], download: [Int64]) {
        let states = try db.rows(
            "SELECT id,pub_ts,audio_key IS NOT NULL,played,auto_download_blocked FROM episodes WHERE show_id=?", [.int(show.id)]
        ) {
            EpisodeState(id: $0.int(0), pubTs: $0.int(1), downloaded: $0.int(2) == 1, played: $0.int(3) == 1, playedAt: nil,
                         kept: false, autoDownloadBlocked: $0.int(4) == 1)
        }
        // Nothing is deleted here, so the cleanup inputs don't matter.
        return (states, Retention.plan(episodes: states, keepLatest: show.keepLatest, autoDelete: false, graceMs: 0, now: now).download)
    }

    private static let episodeColumns =
        "id,show_id,guid,title,pub_ts,audio_url,duration_s,description,art_url,transcript_url,played,position_ms,kept,audio_key IS NOT NULL"

    private static func episode(_ row: Database.Row) -> Episode {
        Episode(
            id: row.int(0), showId: row.int(1), guid: row.text(2), title: row.text(3), pubTs: row.int(4), audioUrl: row.text(5),
            durationS: Int(row.int(6)), description: row.text(7), artUrl: row.optionalText(8), transcriptUrl: row.optionalText(9),
            played: row.int(10) == 1, positionMs: row.int(11), kept: row.int(12) == 1, downloaded: row.int(13) == 1)
    }

    /// A known episode keeps its ID and listening state, but follows the feed when its audio or transcript moves.
    @discardableResult
    private func save(_ episodes: [ParsedEpisode], showId: Int64) throws -> Int {
        var added = 0
        for e in episodes {
            let known = try db.number("SELECT COUNT(*) FROM episodes WHERE show_id=? AND guid=?", [.int(showId), .text(e.guid)]) > 0
            if known {
                // A download of the old address must not end up as the new address's audio.
                try db.run(
                    "DELETE FROM transfers WHERE kind='audio' AND owner_id IN (SELECT id FROM episodes WHERE show_id=? AND guid=? AND audio_url<>?)",
                    [.int(showId), .text(e.guid), .text(e.audioUrl)])
                try db.run(
                    "UPDATE episodes SET audio_url=?, transcript_url=? WHERE show_id=? AND guid=?",
                    [.text(e.audioUrl), .optional(e.transcriptUrl), .int(showId), .text(e.guid)])
            } else {
                try db.run(
                    """
                    INSERT INTO episodes(id,show_id,guid,title,pub_ts,audio_url,duration_s,description,art_url,transcript_url)
                    VALUES(?,?,?,?,?,?,?,?,?,?)
                    """,
                    [.int(try newId("episodes")), .int(showId), .text(e.guid), .text(e.title), .int(e.pubTs), .text(e.audioUrl),
                     .int(Int64(e.durationS)), .text(e.description), .optional(e.artUrl), .optional(e.transcriptUrl)])
                added += 1
            }
        }
        return added
    }

    // MARK: - Checks

    /// An ID above every one handed out before, so files, positions and summaries can't move to another episode.
    func newId(_ table: String, column: String = "id") throws -> Int64 {
        let last = max(try db.number("SELECT IFNULL(MAX(last_id),0) FROM id_counters WHERE name=?", [.text(table)]),
                       try db.number("SELECT IFNULL(MAX(\(column)),0) FROM \(table)"), 0)
        guard last < Int64.max else { throw LibraryError.database(Database.full) }
        try db.run("INSERT OR REPLACE INTO id_counters(name,last_id) VALUES(?,?)", [.text(table), .int(last + 1)])
        return last + 1
    }

    private func checkShow(_ id: Int64) throws {
        guard try db.number("SELECT COUNT(*) FROM shows WHERE id=?", [.int(id)]) > 0 else { throw LibraryError.showNotFound }
    }

    private func checkCount(_ count: Int) throws {
        guard count > 0 || count == Retention.allEpisodes else { throw LibraryError.invalidEpisodeCount }
    }

    // For tests, which set up states that no screen can produce yet.
    func execute(_ sql: String) throws { try db.run(sql) }
    func number(_ sql: String) throws -> Int64 { try db.number(sql) }
}
