# IOS-06E, step 2 · Download status and screens

SwiftUI, iOS 17 minimum, Swift 6 mode. Return complete FILE blocks for exactly these files. Tests, `LibraryModel` and `DownloadQueue` are read-only.
No networking, file access, logging, timers, force unwraps or new dependencies. System text styles and colors only. No fixed heights.

## `ios/RecallLibrary/Sources/RecallLibrary/DownloadStatus.swift`
Fill in the stub so `DownloadStatusTests` passes. Keep its public names. No imports. Texts use a straight apostrophe, exactly as in the tests.

## `ios/RecallPods/DownloadViews.swift` (new)
- `struct DownloadLine: View` with `status: DownloadStatus` and `var bytes: Int64 = 0`. A `Label` in `.caption`, secondary color, red for failures. Text is `status.text`, followed by ` · 12 MB` when bytes is above 0, formatted with `bytes.formatted(.byteCount(style: .file))`.
  Symbols: notDownloaded `icloud.and.arrow.down`, queued `clock`, downloading `arrow.down.circle`, waitingForWifi `wifi.exclamationmark`, waitingForConnection `wifi.slash`, paused `pause.circle`, saving `square.and.arrow.down`, cancelled `xmark.circle`, saved `checkmark.circle.fill`, failed `exclamationmark.triangle`.
- `struct DownloadControl: View` with `model: LibraryModel`, `queue: DownloadQueue`, `episodeId: Int64`. A leading `VStack` with `DownloadLine(status:bytes:)` and one button for `status.action`: "Download" and "Try again" call `await queue.download(episodeId)`, "Cancel download" calls `await queue.cancel(episodeId)`, "Remove download" is destructive and asks first.
  Buttons use `.buttonStyle(.bordered)`. The status is `queue.status(of: episodeId)` and the bytes are `queue.bytes(of: episodeId)`.
  Asking first: `.confirmationDialog("Remove this download?", isPresented:, titleVisibility: .visible)` with a destructive button "Remove from this phone" and the message `The episode stays in its show. It won't download again unless you ask.` If `await queue.remove(episodeId)` is false, set `model.message = LibraryModel.Message(text: "The download couldn't be removed. Try again.", isError: true)`.

## `ios/RecallPods/StorageView.swift` (new)
`struct StorageView: View` with `model` and `queue`. A `List`:
1. Section with `Toggle("Unmetered Wi-Fi only", isOn:)`. The binding reads `queue.wifiOnly` and calls `await queue.setWifiOnly(_:)` in a `Task`. Footer: `Waits on mobile data, hotspots, Ethernet and Low Data Mode. Checking for new episodes can still use any connection. Downloads run only while Recall Pods is open.`
2. When `queue.unfinished` isn't empty: Section "Downloading" with a row per item: `NavigationLink(value: item.episode)` with `EpisodeRow`.
3. When `queue.saved` isn't empty: Section "On this phone" with the same rows, and a footer `3 episodes · 84 MB` (or `1 episode · ...`) from the sum of `bytes`.
4. When both are empty: `Text(AppTab.storage.emptyTitle)` in `.headline` and `Text(AppTab.storage.emptyMessage)`, secondary, in one section.
Navigation destination for `Episode.self`, title `AppTab.storage.title`, and `MessageBar` in a bottom safe area inset like the other tabs. The show title comes from `item.showTitle` in rows, and from `model.shows` in the destination.

## Changes to existing files in `ios/RecallPods/`
- `EpisodeViews.swift`: `EpisodeRow` also takes `queue: DownloadQueue` and shows `DownloadLine` under the date line when the status isn't `.notDownloaded`. `EpisodeDetailView` also takes `model` and `queue`, shows `DownloadControl` where "Playing isn't ready yet." is now, keeps that text under it, and gets the same `MessageBar` inset.
- `LatestView.swift`, `ShowsView.swift`, `ShowDetailView.swift`: take `queue: DownloadQueue` after `model` and pass it on.
- `ShowDetailView.swift`: unfollowing first runs `let left = await queue.clear(showId: show.id)`. If `left` is above 0, set an error message `1 download couldn't be removed, so the show is still here. Try again.` (or `2 downloads couldn't ...`) and stop. Otherwise unfollow as now. The confirmation says `This removes the show, its episodes and its downloads from this phone.`
- `RootView.swift`: takes `queue: DownloadQueue` after `model`, passes it on, and shows `StorageView` for `.storage`. `.ask` keeps `EmptyTab`.
