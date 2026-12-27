# IOS-03A, step 2 · The iPhone app shell

Replace exactly three files with complete FILE blocks: `ios/RecallPods/AppTab.swift`, `ios/RecallPods/LibraryRules.swift` and `ios/RecallPods/RootView.swift`.
Don't change any other file. The tests below are read-only. Swift 6 language mode, SwiftUI, iOS 17 or later. No force unwraps, no network, no storage, no logging.

## `AppTab.swift`
Keep the enum and its cases. Fill in each value exactly, with SF Symbols that exist in iOS 17:

| case | title | symbol | emptyTitle | emptyMessage |
| --- | --- | --- | --- | --- |
| latest | Latest | tray | No episodes here yet | Follow a show and its newest episodes will appear here. |
| shows | Shows | square.grid.2x2 | Your shelves start here | Shows you follow will appear here. |
| add | Add | plus.circle | Adding shows isn't ready yet | You'll be able to paste a feed link here in a later build. |
| ask | Ask | text.magnifyingglass | Ask isn't ready yet | You'll be able to search your episodes here in a later build. |
| storage | Storage | internaldrive | Nothing stored yet | Downloaded episodes will appear here. |

Use a straight apostrophe in the text, because the tests do.

## `LibraryRules.swift`
Keep the signature. Call `Retention.plan` once with the app's defaults: newest 3, automatic cleanup on, one day of grace (`Retention.dayMs`),
both delete switches on, no download age limit. The loaded episode, if any, is the only protected ID. No copy of the rule itself.

## `RootView.swift`
- `@State private var selection: AppTab = .latest` and a `TabView(selection:)` with one entry per `AppTab.allCases`, using `.tabItem { Label(tab.title, systemImage: tab.symbol) }` and `.tag(tab)`.
- Each tab holds its own `NavigationStack` with `.navigationTitle(tab.title)` and a `ContentUnavailableView` that has a label, a description and actions.
- On Latest and Shows only, the actions hold a `Button("Find a podcast")` with `.buttonStyle(.borderedProminent)` that sets `selection = .add`.
- Use system fonts and semantic colors only, so Dynamic Type, dark mode and VoiceOver work. Tint comes from the asset catalog. Don't set colors.
- Keep the `#Preview`.
