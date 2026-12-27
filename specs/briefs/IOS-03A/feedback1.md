# Review of the app shell, round 1

`AppTab.swift` and `LibraryRules.swift` are accepted. Fix two mistakes in `ios/RecallPods/RootView.swift` with EDIT blocks. Change nothing else.

1. The `Label` inside `ContentUnavailableView` must show `tab.emptyTitle`, not `tab.title`.
2. `.navigationTitle(tab.title)` is attached to the `NavigationStack`, so no title appears. Attach it to the `ContentUnavailableView` inside the stack.
   `.tabItem` and `.tag` stay on the `NavigationStack`.
