import RecallLibrary
import RecallRules
import UIKit

/// The open library with its downloads, and how the app coming and going starts and pauses them (IOS-ADR-009).
@MainActor
final class AppLibrary {
    let model: LibraryModel
    let queue: DownloadQueue
    private let network: @MainActor () -> AsyncStream<NetworkFacts>
    private var backgroundTime = UIBackgroundTaskIdentifier.invalid

    init(store: LibraryStore, files: MediaFiles, reader: any FeedReading, gate: NetworkGate = NetworkGate(),
         runner: any AudioRunning, network: @escaping @MainActor () -> AsyncStream<NetworkFacts>) {
        let model = LibraryModel(store: store, reader: reader, now: RecallPodsApp.milliseconds)
        let queue = DownloadQueue(store: store, files: files, gate: gate, runner: runner, now: RecallPodsApp.milliseconds,
                                  onFinish: { await model.load() })
        model.onChange = { [weak queue] in await queue?.libraryChanged() }
        self.model = model
        self.queue = queue
        self.network = network
    }

    /// Runs as long as the app's window exists.
    func watchNetwork() async {
        for await facts in network() { await queue.networkChanged(facts) }
    }

    func cameToFront() async {
        await queue.activate()
        await model.load() // the first activation can finish or undo an interrupted download
    }

    /// Asks for a few more seconds, so the bytes received so far are recorded before iOS suspends the app.
    func leftFront() {
        endBackgroundTime()
        backgroundTime = UIApplication.shared.beginBackgroundTask { [weak self] in self?.endBackgroundTime() }
        let mine = backgroundTime
        Task {
            await queue.deactivate()
            if mine == backgroundTime { endBackgroundTime() }
        }
    }

    private func endBackgroundTime() {
        guard backgroundTime != .invalid else { return }
        UIApplication.shared.endBackgroundTask(backgroundTime)
        backgroundTime = .invalid
    }
}
