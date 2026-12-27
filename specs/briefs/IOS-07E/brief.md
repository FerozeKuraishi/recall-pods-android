# IOS-07E · Cleanup screens

SwiftUI, iOS 17 minimum, Swift 6 mode. Return complete FILE blocks for exactly the files named here, all under `ios/RecallPods/`. `Cleanup` is read-only.
No networking, files, logging, timers, force unwraps or new dependencies. System text styles and colors only. No fixed heights.
`Cleanup` is in the environment: `@Environment(Cleanup.self) private var cleanup`. Its async functions run in a `Task`.
A Section with a header and footer is written `Section { } header: { } footer: { }`. `Section("Title") { } footer: { }` doesn't compile.

## `CleanupViews.swift` (new)
- `struct CleanupSection: View` with `model: LibraryModel`, used inside the Storage `List`. It returns two sections:
  1. Header "Clean up". When `cleanup.candidates` is empty, the secondary text `Nothing to clean up.` Otherwise a button `Review 3 downloads` (or `Review 1 download`) with the total size in secondary `.caption` under it, such as `84 MB can be freed`. It opens `CleanupReview` in a `.sheet`. Disabled while `cleanup.isBusy`.
     Then a `NavigationLink("Cleanup rules")` with `CleanupRules()` as destination.
     Footer: `Nothing is removed until you approve it.` when `cleanup.settings.automatic` is false, otherwise `Downloads that match your rules are removed when you open the app.`
- `struct CleanupReview: View` with `model` and `files: [CleanupCandidate]`, a snapshot taken when the sheet opened. Never read `cleanup.candidates` here. A `NavigationStack` titled "Review cleanup", `.inline`.
  `@State private var unchecked: Set<Int64> = []`. A `List` with one row per file: a `Button` that toggles it, with a checkmark icon (`checkmark.circle.fill` or `circle`), the title in `.headline`, and `showTitle · reason · 3 MB` in `.caption` secondary. Plain button style. VoiceOver: `.accessibilityAddTraits(.isSelected)` when ticked.
  Footer: `Protected episodes and the one in the player stay. Removed episodes keep their notes and your place, and don't download again unless you ask.`
  Toolbar: "Cancel" on the left. On the right a destructive button `Remove 3` with the number of ticked files, disabled when it is 0 or `cleanup.isBusy`. It runs `let result = await cleanup.remove(ticked files)`, sets `model.message = LibraryModel.Message(text: result.message, isError: result.failed > 0)` and dismisses.
- `struct CleanupRules: View`: a `Form` titled "Cleanup rules", `.inline`. Every control changes a copy of `cleanup.settings` and calls `await cleanup.set(_:)`.
  1. Toggle "Clean up automatically". Turning it off works at once. Turning it on first asks with `.confirmationDialog("Clean up without asking?", ..., titleVisibility: .visible)`, button "Turn on", message `Downloads that match your rules will be removed each time you open the app.` Footer: `Off: you review what is removed.`
  2. Section, header "What to remove", footer `An episode matches when any rule fits. Changing a rule doesn't remove anything by itself.`
     Toggle "Played episodes" for `deletePlayed`. When on, a Picker "After" with 1, 7 and 30 days for `playedAfterDays`, labelled `1 day`, `7 days`, `30 days`.
     Toggle "Beyond the newest episodes" for `deleteOutsideLatest`, with a secondary `.caption` under its title: `Also removes older episodes you downloaded yourself.`
     Picker "Downloaded long ago" for `downloadedBeforeDays: Int?` with `Never`, `7 days`, `30 days`, `90 days` (tags `nil as Int?`, `7 as Int?` and so on).

## Changes
- `StorageView.swift`: put `CleanupSection(model: model)` after the Wi-Fi section, and `.task { await cleanup.refresh() }` on the `List`.
- `ShowDetailView.swift`: after the Picker add a Toggle "Include in cleanup". It reads `show.autoDelete` and calls `await cleanup.setIncluded(show.id, isOn)`.
- `EpisodeViews.swift`: in `EpisodeDetailView`, under `DownloadControl`, a bordered button. "Protect from cleanup" (`pin`) or, when `cleanup.protected.contains(episode.id)`, "Stop protecting" (`pin.slash`) with the secondary `.caption` `Cleanup skips this episode. You can still remove it yourself.` under it. It calls `await cleanup.setProtected(episode.id, isOn)`.
