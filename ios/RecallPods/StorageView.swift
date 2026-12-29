import RecallLibrary
import SwiftUI

struct StorageView: View {
    let model: LibraryModel
    let queue: DownloadQueue
    @Environment(Cleanup.self) private var cleanup
    @State private var isExporting = false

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
                Text("Waits on mobile data, hotspots, Ethernet and Low Data Mode. Checking for new episodes can still use any connection. Downloads run only while Recall Pods is open.").foregroundStyle(Color.quietText)
            }

            CleanupSection(model: model)

            if !queue.unfinished.isEmpty {
                Section(header: Text("Not finished yet").foregroundStyle(Color.quietText)) {
                    ForEach(queue.unfinished) { item in
                        NavigationLink(value: item.episode) {
                            EpisodeRow(episode: item.episode, showTitle: item.showTitle, queue: queue)
                        }
                    }
                }
            }

            if !queue.saved.isEmpty {
                Section {
                    ForEach(queue.saved) { item in
                        NavigationLink(value: item.episode) {
                            EpisodeRow(episode: item.episode, showTitle: item.showTitle, queue: queue)
                        }
                    }
                } header: {
                    Text("On this phone").foregroundStyle(Color.quietText)
                } footer: {
                    Text(total).foregroundStyle(Color.quietText)
                }
            }

            if queue.unfinished.isEmpty && queue.saved.isEmpty {
                Section {
                    Text(AppTab.storage.emptyTitle)
                        .font(.headline)
                    Text(AppTab.storage.emptyMessage)
                        .foregroundStyle(Color.quietText)
                }
            }

            if !model.shows.isEmpty {
                Section {
                    Button("Export library") { isExporting = true }
                } footer: {
                    Text("Saves your shows, places and summaries to a file that you keep. You choose what goes in it.").foregroundStyle(Color.quietText)
                }
            }
        }
        .sheet(isPresented: $isExporting) { ExportView(model: model) }
        .navigationTitle(AppTab.storage.title)
        .task { await cleanup.refresh() }
        .navigationDestination(for: Episode.self) { episode in
            EpisodeDetailView(episode: episode, showTitle: showTitle(for: episode), model: model, queue: queue)
        }
        .safeAreaInset(edge: .bottom) {
            MessageBar(model: model)
        }
    }

    private var total: String {
        let bytes = queue.saved.reduce(Int64(0)) { $0 + $1.bytes }
        let count = queue.saved.count == 1 ? "1 episode" : "\(queue.saved.count) episodes"
        return "\(count) · \(bytes.formatted(.byteCount(style: .file)))"
    }

    private func showTitle(for episode: Episode) -> String {
        model.shows.first(where: { $0.id == episode.showId })?.title ?? ""
    }
}
