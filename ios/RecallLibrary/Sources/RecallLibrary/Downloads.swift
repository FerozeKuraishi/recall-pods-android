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
        let known = Dictionary(uniqueKeysWithValues: try transfers().map { ($0.episodeId, $0) })
        let keys = Dictionary(uniqueKeysWithValues: try db.rows("SELECT id,audio_key FROM episodes WHERE audio_key IS NOT NULL") { ($0.int(0), $0.text(1)) })
        var unfinished: [(Transfer, DownloadItem)] = []
        var saved: [DownloadItem] = []
        for show in try shows() {
            for episode in try episodes(showId: show.id) {
                if let key = keys[episode.id] {
                    let bytes = files.audio(key).flatMap(files.size) ?? 0
                    saved.append(DownloadItem(episode: episode, showTitle: show.title, transfer: nil, bytes: bytes))
                } else if let transfer = known[episode.id] {
                    unfinished.append((transfer, DownloadItem(episode: episode, showTitle: show.title, transfer: transfer, bytes: transfer.bytes)))
                }
            }
        }
        return unfinished.sorted { $0.0.generation < $1.0.generation }.map(\.1)
            + saved.sorted { ($0.episode.pubTs, $0.id) > ($1.episode.pubTs, $1.id) }
    }

    /// Deletes an episode's audio and stops it from downloading again by itself. Does nothing when there is no audio.
    public func removeDownload(_ episodeId: Int64, files: MediaFiles) throws {
        guard let key = try db.rows("SELECT audio_key FROM episodes WHERE id=? AND audio_key IS NOT NULL", [.int(episodeId)], { $0.text(0) }).first
        else { return }
        guard episodeId != loadedEpisode else { throw LibraryError.episodeLoaded }
        // Blocked first: if the app stops halfway, the next launch finds the file missing and must not fetch it again.
        try db.run("UPDATE episodes SET auto_download_blocked=1 WHERE id=?", [.int(episodeId)])
        if MediaFiles.isAudioKey(key) {
            do {
                if try files.names().contains(key) { try files.remove(key) }
            } catch { throw LibraryError.cannotRemove }
        }
        try db.run("UPDATE episodes SET audio_key=NULL, downloaded_at=NULL WHERE id=?", [.int(episodeId)])
    }
}
