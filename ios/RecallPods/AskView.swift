import RecallLibrary
import SwiftUI

struct AskView: View {
    let model: LibraryModel
    let queue: DownloadQueue
    let onFind: () -> Void

    @Environment(Search.self) private var search
    @State private var words = ""
    @State private var report: ReportDraft?
    @FocusState private var isFocused: Bool

    var body: some View {
        Group {
            if search.searchableEpisodes == 0 {
                EmptyTab(tab: .ask, onFind: onFind)
            } else {
                list
            }
        }
        .navigationTitle("Search your episodes")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            NavigationLink { AnswerSettingsView() } label: { Label("AI answers", systemImage: "sparkles") }
        }
        .safeAreaInset(edge: .bottom) {
            MessageBar(model: model)
        }
        // Not on the answer itself, which can go while its report is open.
        .sheet(item: $report) { ReportView(draft: $0) }
        .task { await search.refresh() }
    }

    private var list: some View {
        List {
            Section {
                TextField("Words to find", text: $words, prompt: Text("Word or topic"))
                    .accessibilityLabel("Words to find")
                    .submitLabel(.search)
                    .focused($isFocused)
                    .onSubmit { performSearch() }

                Button("Search") { performSearch() }
                    .disabled(words.trimmingCharacters(in: .whitespaces).isEmpty || search.state == .searching)
            } footer: {
                Text("Looks through the transcripts and show notes of \(search.searchableEpisodes) episode\(search.searchableEpisodes == 1 ? "" : "s") on this phone. Nothing is sent.").foregroundStyle(Color.quietText)
            }

            switch search.state {
            case .idle:
                EmptyView()
            case .searching:
                ProgressView("Searching…")
            case .nothing:
                Text("No match. Try other words: only exact words are found.")
                    .foregroundStyle(Color.quietText)
            case .noWords:
                Text("Use at least one longer or less common word.")
                    .foregroundStyle(Color.quietText)
            case .failed:
                Text("The search didn't work. Try again.")
                    .foregroundStyle(Color.quietText)
            case .results(let hits):
                AnswerSection(hits: hits, report: $report)
                Section(header: Text("Best matches").foregroundStyle(Color.quietText)) {
                    ForEach(hits) { hit in
                        SearchResultRow(hit: hit, model: model, queue: queue)
                    }
                }
            }
        }
    }

    private func performSearch() {
        isFocused = false
        let trimmed = words.trimmingCharacters(in: .whitespaces)
        Task { await search.run(trimmed) }
    }
}

/// A passage, and a second row that plays it, so that one tap never does both.
struct SearchResultRow: View {
    let hit: SearchHit
    let model: LibraryModel
    let queue: DownloadQueue

    @Environment(Search.self) private var search
    @Environment(Player.self) private var player
    @Environment(Answers.self) private var answers

    private var playFromMs: Int64? { queue.status(of: hit.episode.id) == .saved ? hit.startMs : nil }

    var body: some View {
        NavigationLink {
            EpisodeDetailView(episode: hit.episode, showTitle: hit.showTitle, model: model, queue: queue)
        } label: {
            VStack(alignment: .leading, spacing: 4) {
                if let place = answers.sources.firstIndex(where: { $0.id == hit.id }) {
                    Text("[\(place + 1)]")
                        .font(.caption.bold())
                        .accessibilityLabel("Passage \(place + 1) in the answer")
                }
                Text(hit.episode.title)
                    .font(.headline)
                Text("\(hit.showTitle) · \(hit.source.label)")
                    .font(.caption)
                    .foregroundStyle(Color.quietText)
                Text(hit.excerpt)
                    .font(.subheadline)
            }
        }
        .listRowSeparator(playFromMs == nil ? .automatic : .hidden, edges: .bottom)

        if let playFromMs {
            Button {
                Task { await play(from: playFromMs) }
            } label: {
                Label("Play from \(clock(playFromMs))", systemImage: "play.fill")
            }
        }
    }

    private func play(from ms: Int64) async {
        if let episode = await search.current(hit) {
            player.play(episode, showTitle: hit.showTitle)
            player.seek(to: ms)
        } else {
            model.message = LibraryModel.Message(text: "That text is no longer in your library.", isError: true)
        }
    }
}
