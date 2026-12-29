import RecallLibrary
import SwiftUI

struct RootView: View {
    let model: LibraryModel
    let queue: DownloadQueue
    @State private var selection: AppTab = .latest
    @Environment(Player.self) private var player

    var body: some View {
        TabView(selection: $selection) {
            ForEach(AppTab.allCases) { tab in
                tabContent(tab)
                    .tabItem {
                        Label(tab.title, systemImage: tab.symbol)
                    }
                    .tag(tab)
            }
        }
        .onChange(of: selection) { model.message = nil }
        .onChange(of: player.problem) { _, problem in
            if let problem { AccessibilityNotification.Announcement(problem).post() }
        }
        .onChange(of: model.message, initial: true) { _, newValue in
            if let newValue {
                AccessibilityNotification.Announcement(newValue.text).post()
            }
        }
    }

    @ViewBuilder
    private func tabContent(_ tab: AppTab) -> some View {
        NavigationStack {
            switch tab {
            case .latest:
                LatestView(model: model, queue: queue, onFind: { selection = .add })
            case .shows:
                ShowsView(model: model, queue: queue, onFind: { selection = .add })
            case .add:
                AddView(model: model)
            case .ask:
                AskView(model: model, queue: queue, onFind: { selection = .add })
            case .storage:
                StorageView(model: model, queue: queue)
            }
        }
    }
}

struct EmptyTab: View {
    let tab: AppTab
    var onFind: (() -> Void)?

    var body: some View {
        ContentUnavailableView {
            Label(tab.emptyTitle, systemImage: tab.symbol)
        } description: {
            Text(tab.emptyMessage).foregroundStyle(Color.quietText)
        } actions: {
            if let onFind {
                Button("Find a podcast") { onFind() }
                    .buttonStyle(MainButtonStyle())
            }
        }
        .scrollsWhenTooTall()
    }
}
