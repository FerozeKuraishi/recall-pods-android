# IOS-05D, step 2 · The follow model

Replace one file: `ios/RecallLibrary/Sources/RecallLibrary/LibraryModel.swift`. Return it as a complete FILE block. Don't change any other file.
Fill in the stub so `LibraryModelTests.swift` passes. Keep every public name and signature. The tests are read-only and give the exact message texts.

- Imports: `Observation` only. No Foundation, no logging, no force unwraps, no `try!`.
- `load()`: read `shows()` and `latest(now:)` into local constants first, then assign both. If either throws, keep what is on screen and set the error `The library couldn't be read. Try again.`
- `follow`: do nothing and return nil when `isBusy`. Clear `message`, set `isBusy`, and use `defer` to unset it. Make the `FeedAddress` first.
  If the store already has a show with that `feedUrl`, say so and return it without reading the feed. Then read, save, `load()`, set the message and return the saved show.
- `refreshAll`: same busy rule. Take the list of shows from the store, not from `shows`. Return without a message when there are none. Read feeds one at a time.
  Count new episodes and failed shows. `LibraryError.showNotFound` means the show was removed meanwhile and is not a failure. A saved address that `FeedAddress` refuses is a failure.
  `load()` once at the end. When the count of failed shows is 0: `No new episodes.`, `1 new episode.` or `2 new episodes.` Otherwise that text, a space, then `1 show couldn't be checked.` or `2 shows couldn't be checked.`, as an error.
- Cancellation: `CancellationError` sets no message. In `refreshAll`, stop the loop, and still `load()` so saved episodes appear.
- `setKeepLatest` and `unfollow`: change the store, then `load()`. They work while busy.
- `episodes(of:)`: an empty list when the store throws.
- One private function turns any `Error` into text: every `FeedError` case, `LibraryError.episodeLoaded` → `Stop playback of this show first.`, `.hasDownloads` → `Remove this show's downloads first.`, `.showNotFound` → `You no longer follow this show.`, `.invalidEpisodeCount` → `Choose at least one episode.`, anything else → `The library couldn't be saved. Try again.`
  HTTP 401 and 403 are refused access. 404 and 410 are no longer at this address. Never put the error itself, a link or feed text in a message, except the show's title.
- `message` for success is not an error. If `load()` failed at the end of an action, keep its error instead of the success message.
