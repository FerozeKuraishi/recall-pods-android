import RecallLibrary
import RecallRules
import SwiftUI

private struct CleanupEnvironmentKey: EnvironmentKey {
    static let defaultValue: Cleanup = Cleanup(store: LibraryStore(), files: MediaFiles(), now: { 0 }, onFinish: {})
}

extension EnvironmentValues {
    var cleanup: Cleanup {
        get { self[CleanupEnvironmentKey.self] }
        set { self[CleanupEnvironmentKey.self] = newValue }
    }
}

struct ShowDetailView: View {
    let model: LibraryModel
    let queue: DownloadQueue
    let showId: Int64

    @State private var episodes: [Episode] = []
    @State private var isConfirming = false
    @Environment(Player.self) private var player
    @Environment(Cleanup.self) private var cleanup
    @Environment(\.dismiss) private var dismiss

    private var show: Show? {
        model.shows.first(where: { $0.id == showId })
    }

    var body: some View {
        if let show {
            List {
                if !show.author.isEmpty {
                    Text(show.author)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }

                Picker("In Latest", selection: Binding(
                    get: { show.keepLatest },
                    set: { newValue in
                        Task { await model.setKeepLatest(show, count: newValue) }
                    }
                )) {
                    Text("Newest episode").tag(1)
                    Text("Newest 3").tag(3)
                    Text("Newest 5").tag(5)
                    Text("Newest 10").tag(10)
                    Text("All episodes").tag(Retention.allEpisodes)
                    if !standardCounts.contains(show.keepLatest) {
                        Text("Newest \(show.keepLatest)").tag(show.keepLatest)
                    }
                }

                Toggle("Include in cleanup", isOn: Binding(
                    get: { show.autoDelete },
                    set: { newValue in
                        Task { await cleanup.setIncluded(show.id, newValue) }
                    }
                ))

                Section {
                    Button("Unfollow", role: .destructive) {
                        isConfirming = true
                    }
                }

                Section(episodeSectionTitle) {
                    ForEach(episodes) { episode in
                        NavigationLink(value: episode) {
                            EpisodeRow(episode: episode, showTitle: show.title, queue: queue)
                        }
                    }
                }
            }
            .navigationTitle(show.title)
            .navigationBarTitleDisplayMode(.inline)
            .safeAreaInset(edge: .bottom) {
                MessageBar(model: model)
            }
            .confirmationDialog(
                "Unfollow this show?",
                isPresented: $isConfirming,
                titleVisibility: .visible
            ) {
                Button("Unfollow \(show.title)", role: .destructive) {
                    if player.current?.episode.showId == show.id {
                        model.message = LibraryModel.Message(
                            text: "Stop playback of this show first.",
                            isError: true
                        )
                        return
                    }
                    Task {
                        let left = await queue.clear(showId: show.id)
                        if left > 0 {
                            model.message = LibraryModel.Message(
                                text: "\(left) download\(left == 1 ? "" : "s") couldn't be removed, so the show is still here. Try again.",
                                isError: true
                            )
                            return
                        }
                        let gone = await model.unfollow(show)
                        if gone { dismiss() }
                    }
                }
            } message: {
                Text("This removes the show, its episodes and its downloads from this phone.")
            }
            .task(id: model.isBusy) {
                episodes = await model.episodes(of: show)
            }
        }
    }

    private var standardCounts: Set<Int> {
        [1, 3, 5, 10, Retention.allEpisodes]
    }

    private var episodeSectionTitle: String {
        episodes.count == 1 ? "1 episode" : "\(episodes.count) episodes"
    }
}
