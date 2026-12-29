import RecallLibrary
import SwiftUI

struct AddView: View {
    let model: LibraryModel
    @Environment(PodcastFinder.self) private var finder

    @State private var feedURL = ""
    @State private var nameText = ""
    @FocusState private var isFeedFocused: Bool
    @FocusState private var isNameFocused: Bool

    var body: some View {
        Form {
            if finder.isAvailable {
                Section(
                    header: Text("Find by name").foregroundStyle(Color.quietText),
                    footer: Text("Searches Apple's podcast directory. Apple receives your words when you tap Search. This can use mobile data.").foregroundStyle(Color.quietText)
                ) {
                    TextField("Podcast name", text: $nameText, prompt: Text("Name or topic"))
                        .accessibilityLabel("Podcast name")
                        .submitLabel(.search)
                        .autocorrectionDisabled()
                        .focused($isNameFocused)
                        .onSubmit { search() }

                    Button("Search") { search() }
                        .disabled(nameText.trimmingCharacters(in: .whitespaces).isEmpty || finder.state == .searching)
                }

                switch finder.state {
                case .idle:
                    EmptyView()
                case .searching:
                    ProgressView("Searching…")
                case .results(let shows):
                    Section(header: Text("Shows found").foregroundStyle(Color.quietText)) {
                        ForEach(shows) { show in
                            foundRow(show)
                        }
                    }
                case .nothing:
                    Text("No open feed found. Some shows are exclusive to one app. Try another name, or paste the feed link.")
                        .foregroundStyle(Color.quietText)
                case .isLink:
                    Text("That is a link, so it wasn't sent. Paste it under Feed link.")
                        .foregroundStyle(Color.quietText)
                case .busy:
                    Text("Apple's directory is busy. Try again in a minute.")
                        .foregroundStyle(Color.quietText)
                case .failed:
                    Text("Apple's directory couldn't be reached. You can still paste a feed link.")
                        .foregroundStyle(Color.quietText)
                }
            }

            Section(
                header: Text("Feed link").foregroundStyle(Color.quietText),
                footer: Text(AppTab.add.emptyMessage).foregroundStyle(Color.quietText)
            ) {
                TextField("Feed link", text: $feedURL, prompt: Text("https://"))
                    .accessibilityLabel("Feed link")
                    .keyboardType(.URL)
                    .textContentType(.URL)
                    .autocorrectionDisabled()
                    .textInputAutocapitalization(.never)
                    .submitLabel(.go)
                    .focused($isFeedFocused)
                    .onSubmit { follow() }

                Button("Follow") { follow() }
                    .disabled(model.isBusy || feedURL.trimmingCharacters(in: .whitespaces).isEmpty)

                if model.isBusy {
                    ProgressView("Reading the feed…")
                }
            }
        }
        .navigationTitle(AppTab.add.title)
        .safeAreaInset(edge: .bottom) {
            MessageBar(model: model)
        }
    }

    @ViewBuilder
    private func foundRow(_ show: FoundPodcast) -> some View {
        HStack {
            VStack(alignment: .leading, spacing: 4) {
                Text(show.title)
                    .font(.headline)
                if !show.author.isEmpty {
                    Text(show.author)
                        .font(.caption)
                        .foregroundStyle(Color.quietText)
                }
            }
            Spacer()
            if model.shows.contains(where: { $0.feedUrl == show.feedUrl }) {
                Label("Following", systemImage: "checkmark")
                    .foregroundStyle(Color.quietText)
            } else {
                Button("Follow") {
                    Task { await model.follow(show.feedUrl) }
                }
                .buttonStyle(.borderless)
                .accessibilityLabel("Follow \(show.title)")
                .disabled(model.isBusy)
            }
        }
    }

    private func search() {
        isNameFocused = false
        let trimmed = nameText.trimmingCharacters(in: .whitespaces)
        Task { await finder.run(trimmed) }
    }

    private func follow() {
        isFeedFocused = false
        Task {
            let result = await model.follow(feedURL)
            if result != nil {
                feedURL = ""
            }
        }
    }
}
