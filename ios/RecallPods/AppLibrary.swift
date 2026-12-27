import RecallLibrary
import RecallRules
import UIKit

/// The open library with its downloads, player and cleanup, and how the app coming and going starts and pauses them (IOS-ADR-009).
@MainActor
final class AppLibrary {
    let model: LibraryModel
    let queue: DownloadQueue
    let player: Player
    let cleanup: Cleanup
    private let lockScreen: LockScreen
    private let network: @MainActor () -> AsyncStream<NetworkFacts>
    private var backgroundTime = UIBackgroundTaskIdentifier.invalid

    init(store: LibraryStore, files: MediaFiles, reader: any FeedReading, gate: NetworkGate = NetworkGate(),
         runner: any AudioRunning, network: @escaping @MainActor () -> AsyncStream<NetworkFacts>) {
        let model = LibraryModel(store: store, reader: reader, now: RecallPodsApp.milliseconds)
        let queue = DownloadQueue(store: store, files: files, gate: gate, runner: runner, now: RecallPodsApp.milliseconds,
                                  onFinish: { await model.load() })
        model.onChange = { [weak queue] in await queue?.libraryChanged() }
        // Sample libraries play real files too, so there is only one engine.
        let player = Player(store: store, files: files, engine: SystemAudioEngine(), now: RecallPodsApp.milliseconds,
                            onPlayed: { await model.load() })
        cleanup = Cleanup(store: store, files: files, now: RecallPodsApp.milliseconds, onFinish: { [weak queue] in
            await queue?.libraryChanged()
            await model.load()
        })
        self.model = model
        self.player = player
        lockScreen = LockScreen(player: player)
        self.queue = queue
        self.network = network
    }

    /// Runs as long as the app's window exists.
    func watchNetwork() async {
        for await facts in network() { await queue.networkChanged(facts) }
    }

    func cameToFront() async {
        await queue.activate()
        await cleanup.appOpened()
        await model.load() // the first activation can finish or undo an interrupted download
    }

    /// Asks for a few more seconds, so the bytes received and the listener's place are recorded before iOS suspends the app.
    func leftFront() {
        endBackgroundTime()
        backgroundTime = UIApplication.shared.beginBackgroundTask { [weak self] in self?.endBackgroundTime() }
        let mine = backgroundTime
        Task {
            await player.checkpoint()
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
