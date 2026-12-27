import Foundation
import RecallRules

/// What the player needs to start an episode.
public struct OpenedEpisode: Equatable, Sendable {
    public var positionMs: Int64
    /// Nil when there is no audio on the phone.
    public var file: AudioSource?
    /// The feed's address, for streaming.
    public var link: String
}

extension LibraryStore {
    /// Finds an episode's audio and protects it in the same step. Only one episode is loaded at a time.
    public func openForPlayback(_ episodeId: Int64, files: MediaFiles) throws -> OpenedEpisode {
        loadedEpisode = nil // the player has already let go of the one before
        let found = try db.rows("SELECT audio_key,audio_url,position_ms FROM episodes WHERE id=?", [.int(episodeId)]) {
            (key: $0.optionalText(0), link: $0.text(1), position: $0.int(2))
        }
        guard let episode = found.first else { throw LibraryError.episodeNotFound }
        loadedEpisode = episodeId
        let file = episode.key.flatMap(files.audio).flatMap { files.size($0) == nil ? nil : $0 }
        return OpenedEpisode(
            positionMs: episode.position, file: file.map { AudioSource(url: $0, mime: AudioFileType.mime(of: files.start(of: $0))) }, link: episode.link)
    }

    /// The player no longer uses this episode's file.
    public func closePlayback(_ episodeId: Int64) {
        if loadedEpisode == episodeId { loadedEpisode = nil }
    }

    public func savePosition(_ episodeId: Int64, ms: Int64) throws {
        try db.run("UPDATE episodes SET position_ms=? WHERE id=?", [.int(max(0, ms)), .int(episodeId)])
    }

    /// Heard to the end: it starts from the beginning next time.
    public func markPlayed(_ episodeId: Int64, now: Int64) throws {
        try db.run("UPDATE episodes SET played=1, played_at=?, position_ms=0 WHERE id=?", [.int(now), .int(episodeId)])
    }
}
