import RecallLibrary
import SwiftUI

struct EpisodeRow: View {
    let episode: Episode
    let showTitle: String
    let queue: DownloadQueue

    var body: some View {
        VStack(alignment: .leading) {
            Text(episode.title)
                .font(.headline)
            Text(showTitle)
                .font(.subheadline)
                .foregroundStyle(Color.quietText)
            let meta = details(of: episode)
            if !meta.isEmpty {
                Text(meta)
                    .font(.caption)
                    .foregroundStyle(Color.quietText)
            }
            let status = queue.status(of: episode.id)
            if status != .notDownloaded {
                DownloadLine(status: status, bytes: queue.bytes(of: episode.id))
            }
        }
    }
}

struct EpisodeDetailView: View {
    let episode: Episode
    let showTitle: String
    let model: LibraryModel
    let queue: DownloadQueue
    @Environment(Cleanup.self) private var cleanup

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                Text(episode.title)
                    .font(.title2)
                    .bold()
                Text(showTitle)
                    .font(.subheadline)
                    .foregroundStyle(Color.quietText)
                let meta = details(of: episode)
                if !meta.isEmpty {
                    Text(meta)
                        .font(.caption)
                        .foregroundStyle(Color.quietText)
                }
                PlayControl(episode: episode, showTitle: showTitle, isSaved: queue.status(of: episode.id) == .saved)
                DownloadControl(model: model, queue: queue, episodeId: episode.id)

                let isProtected = cleanup.protected.contains(episode.id)
                Button {
                    Task {
                        await cleanup.setProtected(episode.id, !isProtected)
                        guard cleanup.protected.contains(episode.id) != isProtected else { return }
                        AccessibilityNotification.Announcement(isProtected ? "No longer protected" : "Protected from cleanup").post()
                    }
                } label: {
                    Label(isProtected ? "Stop protecting" : "Protect from cleanup", systemImage: isProtected ? "pin.slash" : "pin")
                }
                .buttonStyle(.bordered)
                if isProtected {
                    Text("Cleanup skips this episode. You can still remove it yourself.")
                        .font(.caption)
                        .foregroundStyle(Color.quietText)
                }
                SummarySection(episodeId: episode.id)
                if episode.description.isEmpty {
                    Text("No show notes.")
                        .foregroundStyle(Color.quietText)
                } else {
                    Text("Show notes")
                        .font(.headline)
                        .accessibilityAddTraits(.isHeader)
                    Text(episode.description)
                        .textSelection(.enabled)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding()
        }
        .navigationTitle("Episode")
        .navigationBarTitleDisplayMode(.inline)
        .safeAreaInset(edge: .bottom) {
            MessageBar(model: model)
        }
    }
}

private func details(of episode: Episode) -> String {
    let dateText = formattedDate(episode.pubTs)
    let lengthText = formattedLength(episode.durationS)
    return [dateText, lengthText].filter { !$0.isEmpty }.joined(separator: " · ")
}

private func formattedDate(_ pubTs: Int64) -> String {
    guard pubTs != 0 else { return "" }
    return Date(timeIntervalSince1970: Double(pubTs) / 1000)
        .formatted(date: .abbreviated, time: .omitted)
}

private func formattedLength(_ durationS: Int) -> String {
    guard durationS > 0 else { return "" }
    let hours = durationS / 3600
    let minutes = (durationS % 3600) / 60
    if hours > 0 {
        return "\(hours) h \(minutes) min"
    }
    return "\(minutes) min"
}
