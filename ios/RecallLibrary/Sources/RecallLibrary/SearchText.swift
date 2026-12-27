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

    /// Makes the show notes of downloaded episodes searchable. Returns how many episodes were added.
    @discardableResult
    func indexNotes() throws -> Int { 0 }

    /// Downloaded episodes whose publisher offers a transcript that isn't saved yet, newest first.
    func missingTranscripts() throws -> [Episode] { [] }

    /// Saves a transcript that was fetched from `link`. False when it came too late: the show is gone or the link has changed.
    @discardableResult
    func saveTranscript(_ pieces: [Transcripts.Segment], episodeId: Int64, link: String) throws -> Bool { false }

    /// Episodes with text, whether or not their audio is still on the phone.
    func searchableEpisodes() throws -> Int { 0 }

    /// The best passages for a question, best first. Reads the text in pages, so a large library is never in memory at once.
    nonisolated func search(_ question: String, limit: Int = maxHits, pageSize: Int = pageSize) async throws -> [SearchHit] { [] }

    /// The episode of a passage, or nil when it or its text has changed since the search.
    func current(_ hit: SearchHit) throws -> Episode? { nil }
}

/// The words around the first match, on one line.
func excerpt(_ text: String, for question: String, max: Int = 280) -> String { "" }
