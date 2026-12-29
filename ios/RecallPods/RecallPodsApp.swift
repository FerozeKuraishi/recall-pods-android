import RecallLibrary
import SwiftUI

@main
struct RecallPodsApp: App {
    @State private var opened = RecallPodsApp.open()
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            switch opened {
            case .success(let library):
                RootView(model: library.model, queue: library.queue)
                    .environment(library.player)
                    .environment(library.cleanup)
                    .environment(library.search)
                    .environment(library.finder)
                    .environment(library.connection)
                    .environment(library.answers)
                    .environment(library.summaries)
                    .environment(library.export)
                    #if DEBUG
                    .preferredColorScheme(SampleLibrary.colorScheme)
                    #endif
                    .task { await library.model.load() }
                    .task { await library.connection.load() }
                    .task { await library.watchNetwork() }
                    .onChange(of: library.queue.wifiOnly) { library.wifiChoiceChanged() }
                    .onChange(of: scenePhase, initial: true) { _, phase in
                        // Inactive is only a moment, such as Control Center, so nothing stops for it.
                        switch phase {
                        case .active: Task { await library.cameToFront() }
                        case .background: library.leftFront()
                        default: break
                        }
                    }
            case .failure(let problem):
                ContentUnavailableView {
                    Label("Your library couldn't be opened", systemImage: "exclamationmark.triangle")
                } description: {
                    Text(problem == .madeByNewerVersion
                        ? "It was saved by a newer version of Recall Pods. Update the app to open it. Nothing was deleted."
                        : "Nothing was deleted. Unlock your phone, make sure it has free space, then try again.").foregroundStyle(Color.quietText)
                } actions: {
                    Button("Try again") { opened = RecallPodsApp.open() }.buttonStyle(MainButtonStyle())
                }
            }
        }
    }

    @MainActor
    private static func open() -> Result<AppLibrary, LibraryError> {
        do {
            #if DEBUG
            if let sample = try SampleLibrary.requested() { return .success(sample) }
            #endif
            let store = try LibraryLocation.open()
            let files = try LibraryLocation.audio()
            let gate = NetworkGate()
            let runner = AudioDownloader(store: store, files: files, decision: { gate.decision }, now: milliseconds)
            return .success(AppLibrary(store: store, files: files, reader: FeedDownloader(), gate: gate, runner: runner,
                                       transcripts: TranscriptDownloader(gate: gate), directory: AppleDirectory(),
                                       answerServer: AnswerServer(), secrets: Keychain(service: "answer-server"), network: NetworkMonitor.facts))
        } catch {
            return .failure(error as? LibraryError ?? .cannotOpen)
        }
    }

    @Sendable nonisolated static func milliseconds() -> Int64 { Int64(Date.now.timeIntervalSince1970 * 1000) }
}
