#if DEBUG
import Foundation
import RecallLibrary

/// Made-up feeds for UI tests and previews. Debug builds only: CI checks that release builds don't contain this (IOS-ADR-008).
/// Launch with RECALL_SAMPLE_LIBRARY=fresh to start empty, or =keep to open the sample library left by the last launch.
enum SampleLibrary {
    static let address = "https://feeds.example/river"

    @MainActor
    static func requested() throws -> LibraryModel? {
        guard let mode = ProcessInfo.processInfo.environment["RECALL_SAMPLE_LIBRARY"] else { return nil }
        let name = "SampleLibrary" // never the listener's own library
        if mode == "fresh" { try? FileManager.default.removeItem(at: .applicationSupportDirectory.appending(path: name)) }
        return LibraryModel(store: try LibraryLocation.open(folderName: name), reader: SampleReader(), now: RecallPodsApp.milliseconds)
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
