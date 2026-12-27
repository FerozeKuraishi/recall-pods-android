/// One item from a podcast feed. `pubTs` is UTC milliseconds and `durationS` is seconds, both 0 when unknown.
public struct ParsedEpisode: Equatable, Sendable {
    public var guid: String
    public var title: String
    public var pubTs: Int64
    public var audioUrl: String
    public var durationS: Int
    public var description: String
    public var artUrl: String?
    public var transcriptUrl: String?

    public init(
        guid: String, title: String, pubTs: Int64, audioUrl: String, durationS: Int = 0,
        description: String = "", artUrl: String? = nil, transcriptUrl: String? = nil
    ) {
        self.guid = guid
        self.title = title
        self.pubTs = pubTs
        self.audioUrl = audioUrl
        self.durationS = durationS
        self.description = description
        self.artUrl = artUrl
        self.transcriptUrl = transcriptUrl
    }
}

public struct ParsedFeed: Equatable, Sendable {
    public var title: String
    public var author: String
    public var artUrl: String?
    public var episodes: [ParsedEpisode]

    public init(title: String, author: String = "", artUrl: String? = nil, episodes: [ParsedEpisode] = []) {
        self.title = title
        self.author = author
        self.artUrl = artUrl
        self.episodes = episodes
    }
}

/// A followed show.
public struct Show: Identifiable, Hashable, Sendable {
    public var id: Int64
    public var title: String
    public var author: String
    public var feedUrl: String
    public var artUrl: String?
    /// Newest N episodes, or `Retention.allEpisodes`.
    public var keepLatest: Int
    /// When false nothing is ever deleted automatically for this show.
    public var autoDelete: Bool
}

/// A saved episode. Its `id` is never reused, even after its show is removed.
public struct Episode: Identifiable, Hashable, Sendable {
    public var id: Int64
    public var showId: Int64
    public var guid: String
    public var title: String
    public var pubTs: Int64
    public var audioUrl: String
    public var durationS: Int
    public var description: String
    public var artUrl: String?
    public var transcriptUrl: String?
    public var played: Bool
    public var positionMs: Int64
    /// Protected by the listener: never deleted automatically.
    public var kept: Bool
    public var downloaded: Bool
}
