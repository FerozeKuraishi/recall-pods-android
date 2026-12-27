import Foundation

/// Reads SRT, WebVTT or plain text, and groups it into pieces for search.
/// Android's `Transcripts.kt` must give the same result for `contracts/v1/transcript.json`.
enum Transcripts {
    /// One cue, or a whole text without times, which starts at 0.
    struct Segment: Equatable, Sendable {
        var startS: Double
        var text: String
    }

    static func parse(_ raw: String) -> [Segment] {
        []
    }

    /// Joins segments into pieces of about `target` UTF-16 units. Each piece remembers where it starts.
    static func chunk(_ segments: [Segment], target: Int = 1200) -> [Segment] {
        []
    }
}
