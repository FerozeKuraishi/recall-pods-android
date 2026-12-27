/// One saved audio download. `generation` is never reused, so a late reply can't touch a newer download.
public struct Transfer: Equatable, Sendable {
    public enum Phase: String, Sendable {
        case queued, downloading, waiting, failed
        /// All bytes have arrived and the file is being moved into place.
        case promoting
    }
    /// Why a download waits. Saved as text, and never counts as a failure.
    public enum Wait: String, Sendable { case wifi, connection, appClosed }

    public var episodeId: Int64
    public var generation: Int64
    public var phase: Phase
    public var bytes: Int64
    /// The server's strong validator, needed to resume.
    public var validator: String?
    public var attempts: Int
    public var wait: Wait?
}

extension LibraryStore {
    /// In the order they were asked for.
    public func transfers() throws -> [Transfer] { [] }

    /// Asks for an episode's audio. Asking again returns the same download, or restarts one that waits or failed.
    @discardableResult
    public func queueDownload(_ episodeId: Int64) throws -> Transfer {
        Transfer(episodeId: episodeId, generation: 0, phase: .failed, bytes: 0, attempts: 0)
    }

    public func recordProgress(_ generation: Int64, bytes: Int64, validator: String?) throws {}
    public func wait(_ generation: Int64, for reason: Transfer.Wait) throws {}
    public func fail(_ generation: Int64) throws {}
    public func cancelDownload(_ episodeId: Int64) throws {}

    /// On unless the listener turned it off.
    public func wifiOnly() throws -> Bool { false }
    public func setWifiOnly(_ on: Bool) throws {}
}
