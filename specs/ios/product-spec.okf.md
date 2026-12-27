---
type: product-spec
title: "Recall Pods for iOS — Product spec"
description: "Listener journeys, iPhone acceptance criteria and explicit differences from Android."
resource: "./index.md"
tags:
  - ios
  - product-spec
aidlc:
  module_code: "IOS"
  phase: "discovery"
  status: "proposed"
generated:
  by: "agent/codex"
  at: "2026-12-26T15:11:16Z"
sources:
  - resource: "../product-spec.okf.md"
    description: "Android requirements"
  - resource: "../history/UX_PLAN.md"
    description: "Existing journeys"
  - resource: "./interface-contract.okf.md"
    description: "Boundaries"
---

# Recall Pods on iPhone

A listener can keep a small offline library and return to a passage they heard. A self-hoster can choose a model server.
The library, downloads, playback, cleanup and keyword search must work without an account, paid provider, AI model or Recall service.
There is no cross-device sync, cloud library, social feed, transcription or analytics in this proposal.

**Proposed scope.** Start with iPhone, iOS 17 or later as a planning assumption. Confirm deployment support,
audience and test devices in [01](./build-plan.okf.md#wu-01). Defer dedicated iPad, Watch and CarPlay experiences.
The first private build covers playback. The proposed beta adds search, export and an optional HTTPS server.
Local inference has its own gate. Do not advertise full Android parity until [the differences](./evidence-map.okf.md) close.

## Journey and controls

Use Latest, Shows, Add, Ask and Storage as destinations. A persistent mini-player opens Now Playing.
Episode detail shows download state, position, protection, text source, summary and actions. Present settings and models
as native sheets. Keep a way back to the active episode after opening a citation. Show an empty library with Add,
distinguish loading, offline, waiting, denied access and retryable failures, and preserve the last successful view on refresh failure.

## Acceptance criteria

### <a id="req-01"></a>IOS-REQ-01 · Follow and refresh
- **IOS-AC-01.1** Given an RSS address, following twice creates one show. A refresh matching a show and GUID updates the enclosure while keeping ID, position, protection, summary and downloaded audio.
- **IOS-AC-01.2** Given newest N (default 3), sort by publish time then ID descending, take N, then skip downloaded, played and blocked episodes. Never backfill from outside N. All removes the cutoff. Zero disables automatic downloads.
- **IOS-AC-01.3** At beta, offer explicit directory search and lookup behind a replaceable provider. No result and service failure have different states. Pasting a feed works with the directory disabled. Defer page-title and AI query rewriting.

### <a id="req-02"></a>IOS-REQ-02 · Storage
- **IOS-AC-02.1** Automatic cleanup is off until the listener turns it on ([ADR-011](./decisions/adr-011-ask-before-cleanup.okf.md)). It honors both switches, played grace, newest cutoff and optional download age. Kept or loaded items survive, including paused audio. Removing audio retains text, history and summary and prevents automatic fetching again.
- **IOS-AC-02.2** On approval, delete only selected, unchanged and still eligible files. Failed deletes retain references and show a retry. Unfollow refuses a loaded show and clears dependent results on success.

### <a id="req-03"></a>IOS-REQ-03 · Playback
- **IOS-AC-03.1** Prefer local audio. An explicit stream can play with no download. Locking the phone preserves playback and system controls. Only the app selects an episode. Pause on route loss and respect interruption end and user intent.
- **IOS-AC-03.2** Resume after relaunch using actual media length. Save zero on end or within the final 5 seconds of known duration. Preserve a nonnegative position when length is unknown. Ignore stale callbacks after switching items.

### <a id="req-04"></a>IOS-REQ-04 · Summaries
- **IOS-AC-04.1** Prefer a publisher transcript, label fallback show notes and disable generation for empty text. Sample at most six windows across long text. Budget every call including the merge and reply.
- **IOS-AC-04.2** Commit once after successful, nonblank completion against the same identity and text revision. Cancellation, failure, truncation or an invalidated session retains the old summary.

### <a id="req-05"></a>IOS-REQ-05 · Find the source
- **IOS-AC-05.1** With AI off, search downloaded episode text locally. With AI enabled, send at most five ranked excerpts in the exact order shown. No hit displays an empty result and starts no generation.
- **IOS-AC-05.2** A timed source opens the matching episode at that time. Untimed notes open detail. Remove affected answers on unfollow and refuse stale sources. Clearly mark generated answers as fallible.

### <a id="req-06"></a>IOS-REQ-06 · Choose AI
- **IOS-AC-06.1** Start with AI off. A listener can select a supported provider or disable it again. Show availability and reasons. No automatic fallback to a server and no dependency on Apple Intelligence, Gemini Nano or Qwen.
- **IOS-AC-06.2** If a local provider ships, installing another model preserves the working choice. Unsupported devices keep all player and search functions.

### <a id="req-07"></a>IOS-REQ-07 · Optional model files
- **IOS-AC-07.1** Only for a validated file runtime, show size before download, confirm data-plan use, resume safely and verify pinned revision, byte length and SHA-256 before promotion. Reject corrupt files. Imported files never inherit trust from a name.
- **IOS-AC-07.2** Interrupted initialization cannot cause an automatic crash loop. With no approved runtime, hide file actions and perform no model download.

### <a id="req-08"></a>IOS-REQ-08 · Network and scheduling
- **IOS-AC-08.1** Default to Wi-Fi only for offline audio, transcripts and model data. Wait on unknown, mixed, cellular, Ethernet, expensive or constrained paths under that setting. Any network still needs a usable connection.
- **IOS-AC-08.2** Check before each transfer, on setting or path change and about once per second while receiving bytes in active execution. Pause before losing execution, preserve resumable work and spend no retries on policy waits. Manual refresh and foreground recovery require no background grant.
- **IOS-AC-08.3** Clearly explain that streaming, feed checks, directory requests and artwork use separate network access. Background refresh has no promised interval.

### <a id="req-09"></a>IOS-REQ-09 · Chosen server only
- **IOS-AC-09.1** Disclose destination and data before explicit consent. With no consent, denied access, invalid TLS, cleartext or a redirect, send no data to an unapproved endpoint. Bind keys to exact origin and reauthorize changes.
- **IOS-AC-09.2** Changing AI settings stops every stage of the current job. Drop late output. A new server receives neither the old key nor any part of that job.

### <a id="req-10"></a>IOS-REQ-10 · Diagnostics
- **IOS-AC-10.1** Inject private markers into all failure paths. None appears in app diagnostics, console messages emitted by the app or exported logs. Only reviewed content can leave through an explicit sharing action.
- **IOS-AC-10.2** Preview and share the same immutable report. Cancelling shares nothing. Show recovery options without dumping raw errors.

### <a id="req-11"></a>IOS-REQ-11 · Report generated output
- **IOS-AC-11.1** Let a listener review the [six fields](./interface-contract.okf.md#outbound) and cancel. No automatic attachments, question field or diagnostics. A draft is never called delivered.
- **IOS-AC-11.2** If HTTPS submission is enabled, retries reuse one ID, redirects stop and only 2xx counts as delivery. Otherwise offer a user-controlled draft or copy.

### <a id="req-12"></a>IOS-REQ-12 · Portability and access
- **IOS-AC-12.1** Export subscriptions, choices, playback state and saved summaries to a documented local file on request. An independent reader reconstructs the fixture library without a platform SDK or service. Warn about sensitive contents before export.
- **IOS-AC-12.2** On a small supported iPhone, complete follow, play, protect and approved cleanup using VoiceOver and the largest accessibility text size. Announce state changes and keep actions reachable in light and dark appearance.
