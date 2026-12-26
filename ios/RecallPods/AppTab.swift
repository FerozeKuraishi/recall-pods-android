/// The app's main screens, in the same order as Android.
enum AppTab: String, CaseIterable, Identifiable {
    case latest, shows, add, ask, storage

    var id: Self { self }
    var title: String {
        switch self {
        case .latest: "Latest"
        case .shows: "Shows"
        case .add: "Add"
        case .ask: "Ask"
        case .storage: "Storage"
        }
    }
    var symbol: String {
        switch self {
        case .latest: "tray"
        case .shows: "square.grid.2x2"
        case .add: "plus.circle"
        case .ask: "text.magnifyingglass"
        case .storage: "internaldrive"
        }
    }
    var emptyTitle: String {
        switch self {
        case .latest: "No episodes here yet"
        case .shows: "Your shelves start here"
        case .add: "Adding shows isn't ready yet"
        case .ask: "Ask isn't ready yet"
        case .storage: "Nothing stored yet"
        }
    }
    var emptyMessage: String {
        switch self {
        case .latest: "Follow a show and its newest episodes will appear here."
        case .shows: "Shows you follow will appear here."
        case .add: "You'll be able to paste a feed link here in a later build."
        case .ask: "You'll be able to search your episodes here in a later build."
        case .storage: "Downloaded episodes will appear here."
        }
    }
}
