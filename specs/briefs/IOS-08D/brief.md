# IOS-08D · Search screen

SwiftUI, iOS 17 minimum, Swift 6 mode. Return `ios/RecallPods/AskView.swift` as a complete FILE block and EDIT blocks for `AppTab.swift` and `RootView.swift`. Don't change other files. `Search.swift` is read-only.
`Search` and `Player` are in the environment: `@Environment(Search.self) private var search`. Never invent an environment key. Async functions run in a `Task`.

## `AskView.swift` (new)
`struct AskView: View` with `model: LibraryModel`, `queue: DownloadQueue`, `onFind: () -> Void`. A `List`, title "Search your episodes" (`.inline`), `MessageBar(model: model)` in the bottom safe area as in `AddView`, and `.task { await search.refresh() }`.

1. When `search.searchableEpisodes == 0`: instead of the list, a `ContentUnavailableView` titled `Nothing to search yet`, symbol `text.magnifyingglass`, text `Episodes can be searched once they are downloaded.`, button "Find a podcast" that calls `onFind`. Nothing else.
2. First section: a `TextField` with label and accessibility label "Words to find", prompt `A topic or a few words`, `.submitLabel(.search)`, `.onSubmit` searches, `@FocusState`. Under it a "Search" button, disabled when the trimmed text is empty or the state is `.searching`. Searching drops the focus and calls `await search.run(words)`.
   Footer: `Looks through the transcripts and show notes of 3 episodes on this phone. Nothing is sent.` With one episode: `1 episode`.
3. Second section by `search.state`:
   - `.idle`: nothing.
   - `.searching`: `ProgressView("Searching…")`.
   - `.nothing`: `No match. Try other words: only exact words are found.` secondary.
   - `.noWords`: `Use at least one longer or less common word.` secondary.
   - `.failed`: `The search didn't work. Try again.` secondary.
   - `.results(hits)`: header "Best matches", one `SearchResultRow` per hit, using `ForEach(hits)`.

`struct SearchResultRow: View` with `hit: SearchHit`, `model`, `queue`. A `VStack(alignment: .leading, spacing: 6)`:
- `NavigationLink` to `EpisodeDetailView(episode: hit.episode, showTitle: hit.showTitle, model: model, queue: queue)`. Its label: episode title `.headline`, `showTitle · source label` in `.caption` secondary (`hit.source.label`), the excerpt in `.subheadline`.
- When `hit.startMs` isn't nil and `queue.status(of: hit.episode.id) == .saved`: a button `Play from 0:12` (`clock(startMs)`, already defined in the app), symbol `play.fill`, `.buttonStyle(.borderless)`. It runs `if let episode = await search.current(hit) { player.play(episode, showTitle: hit.showTitle); player.seek(to: startMs) }`, otherwise it sets `model.message = LibraryModel.Message(text: "That text is no longer in your library.", isError: true)`.

## Changes
- `RootView.swift`: `.ask` shows `AskView(model: model, queue: queue, onFind: { selection = .add })`.
- `AppTab.swift`: remove the `.ask` words that say it isn't ready: `emptyTitle` becomes `Nothing to search yet` and `emptyMessage` becomes `Episodes can be searched once they are downloaded.` Use both in `AskView`.
