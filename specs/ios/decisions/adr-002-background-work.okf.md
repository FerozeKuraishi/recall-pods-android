---
type: decision
title: "Recall Pods for iOS — IOS-ADR-002 · Background work"
description: "Separate continuous playback from restricted downloads and opportunistic scheduling."
resource: "../index.md"
tags:
  - ios
  - decision
aidlc:
  module_code: "IOS"
  phase: "architecture"
  status: "proposed"
  decision_id: "IOS-ADR-002"
  date: "2026-12-26"
generated:
  by: "agent/codex"
  at: "2026-12-26T15:11:16Z"
sources:
  - resource: "../../decisions/adr-005-download-gate.okf.md"
    description: "Download policy"
  - resource: "../product-spec.okf.md"
    description: "iOS requirements"
---

# IOS-ADR-002 · Playback and transfers have different lifetimes

**Proposed.** Retain the listener's network choice even when iOS grants no background processing time.

## Playback

Use AVPlayer, the [playback audio session and audio background mode](https://developer.apple.com/documentation/avfaudio/avaudiosession),
[Now Playing and remote commands](https://developer.apple.com/documentation/mediaplayer/handling-external-player-events-notifications).
Activate on playback. Publish elapsed time, duration and rate. Accept play, pause and seek only for the current identity.
Capture position periodically, on pause, interruption, item change, backgrounding and completion. Remove observers and command handlers when ownership ends.
Protect a loaded item before resolving its file and release it only after detaching. Never use silent audio to extend download time.

## Download choices

| Situation | Proposed implementation |
| --- | --- |
| Wi-Fi only | Require a usable, unambiguous Wi-Fi path, no cellular, wired or other transport, neither expensive nor constrained. Wait on ambiguity, including an opaque VPN. Turn off cellular, expensive and constrained access on the session as a second check |
| Any network | Allow usable paths. Respect OS restrictions and prompt before large model transfers on a data plan. No automatic setting changes |
| During a restricted transfer | Use a foreground data task with bounded writes to a private partial. Check before starting, observe path/settings, recheck while bytes arrive and cancel on loss of eligibility. Do this for transcripts too |
| App leaves active execution | Checkpoint and cancel foreground transfers when leaving the foreground. On expiry, cancel work and finish the OS task once. Discard stale callbacks. Reconcile on next launch |
| Background refresh | Schedule a short best-effort feed check and cleanup. Queue eligible files for the next active window. Also refresh manually and on return. No dependency on wake time |

Apple's [interface observations](https://developer.apple.com/documentation/network/nwpath/usesinterfacetype%28_%3A%29),
[expensive path classification](https://developer.apple.com/documentation/network/nwpath/isexpensive) and
[session controls](https://developer.apple.com/documentation/foundation/urlsessionconfiguration/allowsexpensivenetworkaccess)
cannot attest to a person's billing contract. Label the iOS setting “Wi-Fi only” and explain the extra restrictions.
A path monitor can lag a change. Test real transitions and enforce [cellular exclusion](https://developer.apple.com/documentation/foundation/urlsessionconfiguration/allowscellularaccess) at transport level too.

The OS chooses when [background tasks](https://developer.apple.com/documentation/backgroundtasks/choosing-background-strategies-for-your-app) run.
A [background URLSession](https://developer.apple.com/documentation/foundation/urlsession) may continue while the process is suspended, when app code cannot recheck settings each second.
Defer unattended file downloads even for Any network until a separate decision demonstrates safe policy changes, relaunch reconciliation and honest UI.
This costs unattended freshness. Prefer a visible queued state to an unenforceable promise. Verify [TC-03 and TC-08](../test-spec.okf.md).
