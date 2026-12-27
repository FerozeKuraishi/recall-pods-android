# IOS-06E, step 1 · Tests for the download screens

Return complete FILE blocks for exactly two files. Don't change any other file. No force unwraps, no `[0]`, no `try!`.

## `ios/RecallLibrary/Tests/RecallLibraryTests/DownloadStatusTests.swift` (new)
`import XCTest`, `@testable import RecallLibrary`, `final class DownloadStatusTests: XCTestCase`. `DownloadStatus` is a stub for now, so the tests compile and fail.
A private helper `transfer(_ phase: Transfer.Phase, wait: Transfer.Wait? = nil) -> Transfer` fills the other fields with any values.
1. `testEveryPhaseHasAStatus`: `DownloadStatus(transfer:isSaved:problem:)` gives: no transfer and not saved → `.notDownloaded`. Saved → `.saved`, even if a transfer is also given.
   `.queued` → `.queued`. `.downloading` → `.downloading`. `.promoting` → `.saving`. `.cancelled` → `.cancelled`. `.failed` with problem `.unreachable` → `.failed(.unreachable)`, without one → `.failed(nil)`.
   `.waiting` with wait `.wifi` → `.waitingForWifi`, `.connection` → `.waitingForConnection`, `.appClosed` → `.paused`, nil → `.paused`.
2. `testEveryStatusSaysWhatHappens`: exact `text`, from this table. 3. `testEveryStatusOffersOneAction`: exact `action`.

| Status | text | action |
| --- | --- | --- |
| `.notDownloaded` | Not downloaded | `.download` |
| `.queued` | Waiting its turn | `.cancel` |
| `.downloading` | Downloading | `.cancel` |
| `.waitingForWifi` | Waiting for Wi-Fi | `.cancel` |
| `.waitingForConnection` | Waiting for a connection | `.cancel` |
| `.paused` | Paused | `.cancel` |
| `.saving` | Saving | nil |
| `.cancelled` | Download cancelled | `.download` |
| `.saved` | Downloaded | `.remove` |
| `.failed(...)` | see below | `.tryAgain` |

4. `testFailuresAreExplained`: nil → `The download failed.` `.badAddress` and `.redirectRefused` → `The link isn't secure, so it wasn't opened.` `.status(401)` and `.status(403)` → `The server refused access (HTTP 401).` with the right number. `.status(404)` and `.status(410)` → `The audio is no longer at this address (HTTP 404).` `.status(503)` → `The server answered with an error (HTTP 503).` `.unreachable` → `Could not reach the server.` `.notAudio` → `The server didn't send audio.` `.tooLarge` → `The file is too large.` `.incomplete` and `.badReply` → `The download was cut short.` `.cannotSave` → `The file couldn't be saved. Check that the phone has free space.`

## `ios/RecallPodsUITests/AppShellUITests.swift` (change)
Keep every existing helper and test, except where named here.
- `launch(_ mode: String, network: String = "wifi")` also sets `app.launchEnvironment["RECALL_SAMPLE_NETWORK"] = network`. The sample app then pretends to be on `wifi` or `cellular`.
- New helper `tapButton(_ label: String, in app: XCUIApplication)`: `app.buttons[label].firstMatch`, wait 5 s, assert, tap.
- In `testUnfollowAsksFirst`, before opening Shows: open Latest and `expect("Downloaded", in: app)`. A show with downloads can be unfollowed too.

New tests, each with `continueAfterFailure = false`. The sample feed downloads its three newest episodes by itself in about a second each. "Bridges and mills" always fails with HTTP 404.
1. `testDownloadsAreListedAndCanBeRemoved`: launch fresh, follow the sample feed, expect "Following River Journal.". Open Latest, expect "Downloaded", shot "Latest downloaded". Open Storage, expect "On this phone" and "The estuary", shot "Storage with downloads".
   Tap `app.staticTexts["The estuary"].firstMatch`, tapButton "Remove download", shot "Remove download", then tap the confirmation button "Remove from this phone" with tapButton. Expect "Not downloaded". `app.buttons["Download"]` exists.
2. `testWaitsForWifiUntilMobileDataIsAllowed`: launch fresh with network `cellular`, follow, expect "Following River Journal.". Open Latest, expect "Waiting for Wi-Fi", shot "Waiting for Wi-Fi". Open Storage. `let wifiOnly = app.switches["Unmetered Wi-Fi only"].firstMatch`, wait 5 s, assert, tap `wifiOnly.switches.firstMatch` if it exists, otherwise `wifiOnly`. Expect "On this phone". Open Latest, expect "Downloaded".
3. `testAFailedDownloadIsExplained`: launch fresh, follow, expect "Following River Journal.". Open Shows, tap "River Journal", swipe up, tap `app.staticTexts["Bridges and mills"].firstMatch` after waiting for it, expect "Not downloaded", tapButton "Download", expect "The audio is no longer at this address (HTTP 404).", shot "Failed download". `app.buttons["Try again"]` exists.
