import RecallLibrary
import SwiftUI

struct RootView: View {
    let model: LibraryModel
    @State private var selection: AppTab = .latest

    var body: some View {
        TabView(selection: $selection) {
            ForEach(AppTab.allCases) { tab in
                NavigationStack {
                    ContentUnavailableView {
                        Label(tab.emptyTitle, systemImage: tab.symbol)
                    } description: {
                        Text(tab.emptyMessage)
                    } actions: {
                        if tab == .latest || tab == .shows {
                            Button("Find a podcast") {
                                selection = .add
                            }
                            .buttonStyle(.borderedProminent)
                        }
                    }
                    .navigationTitle(tab.title)
                }
                .tabItem {
                    Label(tab.title, systemImage: tab.symbol)
                }
                .tag(tab)
            }
        }
    }
}
