import RecallLibrary
import SwiftUI

struct DownloadLine: View {
    let status: DownloadStatus
    var bytes: Int64 = 0

    var body: some View {
        // Not a Label: inside a List it gets a wide icon column.
        HStack(alignment: .firstTextBaseline, spacing: 4) {
            Image(systemName: symbol).accessibilityHidden(true)
            Text(text)
        }
        .font(.caption)
        .foregroundStyle(isFailed ? Color.warningText : Color.quietText)
    }

    private var isFailed: Bool {
        if case .failed = status { true } else { false }
    }

    private var text: String {
        if bytes > 0 {
            return "\(status.text) · \(bytes.formatted(.byteCount(style: .file)))"
        }
        return status.text
    }

    private var symbol: String {
        switch status {
        case .notDownloaded: "icloud.and.arrow.down"
        case .queued: "clock"
        case .downloading: "arrow.down.circle"
        case .waitingForWifi: "wifi.exclamationmark"
        case .waitingForConnection: "wifi.slash"
        case .paused: "pause.circle"
        case .saving: "square.and.arrow.down"
        case .cancelled: "xmark.circle"
        case .saved: "checkmark.circle.fill"
        case .failed: "exclamationmark.triangle"
        }
    }
}

struct DownloadControl: View {
    let model: LibraryModel
    let queue: DownloadQueue
    let episodeId: Int64

    @Environment(Player.self) private var player
    @State private var isConfirming = false

    var body: some View {
        let status = queue.status(of: episodeId)
        let bytes = queue.bytes(of: episodeId)
        VStack(alignment: .leading, spacing: 8) {
            DownloadLine(status: status, bytes: bytes)
            if let action = status.action {
                Button(actionLabel(action)) {
                    switch action {
                    case .download, .tryAgain:
                        Task { await queue.download(episodeId) }
                    case .cancel:
                        Task { await queue.cancel(episodeId) }
                    case .remove:
                        isConfirming = true
                    }
                }
                .buttonStyle(.bordered)
            }
        }
        .onChange(of: status) { old, new in
            if let text = DownloadStatus.announcement(from: old, to: new) { AccessibilityNotification.Announcement(text).post() }
        }
        .confirmationDialog("Remove this download?", isPresented: $isConfirming, titleVisibility: .visible) {
            Button("Remove from this phone", role: .destructive) {
                if player.current?.id == episodeId {
                    model.message = LibraryModel.Message(text: "Stop playback of this episode first.", isError: true)
                    return
                }
                Task {
                    let removed = await queue.remove(episodeId)
                    if !removed {
                        model.message = LibraryModel.Message(text: "The download couldn't be removed. Try again.", isError: true)
                    }
                }
            }
        } message: {
            Text("The episode stays in its show. It won't download again unless you ask.")
        }
    }

    private func actionLabel(_ action: DownloadStatus.Action) -> String {
        switch action {
        case .download: "Download"
        case .tryAgain: "Try again"
        case .cancel: "Cancel download"
        case .remove: "Remove download"
        }
    }
}
