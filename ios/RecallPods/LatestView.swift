import RecallLibrary
import SwiftUI

struct LatestView: View {
    let model: LibraryModel
    let queue: DownloadQueue
    let onFind: () -> Void

    var body: some View {
        Group {
            if model.latest.isEmpty {
                EmptyTab(tab: .latest, onFind: onFind)
            } else {
                List(model.latest) { episode in
                    NavigationLink(value: episode) {
                        EpisodeRow(episode: episode, showTitle: showTitle(for: episode), queue: queue)
                    }
                }
                .refreshable { await model.refreshAll() }
            }
        }
        .navigationDestination(for: Episode.self) { episode in
            EpisodeDetailView(episode: episode, showTitle: showTitle(for: episode), model: model, queue: queue)
        }
        .navigationTitle(AppTab.latest.title)
        .safeAreaInset(edge: .bottom) {
            MessageBar(model: model)
        }
        .toolbar {
            ToolbarItem {
                Button {
                    Task { await model.refreshAll() }
                } label: {
                    Label("Check for new episodes", systemImage: "arrow.clockwise")
                }
                .disabled(model.isBusy)
            }
        }
    }

    private func showTitle(for episode: Episode) -> String {
        model.shows.first(where: { $0.id == episode.showId })?.title ?? ""
    }
}
