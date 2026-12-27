#if DEBUG
import Foundation
import RecallLibrary
import RecallRules

/// Made-up feeds for UI tests and previews. Debug builds only: CI checks that release builds don't contain this (IOS-ADR-008).
/// Launch with RECALL_SAMPLE_LIBRARY=fresh to start empty, or =keep to open the sample library left by the last launch.
/// RECALL_SAMPLE_NETWORK=cellular pretends that there is only mobile data. Otherwise it is Wi-Fi.
enum SampleLibrary {
    static let address = "https://feeds.example/river"

    @MainActor
    static func requested() throws -> AppLibrary? {
        guard let mode = ProcessInfo.processInfo.environment["RECALL_SAMPLE_LIBRARY"] else { return nil }
        let name = "SampleLibrary" // never the listener's own library
        if mode == "fresh" { try? FileManager.default.removeItem(at: .applicationSupportDirectory.appending(path: name)) }
        let store = try LibraryLocation.open(folderName: name)
        let files = try LibraryLocation.audio(folderName: name)
        let gate = NetworkGate()
        let isWifi = ProcessInfo.processInfo.environment["RECALL_SAMPLE_NETWORK"] != "cellular"
        let facts = NetworkFacts(usable: true, wifi: isWifi, cellular: !isWifi, wired: false, otherTransport: false, expensive: !isWifi, constrained: false)
        return AppLibrary(store: store, files: files, reader: SampleReader(), gate: gate,
                          runner: SampleRunner(store: store, files: files, gate: gate, folder: LibraryLocation.audioFolder(name)),
                          network: { AsyncStream { $0.yield(facts) } })
    }
}

/// Pretends to download: a second of waiting, then a file of zeros. The second episode's audio is always gone.
struct SampleRunner: AudioRunning {
    let store: LibraryStore
    let files: MediaFiles
    let gate: NetworkGate
    let folder: URL

    func run(_ transfer: Transfer) async -> DownloadOutcome {
        let id = transfer.generation
        do {
            switch gate.decision {
            case .allowed: break
            case .waitForWifi: try await store.wait(id, for: .wifi); return .waiting(.wifi)
            case .waitForConnection: try await store.wait(id, for: .connection); return .waiting(.connection)
            }
            try await store.recordProgress(id, bytes: 0, validator: nil)
            try await Task.sleep(for: .seconds(1))
            if transfer.episodeId == 2 { try await store.fail(id); return .failed(.status(404)) }
            let audio = Data(count: 3_000_000)
            try audio.write(to: folder.appending(path: "\(id).part")) // the name MediaFiles expects
            try await store.promote(id, bytes: Int64(audio.count), files: files, now: RecallPodsApp.milliseconds())
            return .finished
        } catch { return .stopped }
    }
}

/// Answers without the network. Any address except the sample one is unreachable.
struct SampleReader: FeedReading {
    func read(_ address: FeedAddress) async throws -> ParsedFeed {
        guard address.text == SampleLibrary.address else { throw FeedError.unreachable }
        let titles = ["The spring", "Bridges and mills", "A long, slow bend through the water meadows", "Ferries", "The estuary"]
        return ParsedFeed(title: "River Journal", author: "Example Radio", episodes: titles.enumerated().map { index, title in
            ParsedEpisode(
                guid: "river-\(index + 1)", title: title, pubTs: 1_788_256_800_000 + Int64(index) * 604_800_000,
                audioUrl: "https://feeds.example/\(index + 1).mp3", durationS: 1500 + index * 600,
                description: "Show notes for \u{201C}\(title)\u{201D}.\nRecorded on the river bank.")
        })
    }
}
#endif
