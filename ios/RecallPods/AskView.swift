import RecallLibrary
import SwiftUI

struct AskView: View {
    let model: LibraryModel
    let queue: DownloadQueue
    let onFind: () -> Void

    @Environment(Search.self) private var search
    @Environment(Player.self) private var player
    @State private var words = ""
    @FocusState private var isFocused: Bool

    var body: some View {
        Group {
            if search.searchableEpisodes == 0 {
                ContentUnavailableView {
                    Label(AppTab.ask.emptyTitle, systemImage: AppTab.ask.symbol)
                } description: {
                    Text(AppTab.ask.emptyMessage)
                } actions: {
                    Button("Find a podcast") { onFind() }
                        .buttonStyle(.borderedProminent)
                }
            } else {
                list
            }
        }
        .navigationTitle(AppTab.ask.title)
        .navigationBarTitleDisplayMode(.inline)
        .safeAreaInset(edge: .bottom) {
            MessageBar(model: model)
        }
        .task { await search.refresh() }
    }

    private var list: some View {
        List {
            Section(
                header: Text("Search your episodes"),
                footer: Text(footerText)
            ) {
                TextField("Words to find", text: $words, prompt: Text("A topic or a few words"))
                    .accessibilityLabel("Words to find")
                    .submitLabel(.search)
                    .focused($isFocused)
                    .onSubmit { performSearch() }

                Button("Search") { performSearch() }
                    .disabled(words.trimmingCharacters(in: .whitespaces).isEmpty || search.state == .searching)
            }

            switch search.state {
            case .idle:
                EmptyView()
            case .searching:
                ProgressView("Searching…")
            case .nothing:
                Text("No match. Try other words: only exact words are found.")
                    .foregroundStyle(.secondary)
            case .noWords:
                Text("Use at least one longer or less common word.")
                    .foregroundStyle(.secondary)
            case .failed:
                Text("The search didn't work. Try again.")
                    .foregroundStyle(.secondary)
            case .results(let hits):
                Section(header: Text("Best matches")) {
                    ForEach(hits) { hit in
                        SearchResultRow(hit: hit, model: model, queue: queue)
                    }
                }
            }
        }
    }

    private var footerText: String {
        let count = search.searchableEpisodes
        if count == 1 {
            return "1 episode"
        }
        return "Looks through the transcripts and show notes of \(count) episodes on this phone. Nothing is sent."
    }

    private func performSearch() {
        isFocused = false
        let trimmed = words.trimmingCharacters(in: .whitespaces)
        Task { await search.run(trimmed) }
    }
}

struct SearchResultRow: View {
    let hit: SearchHit
    let model: LibraryModel
    let queue: DownloadQueue

    @Environment(Search.self) private var search
    @Environment(Player.self) private var player

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            NavigationLink {
                EpisodeDetailView(episode: hit.episode, showTitle: hit.showTitle, model: model, queue: queue)
            } label: {
                VStack(alignment: .leading, spacing: 4) {
                    Text(hit.episode.title)
                        .font(.headline)
                    Text("\(hit.showTitle) · \(hit.source.label)")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    Text(hit.excerpt)
                        .font(.subheadline)
                }
            }

            if let startMs = hit.startMs, queue.status(of: hit.episode.id) == .saved {
                Button {
                    Task {
                        if let episode = await search.current(hit) {
                            player.play(episode, showTitle: hit.showTitle)
                            player.seek(to: startMs)
                        } else {
                            model.message = LibraryModel.Message(text: "That text is no longer in your library.", isError: true)
                        }
                    }
                } label: {
                    Label("Play from \(clock(startMs))", systemImage: "play.fill")
                }
                .buttonStyle(.borderless)
            }
        }
    }
}
