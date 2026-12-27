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
    public func audio(_ key: String) -> URL? {
        Self.isAudioKey(key) ? folder.appendingPathComponent(key) : nil
    }

    static func isAudioKey(_ name: String) -> Bool {
        guard name.hasSuffix(".audio") else { return false }
        let numbers = name.dropLast(6).split(separator: "-", omittingEmptySubsequences: false).compactMap { Int64($0) }
        // Building the name again refuses other spellings, such as "+1-02".
        return numbers.count == 2 && name == audioKey(episodeId: numbers[0], generation: numbers[1])
    }

    static func partialGeneration(_ name: String) -> Int64? {
        guard name.hasSuffix(".part"), let generation = Int64(name.dropLast(5)), name == "\(generation).part" else { return nil }
        return generation
    }

    /// Nil when there is no ordinary file. A link counts as missing.
    func size(_ file: URL) -> Int64? {
        guard let found = try? FileManager.default.attributesOfItem(atPath: file.path),
              found[.type] as? FileAttributeType == .typeRegular else { return nil }
        return (found[.size] as? NSNumber)?.int64Value
    }

    /// Size and modification time, to notice when a file is no longer the one that was shown.
    func facts(_ file: URL) -> (bytes: Int64, modifiedAt: Int64)? {
        guard let bytes = size(file), let found = try? FileManager.default.attributesOfItem(atPath: file.path),
              let date = found[.modificationDate] as? Date else { return nil }
        return (bytes, Int64((date.timeIntervalSince1970 * 1000).rounded()))
    }

    /// The first bytes, which tell what kind of audio it is. Empty when it can't be read.
    func start(of file: URL) -> [UInt8] {
        guard let handle = try? FileHandle(forReadingFrom: file) else { return [] }
        defer { try? handle.close() }
        return [UInt8]((try? handle.read(upToCount: 12)) ?? Data())
    }

    func names() throws -> [String] { try FileManager.default.contentsOfDirectory(atPath: folder.path) }

    func remove(_ name: String) throws { try FileManager.default.removeItem(at: folder.appendingPathComponent(name)) }
}

extension LibraryStore {
    /// Run once at launch, before any download starts. Finishes or undoes whatever was interrupted.
    public func reconcile(_ files: MediaFiles, now: Int64) throws {
        // Read the folder first. If it can't be read, nothing may be taken for missing.
        _ = try files.names()
        for transfer in try transfers() {
            let partial = files.size(files.partial(transfer.generation))
            if transfer.phase == .promoting {
                let key = MediaFiles.audioKey(episodeId: transfer.episodeId, generation: transfer.generation)
                if files.size(files.folder.appendingPathComponent(key)) == transfer.bytes {
                    try finish(transfer, key: key, now: now)
                } else if partial == transfer.bytes {
                    try promote(transfer.generation, bytes: transfer.bytes, files: files, now: now)
                } else {
                    try change(transfer.generation, "phase='queued', bytes=0, validator=NULL")
                }
                continue
            }
            let resumable = transfer.validator == nil ? 0 : partial ?? 0
            try change(transfer.generation, "bytes=?, validator=?", [.int(resumable), .optional(resumable > 0 ? transfer.validator : nil)])
            if transfer.phase == .downloading { try change(transfer.generation, "phase='queued'") }
        }

        let resumable = Set(try transfers().filter { $0.bytes > 0 }.map(\.generation))
        let owned = try db.rows("SELECT id,audio_key FROM episodes WHERE audio_key IS NOT NULL") { (id: $0.int(0), key: $0.text(1)) }
        let keys = Set(owned.map(\.key))
        for name in try files.names() {
            let isLeftover = MediaFiles.partialGeneration(name).map { !resumable.contains($0) } ?? (MediaFiles.isAudioKey(name) && !keys.contains(name))
            if isLeftover { try files.remove(name) }
        }
        let present = Set(try files.names())
        for (id, key) in owned where !present.contains(key) {
            try db.run("UPDATE episodes SET audio_key=NULL, downloaded_at=NULL WHERE id=?", [.int(id)])
        }
    }

    /// Moves a complete partial file into place and marks the episode as downloaded.
    /// The move is recorded first, so `reconcile` can finish it if the app stops halfway.
    public func promote(_ generation: Int64, bytes: Int64, files: MediaFiles, now: Int64) throws {
        guard let transfer = try transfers().first(where: { $0.generation == generation }) else { throw LibraryError.staleTransfer }
        let partial = files.partial(generation)
        guard bytes > 0, files.size(partial) == bytes else { throw LibraryError.incompleteFile }
        try change(generation, "phase='promoting', bytes=?", [.int(bytes)])
        let key = MediaFiles.audioKey(episodeId: transfer.episodeId, generation: generation)
        try FileManager.default.moveItem(at: partial, to: files.folder.appendingPathComponent(key))
        try finish(transfer, key: key, now: now)
    }

    private func finish(_ transfer: Transfer, key: String, now: Int64) throws {
        try db.transaction {
            try db.run("UPDATE episodes SET audio_key=?, downloaded_at=?, auto_download_blocked=0 WHERE id=?", [.text(key), .int(now), .int(transfer.episodeId)])
            try db.run("DELETE FROM transfers WHERE generation=?", [.int(transfer.generation)])
        }
    }
}
