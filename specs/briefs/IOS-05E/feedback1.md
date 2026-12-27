# Review of the screens, round 1

Good start. Return complete FILE blocks for `RootView.swift`, `LatestView.swift`, `ShowsView.swift`, `ShowDetailView.swift`, `EpisodeViews.swift` and `MessageBar.swift`. `AppTab.swift` and `AddView.swift` are accepted, so don't return them.

1. **`ShowDetailView`: Unfollow deletes at once.** Add `@State private var isConfirming = false`. The Unfollow button only sets it to true. The dialog uses `isPresented: $isConfirming`. Only the dialog's button calls `model.unfollow`. No placeholder bindings.
2. `ShowDetailView`: add `import RecallRules`. `Retention.allEpisodes` lives there.
3. `ShowDetailView`: `Section(title:)` doesn't exist. Use `Section(episodeSectionTitle) { ... }`.
4. `ShowDetailView`: the picker's label is `In Latest`. If `show.keepLatest` is not 1, 3, 5, 10 or `Retention.allEpisodes`, add `Text("Newest \(show.keepLatest)").tag(show.keepLatest)`, or the picker shows nothing.
5. `ShowDetailView`: move the Unfollow section **above** the episode list. A show can have thousands of episodes. (The brief was wrong.)
6. `ShowDetailView`: add `.navigationBarTitleDisplayMode(.inline)` and `.safeAreaInset(edge: .bottom) { MessageBar(model: model) }`. Remove its `.navigationDestination`: `ShowsView` already has one for `Episode`.
7. `LatestView` and `ShowsView`: put `.navigationDestination` on the outer `Group`, not on the `List`. The list disappears when it's empty, and an open screen would lose its destination.
8. `RootView`: Ask and Storage lost `.navigationTitle(tab.title)`.
9. `MessageBar`: the close button needs a name for VoiceOver. Use `Label("Dismiss", systemImage: "xmark").labelStyle(.iconOnly)`. Give the bar rounded corners: `.background(.regularMaterial, in: RoundedRectangle(cornerRadius: 12))` and horizontal padding outside it.
10. The bar exists on several tabs, so each message would be announced several times. Remove the announcement from `MessageBar` and put one `.onChange(of: model.message)` on the `TabView` in `RootView`. The initializer has no label: `AccessibilityNotification.Announcement(message.text).post()`.
11. `EpisodeViews`: the date line is built twice. Make one `private func details(of episode: Episode) -> String` that returns the joined date and length, and make the two format functions private. Drop `.accessibilityElement` on the single `Text`.
