---
type: decision
title: "Recall Pods for iOS — IOS-ADR-009 · Downloads run while the app is open"
description: "Check the network with one pure rule, stream into a private partial file, resume only with a matching validator, and never count waiting as a failure."
resource: "../index.md"
tags:
  - ios
  - decision
aidlc:
  module_code: "IOS"
  phase: "architecture"
  status: "proposed"
  decision_id: "IOS-ADR-009"
  date: "2026-12-26"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-27T03:00:00Z"
sources:
  - resource: "./adr-002-background-work.okf.md"
    description: "Playback and transfers have different lifetimes"
  - resource: "../../decisions/adr-005-download-gate.okf.md"
    description: "Android's network rule"
  - resource: "../data-schema.okf.md"
    description: "Mutations and recovery"
---

# IOS-ADR-009 · Downloads run while the app is open

**Proposed** on 26 December 2026 for [IOS-WU-06](../build-plan.okf.md#wu-06). It makes the download half of [ADR-002](./adr-002-background-work.okf.md) concrete.

## Decision

1. **One pure rule decides.** `NetworkRule.decide` in `RecallRules` turns network facts and the Wi-Fi only setting into allowed, wait for Wi-Fi or wait for a connection. Missing facts mean wait.
2. **The rule is repeated.** `TransferGate` says when a check is due: always at first, then once a second. A clock that moves backwards makes it due at once. Android would skip checks until the clock caught up.
3. **Bytes go to a partial file,** one per transfer generation, never whole in memory. The file is renamed only when it is complete and its owner and generation have been checked again. Renaming uses no network, so a finished file doesn't wait for Wi-Fi.
4. **Resuming needs proof.** Send `Range` with `If-Range` only when the server gave a strong validator. Append only to a `206` that starts at the right byte. A full `200` reply starts again from zero. Any other partial reply is refused.
5. **Waiting isn't failing.** A wait saves the reason and leaves the attempt count alone.
6. **Leaving the app pauses downloads.** There is no background URLSession, as ADR-002 explains.
7. **Schema version 2** adds `transfers` and `settings`. Version 1 libraries are upgraded in one transaction.
8. **One download at a time,** newest wanted episode first. A failure doesn't block the others. Failed downloads are tried again when the app opens, up to three times, or whenever the listener asks.
9. **Cancelling is remembered** as a transfer in phase `cancelled`, so the episode stays in Latest but isn't fetched again until the listener asks.
10. **Pausing starts in the background, not on interruption.** Control Center or a call banner makes the app inactive for a moment and doesn't stop a download. Leaving the app does, with a short background task so the last bytes are recorded.
11. **Removing a download** blocks automatic fetching for that episode. Unfollowing cancels the show's downloads, deletes its files, then removes the show.

## Consequences

- A long episode downloads only while the app is open. The screens must say so.
- The gate and the file rules are tested in Docker. The real network monitor is a thin adapter that only a Mac can compile and only a phone can prove.
- A stalled transfer receives no bytes, so the path monitor must also cancel it.
