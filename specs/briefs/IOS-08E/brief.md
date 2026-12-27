# IOS-08E, step 1 · Podcast directory

Replace one file with a complete FILE block: `ios/RecallLibrary/Sources/RecallLibrary/PodcastDirectory.swift`. It is a stub now. Keep every public name, signature and comment, and the imports. Swift 6 mode, must also build on Linux.

- `DirectoryRequest.init(_:)`: trim white space. Empty → `.empty`.
  An Apple Podcasts link is text whose address has the host `podcasts.apple.com` or `itunes.apple.com` and a path part `id` followed by digits only → `.id(digits)`. It may lack `https://`.
  A link is text that contains `://`, starts with `feed:` in any case, or has no white space, contains `/` or `@`, and is accepted by `FeedAddress` or refused by it with `.hasPassword` → `.link`. Everything else is `.name`, cut to 200 characters. `Mr.Ballen`, `24/7` and `S.H.I.E.L.D.` are names.
- `AppleDirectory.url(for:)`: `https://itunes.apple.com/search?media=podcast&entity=podcast&limit=8&term=…` or `https://itunes.apple.com/lookup?entity=podcast&id=…`. Percent-encode everything in the term except ASCII letters, digits, `-`, `.`, `_` and `~`, so `+` and `&` survive. Nil for `.empty` and `.link`.
- `AppleDirectory.parse(_:)`: JSON object with `results`, a list of objects with optional `collectionName`, `artistName`, `feedUrl`. Throw `DirectoryError.unreadable` when it isn't that. Skip entries without a usable `feedUrl` (`FeedAddress` decides, and gives the https text to keep). A blank or missing name becomes the feed's host. Keep the first entry per address, in order.
- `AppleDirectory.find(_:)`: no URL → `[]`. Fetch with `SmallFile.fetch(url, maxBytes: 1 MiB, configuration: configuration(), sameHostOnly: true)`, then `parse`. `FeedError.status(403)` and `.status(429)` become `DirectoryError.busy`, other `FeedError`s `DirectoryError.unreachable`. Pass `CancellationError` on.
- `PodcastFinder.run(_:)`: `.empty` → state `.idle`, `.link` → `.isLink`, both without asking the directory. Otherwise `.searching`, then `.results`, `.nothing` when the list is empty, `.busy` or `.failed`. Only the last search may change the state. After cancellation the state is `.idle`.
