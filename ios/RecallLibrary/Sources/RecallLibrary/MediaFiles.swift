import Foundation

/// Audio files the app owns. Only names made here are ever opened, moved or deleted.
public struct MediaFiles: Sendable {
    let folder: URL

    public init(folder: URL) throws {
        self.folder = folder
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
    }

    static func audioKey(episodeId: Int64, generation: Int64) -> String { "\(episodeId)-\(generation).audio" }

    func partial(_ generation: Int64) -> URL { folder.appendingPathComponent("\(generation).part") }

    /// Nil when the key isn't one that `audioKey` could have made.
    public func audio(_ key: String) -> URL? { nil }
}

extension LibraryStore {
    /// Run once at launch, before any download starts. Finishes or undoes whatever was interrupted.
    public func reconcile(_ files: MediaFiles, now: Int64) throws {}

    /// Moves a complete partial file into place and marks the episode as downloaded.
    public func promote(_ generation: Int64, bytes: Int64, files: MediaFiles, now: Int64) throws {}
}
