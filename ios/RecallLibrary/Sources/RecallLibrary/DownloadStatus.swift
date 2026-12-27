/// What the screens say about one episode's download.
public enum DownloadStatus: Equatable, Sendable {
    case notDownloaded, queued, downloading, waitingForWifi, waitingForConnection
    /// Continues when the app is open.
    case paused
    case saving, cancelled, failed(DownloadProblem?), saved

    /// The one thing the listener can do about it.
    public enum Action: Equatable, Sendable { case download, cancel, tryAgain, remove }

    public init(transfer: Transfer?, isSaved: Bool, problem: DownloadProblem?) {
        self = .notDownloaded
    }

    public var text: String { "" }

    public var action: Action? { nil }
}
