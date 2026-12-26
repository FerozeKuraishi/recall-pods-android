---
type: interface-contract
title: "Recall Pods for iOS — Boundaries and traffic"
description: "Values at the Swift boundary, portable fixtures and outbound network policy."
resource: "./index.md"
tags:
  - ios
  - interface-contract
aidlc:
  module_code: "IOS"
  phase: "architecture"
  status: "proposed"
generated:
  by: "agent/codex"
  at: "2026-12-26T15:11:16Z"
sources:
  - resource: "../interface-contract.okf.md"
    description: "Android HTTP contract"
  - resource: "./data-schema.okf.md"
    description: "Persistence contract"
  - resource: "./decisions/adr-004-optional-ai.okf.md"
    description: "AI boundaries"
---

# Interfaces and outbound data

## Rule API v1

These are semantic interfaces for the [proposed modules](./solution-design.okf.md). The Swift side owns its protocols.
Only `RulesBridge` converts to generated Kotlin types. Use explicit, immutable inputs and bounded batches, with
signed 64-bit IDs, UTC milliseconds, duration in milliseconds for playback and seconds for source cues.
Map errors to a closed result type before crossing the boundary. No raw exceptions, callbacks with UI objects,
Kotlin flows, database cursors, OS URLs or vendor types in the public Swift contract.

| Operation | Inputs | Output and invariant |
| --- | --- | --- |
| `planRetention` | One show's episode states, N, cleanup switches, grace, age, protected IDs and now | Ordered download IDs and deletion candidates. No IO. A candidate is never sufficient authority to unlink |
| `savePosition` | Position, actual duration or unknown, ended | Nonnegative milliseconds, 0 when complete |
| `networkDecision` | Usability, transports, path cost, constraints and user choice | Allowed, wait for connection or wait for Wi-Fi. Platform may further restrict. No transport side effects |
| `parseText` and `chunk` | Normalized plain, SRT or WebVTT text | Segments with timestamps, chunks around 1,200 UTF-16 units, no broken surrogate pair. Preserve first cue |
| `rank` | Query, successive ordered pages of (chunk ID, text), limit | Top IDs, stable input order on ties. One per-query state, disposed on finish or cancellation |
| `planAnswer` and `planSummary` | Question, titles, ranked passages or source text and context size | Ordered source references, prompts and reply allowance. Match the Android estimator, reserve 48 format tokens and 320 reply tokens up to 1,536 context, otherwise 512 reply tokens |
| `canCommit` | Captured episode identity, revision, settings generation and final result | Reject stale, partial, empty or cancelled writes. Check again in the writer |

## Native interfaces

- `LibraryStore` provides snapshots, paged reads and conditional writes. `MediaFiles` stages, promotes, checks and removes only owned keys. `LibraryWriter` orders mutations and reconciles interrupted jobs.
- `FeedReader` returns normalized show and episode records. Prefer GUID, else enclosure. Skip missing audio. Interpret iTunes duration, artwork, content and transcript tags. Compare dates, markup and malformed input with the [Android parser tests](../../app/src/test/java/app/recall/pods/FeedParserTest.kt).
- `TransferClient` and `RefreshScheduler` own byte delivery and wake requests. Job states are queued → downloading → checking → ready, with waiting, paused, cancelled and failed exits. Same identity plus generation serializes callbacks. A wait never consumes a failure.
- `Player` loads only a current library identity. Playback events carry item generation and actual duration. External controllers can target only the active item.
- `AIBackend` exposes availability, context limit, generation, cancel and unload. Each update is the cleaned answer so far. Completion is explicit. Bind provider, model, origin, credentials reference and revision to one session. Discard late events.
- `SecretStore` returns credentials only for the approved origin. `EventSink` accepts time, allowlisted component, fixed code, error category, numeric status and safe app frame IDs only. No arbitrary string parameter for errors.

## <a id="outbound"></a>Outbound allowlist

Use separate transports and credential scopes. Validate every destination. Disable automatic cookie, credential and response persistence for sensitive requests. Production uses HTTPS and normal trust evaluation. Fixture interception stays in test targets.

| ID | Proposed request | Data and control |
| --- | --- | --- |
| IOS-EP-01 | GET publisher feed | Address and app user agent. Cap at 24 MiB after decompression. Reject before parsing an oversized body |
| IOS-EP-02 | GET publisher transcript | Address, 8 MiB decoded limit. Apply offline gate even on retry. Fall back to labeled notes |
| IOS-EP-03 | GET enclosure or artwork | Address and optional range. Gate offline audio. Streaming follows explicit playback. Validate media and reject unsafe schemes. Never reuse model credentials |
| IOS-EP-04 | GET directory search or lookup | Only explicit query or podcast ID. Apple-compatible adapter optional. Disable live endpoints in tests. No implicit search on typing or pasted web pages |
| IOS-EP-05 | Optional GET pinned model artifact | Immutable revision, byte range and validator, no user key. Check size and full digest. No endpoint in the initial build |
| IOS-EP-06 | GET selected server `/api/tags` then `/v1/models` if needed | Only after setup and permission, exact-origin optional key. No question or episode text |
| IOS-EP-07 | POST `/v1/chat/completions` | Selected model, system and prompt messages, temperature and streaming flag. Explicit consent covers question, relevant titles and excerpts or summary text. No audio or full library |
| IOS-EP-08 | Optional HTTPS report POST or reviewed draft | Exactly `kind`, `reason`, `note`, `output`, `model`, `appVersion`. Separate `Idempotency-Key` header for POST. Neither question nor server address added. Require review because output can repeat private words |

Check publisher redirects hop by hop with a bounded limit, no carried credentials and no downgrade. For protected AI and report traffic reject **all** redirects.
Pause rather than accept unexpected data. On resume require a matching validator and `206` with correct range start before appending.
Restart safely on `200` or entity change. Never concatenate two revisions. On `416` verify completeness or restart from zero.
For server-sent events require `[DONE]` or successful finish reason. Treat truncation, error, refusal, lost connection and unexpected EOF as incomplete.
Return fixed error codes to diagnostics and localized recovery actions to UI. Test with [synthetic servers](./test-spec.okf.md#fixtures).

## Version changes

Commit the fixture and both consumers' expected results with any intentional behavioral change.
Add optional fields with defaults within v1. A breaking change creates a new version with transition tests.
The fixture format survives removal of KMP, the transport library or the model provider.
