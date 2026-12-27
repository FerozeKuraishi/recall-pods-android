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
        throw LibraryError.episodeNotFound
    }

    /// The player no longer uses this episode's file.
    public func closePlayback(_ episodeId: Int64) {}

    public func savePosition(_ episodeId: Int64, ms: Int64) throws {}

    /// Heard to the end: it starts from the beginning next time.
    public func markPlayed(_ episodeId: Int64, now: Int64) throws {}
}
