import RecallLibrary
import SwiftUI

struct ShowsView: View {
    let model: LibraryModel
    let queue: DownloadQueue
    let onFind: () -> Void

    var body: some View {
        Group {
            if model.shows.isEmpty {
                EmptyTab(tab: .shows, onFind: onFind)
            } else {
                List(model.shows) { show in
                    NavigationLink(value: show) {
                        VStack(alignment: .leading) {
                            Text(show.title)
                                .font(.headline)
                            if !show.author.isEmpty {
                                Text(show.author)
                                    .font(.subheadline)
                                    .foregroundStyle(Color.quietText)
                            }
                        }
                    }
                }
                .refreshable { await model.refreshAll() }
            }
        }
        .navigationDestination(for: Show.self) { show in
            ShowDetailView(model: model, queue: queue, showId: show.id)
        }
        .navigationDestination(for: Episode.self) { episode in
            EpisodeDetailView(episode: episode, showTitle: showTitle(for: episode), model: model, queue: queue)
        }
        .navigationTitle(AppTab.shows.title)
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
