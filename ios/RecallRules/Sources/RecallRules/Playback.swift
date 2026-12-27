/// Where playback starts, stops and may move to. Times are milliseconds. An unknown length is nil or zero.
public enum PlaybackRule {
    /// Where an episode starts next time: the beginning once it was heard to the end, otherwise where it stopped.
    /// Use the player's own length: the one in a feed is often shorter, because hosts insert ads.
    public static func positionToSave(_ positionMs: Int64, durationMs: Int64?, ended: Bool) -> Int64 {
        -1
    }

    /// Where to start, now that the real length is known.
    public static func start(savedMs: Int64, durationMs: Int64?) -> Int64 {
        -1
    }

    public static func seek(to positionMs: Int64, durationMs: Int64?) -> Int64 {
        -1
    }
}

/// Recognizes audio by how the file begins, because its name doesn't say.
public enum AudioFileType {
    /// Nil when it isn't one of the types podcasts use.
    public static func mime(of start: [UInt8]) -> String? {
        ""
    }
}
