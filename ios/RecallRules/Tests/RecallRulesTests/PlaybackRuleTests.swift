import XCTest
@testable import RecallRules

final class PlaybackRuleTests: XCTestCase {

    // MARK: - positionToSave

    func testTheStoppingPlaceIsSaved() {
        XCTAssertEqual(PlaybackRule.positionToSave(84_999, durationMs: 90_000, ended: false), 84_999)
        XCTAssertEqual(PlaybackRule.positionToSave(85_000, durationMs: 90_000, ended: false), 0)
        XCTAssertEqual(PlaybackRule.positionToSave(85_000, durationMs: nil, ended: false), 85_000)
        XCTAssertEqual(PlaybackRule.positionToSave(85_000, durationMs: 0, ended: false), 85_000)
        XCTAssertEqual(PlaybackRule.positionToSave(-1, durationMs: 90_000, ended: false), 0)
        XCTAssertEqual(PlaybackRule.positionToSave(10_000, durationMs: 90_000, ended: true), 0)
        XCTAssertEqual(PlaybackRule.positionToSave(10_000, durationMs: nil, ended: true), 0)
        XCTAssertEqual(PlaybackRule.positionToSave(Int64.max, durationMs: nil, ended: false), Int64.max)
    }

    // MARK: - start

    func testStartingUsesTheRealLength() {
        XCTAssertEqual(PlaybackRule.start(savedMs: 12_000, durationMs: 90_000), 12_000)
        XCTAssertEqual(PlaybackRule.start(savedMs: 90_000, durationMs: 90_000), 0)
        XCTAssertEqual(PlaybackRule.start(savedMs: 95_000, durationMs: 90_000), 0)
        XCTAssertEqual(PlaybackRule.start(savedMs: 95_000, durationMs: nil), 95_000)
        XCTAssertEqual(PlaybackRule.start(savedMs: -5, durationMs: 90_000), 0)
    }

    // MARK: - seek

    func testSkippingStaysInsideTheEpisode() {
        XCTAssertEqual(PlaybackRule.seek(to: 100_000, durationMs: 90_000), 90_000)
        XCTAssertEqual(PlaybackRule.seek(to: -15_000, durationMs: 90_000), 0)
        XCTAssertEqual(PlaybackRule.seek(to: 100_000, durationMs: nil), 100_000)
        XCTAssertEqual(PlaybackRule.seek(to: 100_000, durationMs: 0), 100_000)
        XCTAssertEqual(PlaybackRule.seek(to: 30_000, durationMs: 90_000), 30_000)
    }

    // MARK: - AudioFileType.mime

    func testTheFileTypeComesFromTheFirstBytes() {
        // MP3 with ID3v2 tag
        XCTAssertEqual(AudioFileType.mime(of: Array("ID3".utf8) + [0, 0, 0, 0]), "audio/mpeg")
        // MP3 without ID3 — MPEG frame sync
        XCTAssertEqual(AudioFileType.mime(of: [0xFF, 0xFB, 0x90, 0x00]), "audio/mpeg")
        XCTAssertEqual(AudioFileType.mime(of: [0xFF, 0xF3, 0, 0]), "audio/mpeg")
        // AAC ADTS: the same sync, but both layer bits are 0
        XCTAssertEqual(AudioFileType.mime(of: [0xFF, 0xF1, 0, 0]), "audio/aac")
        XCTAssertEqual(AudioFileType.mime(of: [0xFF, 0xF9, 0, 0]), "audio/aac")
        // MP4 / M4A
        XCTAssertEqual(AudioFileType.mime(of: [0, 0, 0, 0] + Array("ftypM4A ".utf8)), "audio/mp4")
        // WAV
        XCTAssertEqual(AudioFileType.mime(of: Array("RIFF".utf8) + [0, 0, 0, 0] + Array("WAVE".utf8)), "audio/wav")
        // FLAC
        XCTAssertEqual(AudioFileType.mime(of: Array("fLaC".utf8)), "audio/flac")
        // Unknown
        XCTAssertNil(AudioFileType.mime(of: []))
        XCTAssertNil(AudioFileType.mime(of: [0xFF]))
        XCTAssertNil(AudioFileType.mime(of: Array("<htm".utf8)))
        XCTAssertNil(AudioFileType.mime(of: Array("RIFF".utf8)))
        XCTAssertNil(AudioFileType.mime(of: [0xFF, 0x00, 0, 0]))
    }
}
