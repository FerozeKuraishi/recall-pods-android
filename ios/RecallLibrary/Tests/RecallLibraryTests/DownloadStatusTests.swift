import XCTest
@testable import RecallLibrary

final class DownloadStatusTests: XCTestCase {

    private func transfer(_ phase: Transfer.Phase, wait: Transfer.Wait? = nil) -> Transfer {
        Transfer(episodeId: 1, generation: 1, phase: phase, bytes: 0, validator: nil, attempts: 0, wait: wait)
    }

    func testEveryPhaseHasAStatus() {
        XCTAssertEqual(DownloadStatus(transfer: nil, isSaved: false, problem: nil), .notDownloaded)
        XCTAssertEqual(DownloadStatus(transfer: nil, isSaved: true, problem: nil), .saved)
        XCTAssertEqual(DownloadStatus(transfer: transfer(.queued), isSaved: false, problem: nil), .queued)
        XCTAssertEqual(DownloadStatus(transfer: transfer(.downloading), isSaved: false, problem: nil), .downloading)
        XCTAssertEqual(DownloadStatus(transfer: transfer(.promoting), isSaved: false, problem: nil), .saving)
        XCTAssertEqual(DownloadStatus(transfer: transfer(.cancelled), isSaved: false, problem: nil), .cancelled)
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .unreachable), .failed(.unreachable))
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: nil), .failed(nil))
        XCTAssertEqual(DownloadStatus(transfer: transfer(.waiting, wait: .wifi), isSaved: false, problem: nil), .waitingForWifi)
        XCTAssertEqual(DownloadStatus(transfer: transfer(.waiting, wait: .connection), isSaved: false, problem: nil), .waitingForConnection)
        XCTAssertEqual(DownloadStatus(transfer: transfer(.waiting, wait: .appClosed), isSaved: false, problem: nil), .paused)
        XCTAssertEqual(DownloadStatus(transfer: transfer(.waiting, wait: nil), isSaved: false, problem: nil), .paused)
    }

    func testEveryStatusSaysWhatHappens() {
        XCTAssertEqual(DownloadStatus(transfer: nil, isSaved: false, problem: nil).text, "Not downloaded")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.queued), isSaved: false, problem: nil).text, "Waiting its turn")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.downloading), isSaved: false, problem: nil).text, "Downloading")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.waiting, wait: .wifi), isSaved: false, problem: nil).text, "Waiting for Wi-Fi")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.waiting, wait: .connection), isSaved: false, problem: nil).text, "Waiting for a connection")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.waiting, wait: .appClosed), isSaved: false, problem: nil).text, "Paused")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.promoting), isSaved: false, problem: nil).text, "Saving")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.cancelled), isSaved: false, problem: nil).text, "Download cancelled")
        XCTAssertEqual(DownloadStatus(transfer: nil, isSaved: true, problem: nil).text, "Downloaded")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: nil).text, "The download failed.")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .badAddress).text, "The link isn't secure, so it wasn't opened.")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .redirectRefused).text, "The link isn't secure, so it wasn't opened.")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .status(401)).text, "The server refused access (HTTP 401).")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .status(403)).text, "The server refused access (HTTP 403).")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .status(404)).text, "The audio is no longer at this address (HTTP 404).")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .status(410)).text, "The audio is no longer at this address (HTTP 404).")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .status(503)).text, "The server answered with an error (HTTP 503).")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .unreachable).text, "Could not reach the server.")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .notAudio).text, "The server didn't send audio.")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .tooLarge).text, "The file is too large.")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .incomplete).text, "The download was cut short.")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .badReply).text, "The download was cut short.")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .cannotSave).text, "The file couldn't be saved. Check that the phone has free space.")
    }

    func testEveryStatusOffersOneAction() {
        XCTAssertEqual(DownloadStatus(transfer: nil, isSaved: false, problem: nil).action, .download)
        XCTAssertEqual(DownloadStatus(transfer: transfer(.queued), isSaved: false, problem: nil).action, .cancel)
        XCTAssertEqual(DownloadStatus(transfer: transfer(.downloading), isSaved: false, problem: nil).action, .cancel)
        XCTAssertEqual(DownloadStatus(transfer: transfer(.waiting, wait: .wifi), isSaved: false, problem: nil).action, .cancel)
        XCTAssertEqual(DownloadStatus(transfer: transfer(.waiting, wait: .connection), isSaved: false, problem: nil).action, .cancel)
        XCTAssertEqual(DownloadStatus(transfer: transfer(.waiting, wait: .appClosed), isSaved: false, problem: nil).action, .cancel)
        XCTAssertEqual(DownloadStatus(transfer: transfer(.promoting), isSaved: false, problem: nil).action, nil)
        XCTAssertEqual(DownloadStatus(transfer: transfer(.cancelled), isSaved: false, problem: nil).action, .download)
        XCTAssertEqual(DownloadStatus(transfer: nil, isSaved: true, problem: nil).action, .remove)
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: nil).action, .tryAgain)
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .unreachable).action, .tryAgain)
    }

    func testFailuresAreExplained() {
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: nil).text, "The download failed.")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .badAddress).text, "The link isn't secure, so it wasn't opened.")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .redirectRefused).text, "The link isn't secure, so it wasn't opened.")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .status(401)).text, "The server refused access (HTTP 401).")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .status(403)).text, "The server refused access (HTTP 403).")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .status(404)).text, "The audio is no longer at this address (HTTP 404).")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .status(410)).text, "The audio is no longer at this address (HTTP 404).")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .status(503)).text, "The server answered with an error (HTTP 503).")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .unreachable).text, "Could not reach the server.")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .notAudio).text, "The server didn't send audio.")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .tooLarge).text, "The file is too large.")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .incomplete).text, "The download was cut short.")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .badReply).text, "The download was cut short.")
        XCTAssertEqual(DownloadStatus(transfer: transfer(.failed), isSaved: false, problem: .cannotSave).text, "The file couldn't be saved. Check that the phone has free space.")
    }
}
