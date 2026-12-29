---
type: build-plan
title: "Recall Pods for iOS — Build plan"
description: "Proposed milestones, effort ranges, proof points, fallback paths and owner decisions."
resource: "./index.md"
tags:
  - ios
  - build-plan
aidlc:
  module_code: "IOS"
  phase: "build"
  status: "proposed"
generated:
  by: "agent/codex"
  at: "2026-12-26T15:11:16Z"
sources:
  - resource: "./product-spec.okf.md"
    description: "Acceptance criteria"
  - resource: "./solution-design.okf.md"
    description: "Reuse map"
  - resource: "./tdd-plan.okf.md"
    description: "First failing tests"
  - resource: "./aidlc-workflow.okf.md"
    description: "Who does what"
---

# Build plan for the iPhone app

**Work has started.** Units show their status below. Those without one are pending.
On 26 December 2026 the order changed: Swift rules come first ([ADR-006](./decisions/adr-006-swift-rules-first.okf.md)) and the rules build without a Mac ([ADR-007](./decisions/adr-007-build-without-a-mac.okf.md)).
 Use one branch per small change,
commit a work unit before the test, and commit red before green. Each numbered unit groups multiple test-first tickets.
The [frontier model](./aidlc-workflow.okf.md) owns integration, evidence and sequencing. “Qwen” below means separate
test and implementation calls with independent review. Use [the test-first table](./tdd-plan.okf.md) for the first assertion in each unit.

## Capacity and dependencies

Budget for a maintainer who can review Kotlin, Swift and SQL, the frontier orchestrator, a local machine with an approved Qwen 4 installation,
an Apple silicon Mac with Xcode and Simulator, a physical iPhone, an Android regression device and a controlled network.
Reserve owner time for signing, privacy, content rights and beta decisions. Hosted Mac CI is optional. Local commands must suffice.

| Planning allowance | Focused engineering days | Exit |
| --- | ---: | --- |
| 01–04 · baseline, worker controls, app shell, Swift retention | 7–14, estimated with KMP included | Swift and Android pass the same retention cases |
| 05–07 · player and durable offline library | 15–25 | Device-tested listening and cleanup |
| 08–10 · retrieval, server AI, reporting and portability | 12–22 | Beta features verified on synthetic data |
| 11 · hardening, signing and beta preparation | 5–10 | Release candidate ready for owner decision |
| **Total to candidate** | **39–71** | Excludes optional 12 and 13, procurement, approval and review queues |

These estimates assume one experienced maintainer with model assistance. Actual throughput and delivery dates remain unknown.
Re-estimate after 04 using actual red/green cycles, Mac build time, defects and native code effort. Re-estimate again after 07.
Budget 3–5 additional days to evaluate one local runtime in 12. Estimate integration separately only after that evaluation.

```mermaid
flowchart LR
    A["01 Baseline"] --> B["02 Worker controls"]
    A --> C["03 Toolchains"]
    B --> D["04 Swift retention"]
    D --> G{"Gate 01<br/>rules match"}
    G --> E["05 Library"]
    C --> E
    E --> F["06 Transfers"]
    F --> H["07 Player and cleanup"]
    H --> I["08 Search"]
    I --> J["09 Optional server"]
    H --> K["10 Export and access"]
    J --> L["11 Candidate"]
    K --> L
    J -. optional .-> M["12 Local AI"]
    G -. optional .-> N["13 KMP experiment"]
```

## Work units

### <a id="wu-01"></a>IOS-WU-01 · Establish the baseline
**Depends on** the [Android context](../module-context.okf.md) and proposed ADRs 001–005. **Owner** frontier.

