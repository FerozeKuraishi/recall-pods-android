# IOS-08E, step 2 · Add screen

SwiftUI, iOS 17 minimum, Swift 6 mode. Return `ios/RecallPods/AddView.swift` as a complete FILE block and an EDIT block for `AppTab.swift`. Don't change other files. `PodcastFinder` is in the environment: `@Environment(PodcastFinder.self) private var finder`. Never invent an environment key.

`AddView` keeps its feed link section, its `follow()` and its `MessageBar`. Changes:
1. New first section, only when `finder.isAvailable`. Header "Find by name". A `TextField` with label and accessibility label "Podcast name", prompt `Name or topic`, `.submitLabel(.search)`, `.autocorrectionDisabled()`, `.onSubmit` searches, own `@FocusState`. Under it a "Search" button, disabled when the trimmed text is empty or the state is `.searching`. Searching drops the focus and runs `await finder.run(name)` in a `Task`. Typing never searches.
   Footer: `Searches Apple's podcast directory. Apple receives your words when you tap Search. This can use mobile data.`
2. Below it by `finder.state`: `.idle` nothing. `.searching` `ProgressView("Searching…")`. `.results(found)` a section with header "Shows found" and one row per show. The rest is secondary text:
   - `.nothing`: `No open feed found. Some shows are exclusive to one app. Try another name, or paste the feed link.`
   - `.isLink`: `That is a link, so it wasn't sent. Paste it under Feed link.`
   - `.busy`: `Apple's directory is busy. Try again in a minute.`
   - `.failed`: `Apple's directory couldn't be reached. You can still paste a feed link.`
3. A row: title in `.headline` and, when not empty, author in `.caption` secondary. On the right, when `model.shows` contains a show with the same `feedUrl`: `Label("Following", systemImage: "checkmark")`, secondary. Otherwise a `Button("Follow")`, `.buttonStyle(.borderless)`, `.accessibilityLabel("Follow \(show.title)")`, disabled while `model.isBusy`. It runs `await model.follow(show.feedUrl)` in a `Task`.
4. The feed link section: header "Feed link", footer `AppTab.add.emptyMessage`.

`AppTab.swift`: the `.add` `emptyMessage` becomes `Paste the address of the show's RSS feed.`
