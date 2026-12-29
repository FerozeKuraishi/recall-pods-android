#if DEBUG
import Foundation
import RecallLibrary
import RecallRules
import SwiftUI

/// Made-up feeds for UI tests and previews. Debug builds only: CI checks that release builds don't contain this (IOS-ADR-008).
/// Launch with RECALL_SAMPLE_LIBRARY=fresh to start empty, or =keep to open the sample library left by the last launch.
/// RECALL_SAMPLE_NETWORK=cellular pretends that there is only mobile data. Otherwise it is Wi-Fi.
enum SampleLibrary {
    static let address = "https://feeds.example/river"
    /// Looks like a private feed: it has a key.
    static let privateAddress = "https://feeds.example/lake?key=sample"

    /// RECALL_SAMPLE_APPEARANCE=dark. Otherwise the phone's own setting.
    static var colorScheme: ColorScheme? { ProcessInfo.processInfo.environment["RECALL_SAMPLE_APPEARANCE"] == "dark" ? .dark : nil }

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
                          transcripts: SampleTranscripts(), directory: SampleDirectory(),
                          answerServer: SampleAnswers(), secrets: Keychain(service: "sample-answer-server"), network: { AsyncStream { $0.yield(facts) } })
    }
}

/// Pretends to download: a second of waiting, then six minutes of silence. The second episode's audio is always gone.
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
            let audio = Self.silence(seconds: 375)
            try audio.write(to: folder.appending(path: "\(id).part")) // the name MediaFiles expects
            try await store.promote(id, bytes: Int64(audio.count), files: files, now: RecallPodsApp.milliseconds())
            return .finished
        } catch { return .stopped }
    }

    /// A WAV file: 8000 samples a second, one byte each, 128 is silence.
    static func silence(seconds: Int) -> Data {
        func bytes(_ value: Int, _ count: Int) -> [UInt8] { (0..<count).map { UInt8(truncatingIfNeeded: value >> (8 * $0)) } }
        let size = seconds * 8000
        let header = Array("RIFF".utf8) + bytes(36 + size, 4) + Array("WAVEfmt ".utf8) + bytes(16, 4) + bytes(1, 2) + bytes(1, 2)
            + bytes(8000, 4) + bytes(8000, 4) + bytes(1, 2) + bytes(8, 2) + Array("data".utf8) + bytes(size, 4)
        return Data(header) + Data(repeating: 128, count: size)
    }
}

/// The newest episode has a transcript that starts after some music.
struct SampleTranscripts: TranscriptReading {
    func read(_ address: FeedAddress) async throws -> String {
        """
        WEBVTT

        00:12.000 --> 00:18.000
        <v Ada>We are at the estuary, where the river meets the sea.

        00:19.000 --> 00:25.000
        A kingfisher is sitting on the old ferry post, waiting for the tide to turn.
        """
    }
}

/// Knows two made-up shows, whatever the word "river" is used for. The second one's feed is always unreachable.
struct SampleDirectory: PodcastDirectory {
    func find(_ request: DirectoryRequest) async throws -> [FoundPodcast] {
        guard case .name(let name) = request, name.localizedCaseInsensitiveContains("river") else { return [] }
        return [FoundPodcast(title: "River Journal", author: "Example Radio", feedUrl: SampleLibrary.address),
                FoundPodcast(title: "Rivers at Night", author: "Lake Audio", feedUrl: "https://feeds.example/night")]
    }
}

/// Writes the same answer to every question and the same summary of every episode, a few words at a time. Any address except the sample one is unreachable.
struct SampleAnswers: AnswerServing {
    func models(_ access: ServerAccess) async throws -> [String] {
        guard access.address.label == "answers.example" else { throw AnswerError.unreachable }
        guard access.key == "sample" else { throw AnswerError.refused }
        return ["river-small", "river-large"]
    }

    func answer(_ access: ServerAccess, model: String, system: String, prompt: String) -> AsyncThrowingStream<String, any Error> {
        let isSummary = prompt.hasPrefix("Summarize this episode")
        let reply = isSummary ? "At the estuary, a kingfisher waits for the tide." : "The kingfisher waits on the old ferry post until the tide turns [1]."
        let isSlow = prompt.contains(isSummary ? "slow bend" : "slowly")
        return AsyncThrowingStream { continuation in
            let work = Task {
                var text = ""
                do {
                    for word in reply.split(separator: " ") {
                        try await Task.sleep(for: .milliseconds(isSlow ? 1500 : 100))
                        text += (text.isEmpty ? "" : " ") + word
                        continuation.yield(text)
                    }
                    continuation.finish()
                } catch { continuation.finish(throwing: error) }
            }
            continuation.onTermination = { _ in work.cancel() }
        }
    }
}

/// Answers without the network. Any address except the sample one is unreachable.
struct SampleReader: FeedReading {
    func read(_ address: FeedAddress) async throws -> ParsedFeed {
        if address.text == SampleLibrary.privateAddress {
            return ParsedFeed(title: "Lake Letters", episodes: [
                ParsedEpisode(guid: "lake-1", title: "Still water", pubTs: 1_788_000_000_000, audioUrl: "https://feeds.example/lake.mp3"),
            ])
        }
        guard address.text == SampleLibrary.address else { throw FeedError.unreachable }
        let titles = ["The spring", "Bridges and mills", "A long, slow bend through the water meadows", "Ferries", "The estuary"]
        return ParsedFeed(title: "River Journal", author: "Example Radio", episodes: titles.enumerated().map { index, title in
            ParsedEpisode(
                guid: "river-\(index + 1)", title: title, pubTs: 1_788_256_800_000 + Int64(index) * 604_800_000,
                audioUrl: "https://feeds.example/\(index + 1).mp3", durationS: 1500 + index * 600,
                description: "Show notes for \u{201C}\(title)\u{201D}.\nRecorded on the river bank.",
                transcriptUrl: index == titles.count - 1 ? "https://feeds.example/5.vtt" : nil)
        })
    }
}
#endif
