/// Where playback starts, stops and may move to. Times are milliseconds. An unknown length is nil or zero.
public enum PlaybackRule {
    /// Where an episode starts next time: the beginning once it was heard to the end, otherwise where it stopped.
    /// Use the player's own length: the one in a feed is often shorter, because hosts insert ads.
    public static func positionToSave(_ positionMs: Int64, durationMs: Int64?, ended: Bool) -> Int64 {
        if ended { return 0 }
        if let d = durationMs, d > 0, positionMs >= d - 5000 { return 0 }
        return max(0, positionMs)
    }

    /// Where to start, now that the real length is known.
    public static func start(savedMs: Int64, durationMs: Int64?) -> Int64 {
        let clamped = max(0, savedMs)
        if let d = durationMs, d > 0, clamped >= d { return 0 }
        return clamped
    }

    public static func seek(to positionMs: Int64, durationMs: Int64?) -> Int64 {
        let clamped = max(0, positionMs)
        if let d = durationMs, d > 0 { return min(clamped, d) }
        return clamped
    }
}

/// Recognizes audio by how the file begins, because its name doesn't say.
public enum AudioFileType {
    /// Nil when it isn't one of the types podcasts use.
    public static func mime(of start: [UInt8]) -> String? {
        let header = Array(start.prefix(12))

        if header.count >= 3, header[0] == 0x49, header[1] == 0x44, header[2] == 0x33 {
            return "audio/mpeg"
        }

        if header.count >= 8,
           header[4] == 0x66, header[5] == 0x74, header[6] == 0x79, header[7] == 0x70 {
            return "audio/mp4"
        }

        if header.count >= 12,
           header[0] == 0x52, header[1] == 0x49, header[2] == 0x46, header[3] == 0x46,
           header[8] == 0x57, header[9] == 0x41, header[10] == 0x56, header[11] == 0x45 {
            return "audio/wav"
        }

        if header.count >= 4,
           header[0] == 0x66, header[1] == 0x4C, header[2] == 0x61, header[3] == 0x43 {
            return "audio/flac"
        }

        if header.count >= 2, header[0] == 0xFF, header[1] & 0xE0 == 0xE0 {
            if header[1] & 0x06 == 0 {
                return header[1] & 0xF0 == 0xF0 ? "audio/aac" : nil
            }
            return "audio/mpeg"
        }

        return nil
    }
}
