---
type: decision
title: "Recall Pods for iOS — IOS-ADR-010 · One player that owns the loaded episode"
description: "Keep playback decisions in a tested player behind a thin AVPlayer adapter, and protect the loaded file inside the store."
resource: "../index.md"
tags:
  - ios
  - decision
aidlc:
  module_code: "IOS"
  phase: "architecture"
  status: "proposed"
  decision_id: "IOS-ADR-010"
  date: "2026-12-27"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-27T15:00:00Z"
sources:
  - resource: "./adr-002-background-work.okf.md"
    description: "Playback outlives the screen, transfers don't"
  - resource: "../product-spec.okf.md"
    description: "IOS-REQ-02 and IOS-REQ-03"
---

# IOS-ADR-010 · One player that owns the loaded episode

**Proposed** on 27 December 2026 for [IOS-WU-07](../build-plan.okf.md#wu-07). It makes the playback half of [ADR-002](./adr-002-background-work.okf.md) concrete.

## Decision

1. **`Player` decides, the engine obeys.** `Player` in `RecallLibrary` holds what is loaded, whether the listener wants sound, and when to save. `AudioEngine` is a small protocol. The app implements it with AVPlayer, tests with a fake.
2. **Every load has a number.** Engine news carries it, and news about an older load is ignored.
3. **Store work runs in order.** Saving a position, opening the next episode and marking one played go through one chain, so a late save can't overtake a newer one.
4. **Nothing is saved before the audio is ready.** Otherwise a failed start would reset the listener's place to zero.
5. **The store protects the loaded episode.** Opening one marks it as loaded in the same step that finds its file. Removing its audio or unfollowing its show is refused until playback is stopped, also while paused.
6. **Streaming is a separate choice.** Play uses the file on the phone. Without one, the button says that it plays without downloading. The Wi-Fi only setting doesn't apply to it.
7. **Interruptions remember intent.** A call pauses, and playback returns only if it was playing and iOS says it may. Unplugging headphones pauses and stays paused.
8. **The file type comes from its first bytes.** Saved files end in `.audio`, which tells AVFoundation nothing.
9. **Lock screen controls** act on the loaded episode only: play, pause, back 15 seconds, forward 30 seconds and seek.

## Consequences

- The decisions are tested in Docker. AVPlayer, the audio session and the lock screen need a Mac to compile and a phone to prove.
- After a relaunch nothing is loaded, but each episode still starts where it stopped.
