import RecallLibrary
import SwiftUI

struct StorageView: View {
    let model: LibraryModel
    let queue: DownloadQueue

    var body: some View {
        List {
            Section {
                Toggle("Unmetered Wi-Fi only", isOn: Binding(
                    get: { queue.wifiOnly },
                    set: { newValue in
                        Task { await queue.setWifiOnly(newValue) }
                    }
                ))
            } footer: {
                Text("Waits on mobile data, hotspots, Ethernet and Low Data Mode. Checking for new episodes can still use any connection. Downloads run only while Recall Pods is open.")
            }

            if !queue.unfinished.isEmpty {
                Section("Downloading") {
                    ForEach(queue.unfinished) { item in
                        NavigationLink(value: item.episode) {
                            EpisodeRow(episode: item.episode, showTitle: item.showTitle, queue: queue)
                        }
                    }
                }
            }

            if !queue.saved.isEmpty {
                Section("On this phone") {
                    ForEach(queue.saved) { item in
                        NavigationLink(value: item.episode) {
                            EpisodeRow(episode: item.episode, showTitle: item.showTitle, queue: queue)
                        }
                    }
                } footer: {
                    let totalBytes = queue.saved.reduce(Int64(0)) { $0 + $1.bytes }
                    Text("\(queue.saved.count) episode\(queue.saved.count == 1 ? "" : "s") · \(totalBytes.formatted(.byteCount(style: .file)))")
                }
            }

            if queue.unfinished.isEmpty && queue.saved.isEmpty {
                Section {
                    Text(AppTab.storage.emptyTitle)
                        .font(.headline)
                    Text(AppTab.storage.emptyMessage)
                        .foregroundStyle(.secondary)
                }
            }
        }
        .navigationTitle(AppTab.storage.title)
        .navigationDestination(for: Episode.self) { episode in
            EpisodeDetailView(episode: episode, showTitle: showTitle(for: episode), model: model, queue: queue)
        }
        .safeAreaInset(edge: .bottom) {
            MessageBar(model: model)
        }
    }

    private func showTitle(for episode: Episode) -> String {
        model.shows.first(where: { $0.id == episode.showId })?.title ?? ""
    }
}
