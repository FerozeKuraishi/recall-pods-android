import RecallLibrary
import SwiftUI

struct RootView: View {
    let model: LibraryModel
    let queue: DownloadQueue
    @State private var selection: AppTab = .latest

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
                EmptyTab(tab: tab).navigationTitle(tab.title)
                    .safeAreaInset(edge: .bottom) { MessageBar(model: model) }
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
            Text(tab.emptyMessage)
        } actions: {
            if let onFind {
                Button("Find a podcast") { onFind() }
                    .buttonStyle(.borderedProminent)
            }
        }
    }
}
