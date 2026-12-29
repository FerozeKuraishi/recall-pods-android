/// What the screens say about one episode's download.
public enum DownloadStatus: Equatable, Sendable {
    case notDownloaded, queued, downloading, waitingForWifi, waitingForConnection
    /// Continues when the app is open.
    case paused
    case saving, cancelled, failed(DownloadProblem?), saved

    /// The one thing the listener can do about it.
    public enum Action: Equatable, Sendable { case download, cancel, tryAgain, remove }

    public init(transfer: Transfer?, isSaved: Bool, problem: DownloadProblem?) {
        if isSaved {
            self = .saved
        } else if let transfer {
            switch transfer.phase {
            case .queued:
                self = .queued
            case .downloading:
                self = .downloading
            case .promoting:
                self = .saving
            case .cancelled:
                self = .cancelled
            case .failed:
                self = .failed(problem)
            case .waiting:
                switch transfer.wait {
                case .wifi:
                    self = .waitingForWifi
                case .connection:
                    self = .waitingForConnection
                case .appClosed, .none:
                    self = .paused
                }
            }
        } else {
            self = .notDownloaded
        }
    }

    /// What VoiceOver says when a download ends while its page is open. Nil when there is nothing new to say.
    public static func announcement(from old: DownloadStatus, to new: DownloadStatus) -> String? {
        guard old != new else { return nil }
        switch new {
        case .saved, .failed, .waitingForWifi, .waitingForConnection: return new.text
        case .notDownloaded, .queued, .downloading, .paused, .saving, .cancelled: return nil
        }
    }

    public var text: String {
        switch self {
        case .notDownloaded:
            "Not downloaded"
        case .queued:
            "Waiting its turn"
        case .downloading:
            "Downloading"
        case .waitingForWifi:
            "Waiting for Wi-Fi"
        case .waitingForConnection:
            "Waiting for a connection"
        case .paused:
            "Paused"
        case .saving:
            "Saving"
        case .cancelled:
            "Download cancelled"
        case .saved:
            "Downloaded"
        case .failed(let problem):
            switch problem {
            case .none:
                "The download failed."
            case .badAddress, .redirectRefused:
                "The link isn't secure, so it wasn't opened."
            case .status(let code) where code == 401 || code == 403:
                "The server refused access (HTTP \(code))."
            case .status(let code) where code == 404 || code == 410:
                "The audio is no longer at this address (HTTP \(code))."
            case .status(let code):
                "The server answered with an error (HTTP \(code))."
            case .unreachable:
                "Could not reach the server."
            case .notAudio:
                "The server didn't send audio."
            case .tooLarge:
                "The file is too large."
            case .incomplete, .badReply:
                "The download was cut short."
            case .cannotSave:
                "The file couldn't be saved. Check that the phone has free space."
            }
        }
    }

    public var action: Action? {
        switch self {
        case .notDownloaded, .cancelled:
            .download
        case .queued, .downloading, .waitingForWifi, .waitingForConnection, .paused:
            .cancel
        case .saving:
            nil
        case .saved:
            .remove
        case .failed:
            .tryAgain
        }
    }
}
