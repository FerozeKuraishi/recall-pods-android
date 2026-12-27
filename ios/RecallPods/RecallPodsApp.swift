import RecallLibrary
import SwiftUI

@main
struct RecallPodsApp: App {
    @State private var opened = RecallPodsApp.open()

    var body: some Scene {
        WindowGroup {
            switch opened {
            case .success(let model):
                RootView(model: model).task { await model.load() }
            case .failure(let problem):
                ContentUnavailableView {
                    Label("Your library couldn't be opened", systemImage: "exclamationmark.triangle")
                } description: {
                    Text(problem == .madeByNewerVersion
                        ? "It was saved by a newer version of Recall Pods. Update the app to open it. Nothing was deleted."
                        : "Nothing was deleted. Unlock your phone, make sure it has free space, then try again.")
                } actions: {
                    Button("Try again") { opened = RecallPodsApp.open() }.buttonStyle(.borderedProminent)
                }
            }
        }
    }

    @MainActor
    private static func open() -> Result<LibraryModel, LibraryError> {
        do {
            #if DEBUG
            if let sample = try SampleLibrary.requested() { return .success(sample) }
            #endif
            return .success(LibraryModel(store: try LibraryLocation.open(), reader: FeedDownloader(), now: milliseconds))
        } catch {
            return .failure(error as? LibraryError ?? .cannotOpen)
        }
    }

    @Sendable nonisolated static func milliseconds() -> Int64 { Int64(Date.now.timeIntervalSince1970 * 1000) }
}
