Compile error in Sync.kt downloadEpisode:
  e: Sync.kt:155 Argument type mismatch: ... but 'String?' was expected.
`Net.download(url, dest, onProgress, bearerToken, resume, expectedSha256)` — onProgress is the THIRD
parameter, not the last, so a trailing lambda is passed to `expectedSha256`. Pass it by name:
`Net.download(ep.audioUrl, dest, onProgress = { done, total -> gate.check(); onProgress(done, total) })`.
Send one EDIT block for Sync.kt only; change nothing else.
