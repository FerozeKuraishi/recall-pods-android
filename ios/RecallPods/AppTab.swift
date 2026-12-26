/// The app's main screens, in the same order as Android.
enum AppTab: String, CaseIterable, Identifiable {
    case latest, shows, add, ask, storage

    var id: Self { self }
    var title: String { "" }
    var symbol: String { "" }
    var emptyTitle: String { "" }
    var emptyMessage: String { "" }
}
