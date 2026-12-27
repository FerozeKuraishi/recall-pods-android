import Foundation

/// An episode with audio on the phone, or with a download that isn't finished.
public struct DownloadItem: Identifiable, Equatable, Sendable {
    public var episode: Episode
    public var showTitle: String
    /// Nil once the audio is on the phone.
    public var transfer: Transfer?
    public var bytes: Int64
    public var id: Int64 { episode.id }
}

extension LibraryStore {
    /// Unfinished downloads in the order they were asked for, then saved ones, newest first.
    public func downloadItems(_ files: MediaFiles) throws -> [DownloadItem] {
        []
    }

    /// Deletes an episode's audio and stops it from downloading again by itself. Does nothing when there is no audio.
    public func removeDownload(_ episodeId: Int64, files: MediaFiles) throws {
    }
}
