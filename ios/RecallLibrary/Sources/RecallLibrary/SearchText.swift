import RecallRules

/// Where an episode's searchable text comes from.
public enum TextSource: String, Sendable {
    case none = "NONE", showNotes = "SHOW_NOTES", transcript = "FEED_TRANSCRIPT"

    public var label: String {
        switch self {
        case .none: "No text"
        case .showNotes: "Show notes"
        case .transcript: "Transcript"
        }
    }
}

/// One passage that matches, as it was when the listener searched.
public struct SearchHit: Identifiable, Equatable, Sendable {
    public var id: Int64
    public var episode: Episode
    public var showTitle: String
    public var source: TextSource
    /// Where the passage begins, or nil when its text has no times.
    public var startMs: Int64?
    /// The words around the match.
    public var excerpt: String
    /// Changes whenever the episode's text does.
    var revision: Int64
}

extension LibraryStore {
    static let pageSize = 2000
    public static let maxHits = 5

    // MARK: - Saving text

    /// Makes the show notes of downloaded episodes searchable. Returns how many episodes were added.
    @discardableResult
    func indexNotes() throws -> Int {
        let new = try db.rows("SELECT id,title,description FROM episodes WHERE audio_key IS NOT NULL AND text_revision=0") {
            (id: $0.int(0), title: $0.text(1), notes: $0.text(2))
        }
        var added = 0
        for episode in new {
            let hasNotes = episode.notes.contains { !$0.isWhitespace }
            let pieces = hasNotes ? Transcripts.chunk(Transcripts.parse(episode.title + ". " + episode.notes)) : []
            try db.transaction { try replaceText(of: episode.id, with: pieces, source: .showNotes) }
            if !pieces.isEmpty { added += 1 }
        }
        return added
    }

    /// Downloaded episodes whose publisher offers a transcript that isn't saved yet, newest first.
    func missingTranscripts() throws -> [Episode] {
        try db.rows("""
            SELECT id FROM episodes WHERE audio_key IS NOT NULL AND transcript_url IS NOT NULL AND text_source<>'FEED_TRANSCRIPT'
            ORDER BY pub_ts DESC, id DESC
            """) { $0.int(0) }.compactMap(episode)
    }

    /// Saves a transcript that was fetched from `link`. False when it came too late: the show is gone or the link has changed.
    @discardableResult
    func saveTranscript(_ pieces: [Transcripts.Segment], episodeId: Int64, link: String) throws -> Bool {
        try db.transaction {
            guard !pieces.isEmpty, try episode(episodeId)?.transcriptUrl == link else { return false }
            try replaceText(of: episodeId, with: pieces, source: .transcript)
            return true
        }
    }

    /// Call inside a transaction. The revision tells old search results that the text is different now.
    private func replaceText(of episodeId: Int64, with pieces: [Transcripts.Segment], source: TextSource) throws {
        try db.run("DELETE FROM chunks WHERE episode_id=?", [.int(episodeId)])
        for piece in pieces {
            try db.run("INSERT INTO chunks(episode_id,start_s,text) VALUES(?,?,?)", [.int(episodeId), .double(piece.startS), .text(piece.text)])
        }
        try db.run("UPDATE episodes SET text_source=?, text_revision=text_revision+1 WHERE id=?",
                   [.text((pieces.isEmpty ? TextSource.none : source).rawValue), .int(episodeId)])
    }

    // MARK: - Searching

    /// Episodes with text, whether or not their audio is still on the phone.
    func searchableEpisodes() throws -> Int {
        Int(try db.number("SELECT COUNT(*) FROM episodes WHERE text_source<>'NONE'"))
    }

    /// The best passages for a question, best first. Reads the text in pages, so a large library is never in memory at once.
    /// Not isolated, so scoring keeps neither the screen nor the store waiting.
    nonisolated func search(_ question: String, limit: Int = maxHits, pageSize: Int = pageSize) async throws -> [SearchHit] {
        var scorer = Bm25.Scorer(query: question)
        guard !scorer.isEmpty else { return [] }
        var last: TextRow?
        while true {
            try Task.checkCancellation()
            let page = try await textPage(after: last, limit: pageSize)
            for row in page { scorer.add(id: row.id, row.text) }
            guard page.count == pageSize else { break }
            last = page.last
        }
        return try await hits(scorer.top(limit), question: question)
    }

    struct TextRow: Sendable { var id: Int64, episodeId: Int64, text: String }

    /// Ordered by episode and then place. The pair lets SQLite go straight to the page.
    private func textPage(after last: TextRow?, limit: Int) throws -> [TextRow] {
        try db.rows("SELECT id,episode_id,text FROM chunks WHERE (episode_id,id)>(?,?) ORDER BY episode_id,id LIMIT ?",
                    [.int(last?.episodeId ?? 0), .int(last?.id ?? 0), .int(Int64(limit))]) {
            TextRow(id: $0.int(0), episodeId: $0.int(1), text: $0.text(2))
        }
    }

    /// Passages that were replaced while the search ran are left out.
    private func hits(_ ids: [Int64], question: String) throws -> [SearchHit] {
        try ids.compactMap { id in
            let found = try db.rows("""
                SELECT c.episode_id,c.start_s,c.text,e.text_source,e.text_revision,s.title
                FROM chunks c JOIN episodes e ON e.id=c.episode_id JOIN shows s ON s.id=e.show_id WHERE c.id=?
                """, [.int(id)]) {
                (episodeId: $0.int(0), startS: $0.double(1), text: $0.text(2), source: $0.text(3), revision: $0.int(4), show: $0.text(5))
            }.first
            guard let found, let episode = try episode(found.episodeId) else { return nil }
            return SearchHit(id: id, episode: episode, showTitle: found.show, source: TextSource(rawValue: found.source) ?? .none,
                             startMs: found.startS > 0 ? Int64((found.startS * 1000).rounded()) : nil,
                             excerpt: excerpt(found.text, for: question), revision: found.revision)
        }
    }

    /// The episode of a passage, or nil when it or its text has changed since the search.
    func current(_ hit: SearchHit) throws -> Episode? {
        guard try db.number("SELECT COUNT(*) FROM episodes WHERE id=? AND text_revision=?", [.int(hit.episode.id), .int(hit.revision)]) > 0
        else { return nil }
        return try episode(hit.episode.id)
    }
}

/// The words around the first match, on one line.
func excerpt(_ text: String, for question: String, max: Int = 280) -> String {
    let words = text.split(whereSeparator: \.isWhitespace), wanted = Set(Bm25.tokens(question))
    let match = words.firstIndex { !wanted.isDisjoint(with: Bm25.tokens(String($0))) } ?? 0
    let start = Swift.max(0, match - 12)
    var shown = "", end = start
    while end < words.count, shown.isEmpty || shown.count + 1 + words[end].count <= max {
        shown += (shown.isEmpty ? "" : " ") + words[end]
        end += 1
    }
    let isCut = end < words.count || shown.count > max // one very long word is cut too
    return (start > 0 ? "…" : "") + shown.prefix(max) + (isCut ? "…" : "")
}
