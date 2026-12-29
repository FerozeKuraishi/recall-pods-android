import RecallLibrary
import RecallRules
import UIKit

/// The open library with its downloads, player, cleanup, searches, answers, summaries and export, and how the app coming and going starts and pauses them (IOS-ADR-009).
@MainActor
final class AppLibrary {
    let model: LibraryModel
    let queue: DownloadQueue
    let player: Player
    let cleanup: Cleanup
    let search: Search
    let finder: PodcastFinder
    let connection: AnswerConnection
    let answers: Answers
    let summaries: Summaries
    let export: LibraryExport
    private let indexer: TextIndexer
    private let lockScreen: LockScreen
    private let network: @MainActor () -> AsyncStream<NetworkFacts>
    /// Leaving takes a moment. When the listener is back before it is done, the rest of it must not happen.
    private var isInFront = false
    private var backgroundTime = UIBackgroundTaskIdentifier.invalid

    init(store: LibraryStore, files: MediaFiles, reader: any FeedReading, gate: NetworkGate = NetworkGate(),
         runner: any AudioRunning, transcripts: any TranscriptReading, directory: any PodcastDirectory,
         answerServer: any AnswerServing, secrets: any SecretStoring,
         network: @escaping @MainActor () -> AsyncStream<NetworkFacts>) {
        let model = LibraryModel(store: store, reader: reader, now: RecallPodsApp.milliseconds)
        let search = Search(store: store)
        let connection = AnswerConnection(store: store, server: answerServer, secrets: secrets)
        let answers = Answers(store: store, server: answerServer, connection: connection)
        let summaries = Summaries(store: store, server: answerServer, connection: connection)
        connection.onChange = {
            answers.clear()
            summaries.clear()
        }
        search.onChange = { answers.clear() }
        let indexer = TextIndexer(store: store, reader: transcripts, gate: gate, onChange: {
            await search.refresh()
            await summaries.refresh()
        })
        let queue = DownloadQueue(store: store, files: files, gate: gate, runner: runner, now: RecallPodsApp.milliseconds,
                                  onFinish: {
                                      await model.load()
                                      indexer.update()
                                  })
        model.onChange = { [weak queue] in
            await queue?.libraryChanged()
            indexer.update()
            await search.refresh()
            await summaries.refresh()
        }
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
        self.search = search
        finder = PodcastFinder(directory: directory)
        self.connection = connection
        self.answers = answers
        self.summaries = summaries
        export = LibraryExport(store: store)
        self.indexer = indexer
        self.network = network
    }

    /// Runs as long as the app's window exists.
    func watchNetwork() async {
        for await facts in network() {
            await queue.networkChanged(facts)
            indexer.update()
        }
    }

    /// Transcripts follow the same choice as audio.
    func wifiChoiceChanged() { indexer.update() }

    func cameToFront() async {
        isInFront = true
        await queue.activate()
        guard isInFront else { return } // already left again
        indexer.appOpened()
        await cleanup.appOpened()
        await model.load() // the first activation can finish or undo an interrupted download
    }

    /// Asks for a few more seconds, so the bytes received and the listener's place are recorded before iOS suspends the app.
    func leftFront() {
        isInFront = false
        answers.stop()
        summaries.stop()
        endBackgroundTime()
        backgroundTime = UIApplication.shared.beginBackgroundTask { [weak self] in self?.endBackgroundTime() }
        let mine = backgroundTime
        let text = Task { if !isInFront { await indexer.stop() } }
        Task {
            await player.checkpoint()
            if !isInFront { await queue.deactivate() }
            await text.value
            if mine == backgroundTime { endBackgroundTime() }
        }
    }

    private func endBackgroundTime() {
        guard backgroundTime != .invalid else { return }
        UIApplication.shared.endBackgroundTask(backgroundTime)
        backgroundTime = .invalid
    }
}