- Record actual SHA, working tree, toolchain versions, device/OS choices, build times and test counts. Run [today's checks](./module-context.okf.md#checks-available-today). Capture [synthetic cases](./test-spec.okf.md#fixtures) and classify existing gaps separately.
- Confirm the proposed iPhone floor, deferred features, network wording and available Mac. No Apple machine is needed for baseline inspection or runner preparation.
- **Exit** — a reproducible Android baseline, pending-device list and reviewed parity table. Resolve any pre-existing failure before using it as proof of a regression.

### <a id="wu-02"></a>IOS-WU-02 · Prepare Qwen 4 for bounded tickets
**Status** in progress. Runner tests pass. The restricted sandbox is open.
**Depends on** 01. **Owner** frontier for runner controls and security review. **Decision** ADR-005.

- Test the [runner](./aidlc-workflow.okf.md#runner) with saved synthetic replies before changing it. Add profiles, exact output allowlists, preview and replay on the reviewed base. Keep original Android usage working.
- Verify local model tag and digest. Calibrate one Kotlin and one Swift change in disposable targets. If the model is unavailable, continue independent work and leave delegation unverified.
- **Exit** — no out-of-scope writes on negative tests, no silent model substitution, clean diff and Mac-compiled Swift sample. The runner remains a development tool only.

### <a id="wu-03"></a>IOS-WU-03 · Build the app shell
**Status** completed on hosted Macs. **Depends on** 01. **Owner** frontier. **Decisions** ADR-006 and ADR-007.

- Add an Xcode project with a shared `RecallPods` scheme, a SwiftUI shell and unit and UI test targets. It depends on the local `RecallRules` package.
- Qwen drafts the [app tests](../briefs/IOS-03A/brief-test.md) and the [five tabs](../briefs/IOS-03A/brief.md). Frontier owns the project file, scheme and CI.
- Unfinished screens say so. The bundle identifier `app.recall.pods` is a placeholder until the owner registers one.
- Add a Mac CI job that builds for a device without signing and runs Simulator tests. Pin the runner image and Xcode version. Keep the Linux jobs unchanged.
- **Exit** — a clean checkout builds the app on a Mac runner, one test calls a rule through the app target, and Android still builds without Xcode.

### <a id="wu-04"></a>IOS-WU-04 · Match Android retention in Swift
**Status** in progress. Passes on Android, Linux and a Mac runner. The SQL inbox comparison is open. **Depends on** 02. **Criteria** 01.2, 02.1. **Decisions** ADR-006 and ADR-007.

- Frontier writes `contracts/v1/retention.json` by hand from the [requirements](./product-spec.okf.md#req-01) and [worked cases](./test-spec.okf.md#fixtures).
- Qwen drafts the [Android contract test](../briefs/IOS-04C/brief-android.md), the [Swift test](../briefs/IOS-04C/brief-test.md) and the [Swift rule](../briefs/IOS-04C/brief.md) in separate calls.
- The Android test describes behavior that already exists, so it should pass at once. Break the rule on purpose to show that the test notices. The Swift test must fail first.
- Add a Linux CI job for the Swift package.
- **Exit** — both apps give the same ordered IDs for every case, on Linux and on a Mac runner. Then review [Gate 01](#gate-01).

### <a id="wu-05"></a>IOS-WU-05 · Follow one feed and persist the library
**Status** the app part is done. The Android upgrade fixture is open. **Depends on** 03, 04 and Gate 01. **Criteria** 01.1–2, 02.2, 10.1. **Decisions** ADR-003 and ADR-008.

- Frontier owns the SQLite schema, writer, migration harness, protection and safe event sink. Qwen drafts record mappings, RSS normalization, Latest, Shows, Add and detail views in separate tickets.
- Tickets: [05A feed parser](../briefs/IOS-05A/), 05B store (frontier), 05C feed download (frontier), 05D follow model, 05E screens. A–D run in Docker. Only E needs a hosted Mac.
- Both apps read the same hand-written feeds in `contracts/v1/feed.json`.
- Follow, refresh, change N, persist and reopen. Supply a fake player and transfer queue until 06–07. Exercise moved audio, failed feeds, oversized input and ID reuse.
- **Exit** — offline relaunch preserves the library. A failed transaction cannot erase it. Add a synthetic Android upgrade fixture to compare identity rules with the [schema contract](./data-schema.okf.md). The [Android migration gap](../test-spec.okf.md#3-gaps) still needs coverage.

### <a id="wu-06"></a>IOS-WU-06 · Download and recover
**Status** code done for audio. The checks on a real phone are open. **Depends on** 05. **Criteria** 01.2, 08.1–3. **Decisions** ADR-002 and [ADR-009](./decisions/adr-009-foreground-downloads.okf.md).

- Qwen separates network facts and pure decisions, then drafts transfer states and waiting UI. Frontier integrates URLSession, path mapping, throttled progress, cancellation, expiry and partial-file reconciliation.
- Tickets, each red before green: [06A network rule](../briefs/IOS-06A/) (Qwen), 06B schema version 2, transfer records and files (frontier), 06C gated and resumable file download (frontier), [06D download queue](../briefs/IOS-06D/) behind the screens (Qwen, with its store changes by frontier), all done in code. Then [06E](../briefs/IOS-06E/) path monitor, foreground handling and screens. A–D run in Docker. Only E needs a hosted Mac.
- 06E in two parts. Frontier adds removing a download, live progress, the path monitor and pausing on leaving the app. Qwen drafts the status wording, the screens and their tests.
- Every followed show now downloads by itself, so unfollowing must be able to clear its files. Removing a download by hand moves here from [07](#wu-07). Automatic cleanup and its approval stay there.
- Transcripts use the same gate, but wait for [IOS-WU-08](#wu-08) to have somewhere to go.
- Prove that a restricted transfer cannot automatically restart on cellular. Exercise audio and transcripts separately. Refresh remains available with background scheduling disabled.
- **Exit** — pass TC-08 including real path changes, force-quit and no duplicate job. If unproven, retain manual in-app transfer only and keep the gate open.

### <a id="wu-07"></a>IOS-WU-07 · Play, resume and reclaim storage
**Status** in progress. **Depends on** 06. **Criteria** 02.1–2, 03.1–2. **Decisions** ADR-002, ADR-003, [ADR-010](./decisions/adr-010-one-player.okf.md) and [ADR-011](./decisions/adr-011-ask-before-cleanup.okf.md).

- Qwen extracts resume math and drafts UI states, position tests and cleanup preview. Frontier owns audio session lifecycle, command handlers, loaded-item protection, generation checks and destructive paths.
- Tickets: [07A playback rules](../briefs/IOS-07A/) (Qwen), 07B loaded-episode protection and the player (frontier), 07C AVPlayer, audio session and lock screen (frontier), [07D player screens](../briefs/IOS-07D/) (Qwen), [07E](../briefs/IOS-07E/) storage rules and cleanup with approval (frontier removes files, Qwen drafts the screens). A and B run in Docker. C and D need a hosted Mac.
- Deliver the mini-player, Now Playing, explicit streaming, storage rules, manual approval and unfollow. Exercise actual duration, interruptions, locked playback and storage exhaustion.
- **Exit** — [Gate 02](#gate-02) on a real iPhone with Wi-Fi disabled after download. Android still passes full checks.

### <a id="wu-08"></a>IOS-WU-08 · Find shows and passages without AI
**Status** in progress. **Depends on** 07 and Gate 02. **Criteria** 01.3, 04.1, 05.1–2. **Decisions** ADR-001, ADR-004 and [ADR-012](./decisions/adr-012-search-on-the-phone.okf.md).

- On 27 December 2026 the owner asked to start search before Gate 02, which needs a real iPhone. The gate stays open.
- Tickets: [08A transcripts and ranking](../briefs/IOS-08A/) (Qwen), 08B saved text, paged search and stale results (frontier), 08C transcript download under the Wi-Fi rule (frontier), [08D search screen](../briefs/IOS-08D/) (Qwen), [08E finding podcasts by name](../briefs/IOS-08E/) (Qwen, [ADR-013](./decisions/adr-013-apple-directory.okf.md)). A–C run in Docker. D and the screen of E need a hosted Mac.

- Qwen drafts transcript parsing, source labels, chunking, paged BM25 and a directory adapter against fakes. Frontier measures interop and verifies ranking, source identity, no-hit behavior and direct RSS with the provider removed.
- **Exit** — synthetic search yields the same ordered IDs on both clients, tapping a cue seeks correctly, stale sources disappear. No directory calls in tests and no AI required.

### <a id="wu-09"></a>IOS-WU-09 · Opt-in answers, summaries and feedback
**Status** in progress. **Depends on** 08. **Criteria** 04–06, 07.2, 09–11. **Decisions** ADR-004, [ADR-014](./decisions/adr-014-one-answer-server.okf.md), [ADR-015](./decisions/adr-015-saved-summaries.okf.md) and [ADR-016](./decisions/adr-016-reviewed-reports.okf.md).

- Tickets: [09A prompts and reply cleaning](../briefs/IOS-09A/) (Qwen), 09B server address, key and requests (frontier), 09C connection and answers (frontier), 09D screens (frontier), 09E summaries ([parts and prompts](../briefs/IOS-09E/) by Qwen, order, saving and screen by frontier), 09F reports of bad answers ([text](../briefs/IOS-09F/) by Qwen, model name, saving and screen by frontier). A–C and the rules of E and F run in Docker. The screens need a hosted Mac.
- The owner asked to start this on 27 December 2026. Gate 02 stays open.

- Qwen drafts prompt and citation plans, deterministic reducers and fake server tests per ticket. Frontier owns consent, Keychain lifecycle, endpoint validation, cancellation, stream termination, immutable reporting and conditional writes.
- Integrate a user-selected HTTPS server, with AI off by default. Verify complete player and search operation when every backend is removed. Include a reviewable report draft. Gate optional HTTPS report delivery independently.
- **Exit** — TC-04–06 and TC-09–11 pass, a second fake server receives zero old data, no partial summary replaces a saved one, no weights ship.

### <a id="wu-10"></a>IOS-WU-10 · Prove portability and accessibility
**Status** in progress. **Depends on** 07 and Gate 02. **Criteria** 12.1–2. **Decisions** ADR-003 and [ADR-017](./decisions/adr-017-reviewed-export.okf.md).

- Tickets: 10A export ([file and address check](../briefs/IOS-10A/) by Qwen, reader, store and screen by frontier), 10B largest text and VoiceOver labels.
- On 28 December 2026 the owner asked to start this before Gate 02, which needs a real iPhone. The gate stays open.

- Qwen drafts the versioned fixture, export mapping and an independent reader in distinct tickets. Frontier reviews exclusions, warnings, accessibility and release data handling.
- **Exit** — normalized offline round trip succeeds, keys and paths are absent, VoiceOver and largest text complete the player journey. Repeat on AI screens in 11.

### <a id="wu-11"></a>IOS-WU-11 · Prepare a signed candidate
**Depends on** 09 and 10. **Owner** frontier prepares evidence. Owner controls signing and distribution.

- Run [release checks](./live-ops.okf.md#release), real-device matrix, accessibility, privacy and content review. Include a rollback rehearsal and a list of deliberate differences in beta notes.
- **Exit** — Gate 03 permits a specific TestFlight build only. Gate 04 requires separate owner review before store submission. No CI auto-upload.

### <a id="wu-12"></a>IOS-WU-12 · Evaluate optional on-device inference
**Depends on** 09 and an agreed evaluation scope. **Criteria** 06.2, 07.1–2, 08. **Decision** ADR-004.

- Compare system and bundled providers with tiny synthetic artifacts first. Only after approval, use permitted real weights and test offline on named devices. Qwen drafts provider-independent test cases. Frontier reviews runtime lifecycle, licensing, memory, integrity, initialization recovery and file consent.
- **Exit** — document enable or defer per device family. If enabled, rerun 11 with the changed disclosures. A failed evaluation ships no extra provider and leaves the base candidate independent.

### <a id="wu-13"></a>IOS-WU-13 · Try Kotlin Multiplatform (optional)
**Depends on** Gate 01 and [the triggers in ADR-006](./decisions/adr-006-swift-rules-first.okf.md#when-to-run-the-kmp-experiment). **Decision** ADR-001.

- Run [IOS-04A](../briefs/IOS-04A/brief-test.md) and [IOS-04B](../briefs/IOS-04B/brief-test.md) with a supported Kotlin version, in a branch that can be dropped.
- **Exit** — apply [ADR-001's criteria](./decisions/adr-001-shared-rules.okf.md#selection). Without a measured saving, keep the Swift rules.

## Decisions and handoff

| Gate | Decision maker and evidence | State |
| --- | --- | --- |
| <a id="gate-01"></a>IOS-GATE-01 | Swift and Android pass the same retention cases on Linux and a Mac runner. Owner reviews the result | Approved 26 December 2026: the owner asked to merge PR #21 and start 05 |
| <a id="gate-02"></a>IOS-GATE-02 | Frontier verifies player, lock screen, real network and file races. Owner reviews private build scope | Pending |
| <a id="gate-03"></a>IOS-GATE-03 | Owner approves a named archive for TestFlight with device, privacy and support evidence | Pending |
| <a id="gate-04"></a>IOS-GATE-04 | Owner reviews beta defects, updated requirements, disclosures and archive before App Store submission | Pending |

Record results in the [evidence map](./evidence-map.okf.md#record). A partial or blocked check cannot close a gate.
