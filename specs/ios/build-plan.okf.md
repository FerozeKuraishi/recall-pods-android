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

**All work below is pending.** The current deliverable is this plan. Start at 01. Use one branch per small change,
commit a work unit before the test, and commit red before green. Each numbered unit groups multiple test-first tickets.
The [frontier model](./aidlc-workflow.okf.md) owns integration, evidence and sequencing. “Qwen” below means separate
test and implementation calls with independent review. Use [the test-first table](./tdd-plan.okf.md) for the first assertion in each unit.

## Capacity and dependencies

Budget for a maintainer who can review Kotlin, Swift and SQL, the frontier orchestrator, a local machine with an approved Qwen 4 installation,
an Apple silicon Mac with Xcode and Simulator, a physical iPhone, an Android regression device and a controlled network.
Reserve owner time for signing, privacy, content rights and beta decisions. Hosted Mac CI is optional. Local commands must suffice.

| Planning allowance | Focused engineering days | Exit |
| --- | ---: | --- |
| 01–04 · baseline, worker controls, shared proof | 7–14 | Choose the shared implementation or its Swift fallback |
| 05–07 · player and durable offline library | 15–25 | Device-tested listening and cleanup |
| 08–10 · retrieval, server AI, reporting and portability | 12–22 | Beta features verified on synthetic data |
| 11 · hardening, signing and beta preparation | 5–10 | Release candidate ready for owner decision |
| **Total to candidate** | **39–71** | Excludes optional 12, procurement, approval and review queues |

These estimates assume one experienced maintainer with model assistance. Actual throughput and delivery dates remain unknown.
Re-estimate after 04 using actual red/green cycles, Mac build time, defects and native code effort. Re-estimate again after 07.
Budget 3–5 additional days to evaluate one local runtime in 12. Estimate integration separately only after that evaluation.

```mermaid
flowchart LR
    A["01 Baseline"] --> B["02 Worker controls"]
    A --> C["03 Toolchains"]
    B --> D["04 Retention proof"]
    C --> D
    D --> G{"01 Choose engine"}
    G --> E["05 Library"]
    E --> F["06 Transfers"]
    F --> H["07 Player and cleanup"]
    H --> I["08 Search"]
    I --> J["09 Optional server"]
    H --> K["10 Export and access"]
    J --> L["11 Candidate"]
    K --> L
    J -. optional .-> M["12 Local AI"]
```

## Work units

### <a id="wu-01"></a>IOS-WU-01 · Establish the baseline
**Depends on** the [Android context](../module-context.okf.md) and proposed ADRs 001–005. **Owner** frontier.

- Record actual SHA, working tree, toolchain versions, device/OS choices, build times and test counts. Run [today's checks](./module-context.okf.md#checks-available-today). Capture [synthetic cases](./test-spec.okf.md#fixtures) and classify existing gaps separately.
- Confirm the proposed iPhone floor, deferred features, network wording and available Mac. No Apple machine is needed for baseline inspection or runner preparation.
- **Exit** — a reproducible Android baseline, pending-device list and reviewed parity table. Resolve any pre-existing failure before using it as proof of a regression.

### <a id="wu-02"></a>IOS-WU-02 · Prepare Qwen 4 for bounded tickets
**Depends on** 01. **Owner** frontier for runner controls and security review. **Decision** ADR-005.

- Test the [runner](./aidlc-workflow.okf.md#runner) with saved synthetic replies before changing it. Add profiles, exact output allowlists, preview and replay on the reviewed base. Keep original Android usage working.
- Verify local model tag and digest. Calibrate one Kotlin and one Swift change in disposable targets. If the model is unavailable, continue independent work and leave delegation unverified.
- **Exit** — no out-of-scope writes on negative tests, no silent model substitution, clean diff and Mac-compiled Swift sample. The runner remains a development tool only.

### <a id="wu-03"></a>IOS-WU-03 · Establish two build paths
**Depends on** 01. **Owner** frontier. **Decision** ADR-001.

- Pin a compatible Gradle, AGP, Kotlin, Compose, Xcode and SDK combination in a small integration branch. Keep any Android toolchain upgrade independently revertible.
- Build the SwiftUI shell, shared scheme, unit/UI test targets and Swift protocol independently first. Record the native build cost.
- In the KMP experiment, add a library with JVM and Apple targets, Android project dependency, isolated Swift wrapper and minimal framework call.
  Add a Mac test job or documented local equivalent. Preserve existing Linux CI.
- **Exit** — clean checkout builds Android without Xcode, runs JVM tests and links device and simulator frameworks on Mac. A native Swift control build runs without KMP. Record cost and compatibility failures.
- **Fallback** — if compatibility work exhausts the feasibility allowance, record the failure and continue with only the native baseline in 04. Bring both results to Gate 01.

### <a id="wu-04"></a>IOS-WU-04 · Prove one shared retention rule
**Depends on** 02 and 03. **Criteria** 01.2, 02.1. **Decision** ADR-001.

- Establish the native Swift retention baseline against the Android examples before moving Kotlin. Keep the native implementation available for comparison and the exit test.
- On the KMP path, Qwen takes [IOS-04A red](../briefs/IOS-04A/brief-test.md) then [green](../briefs/IOS-04A/brief.md). Frontier finishes the move, checks combined package boundaries and compares the Android inbox query with the same inputs.
- Frontier defines the separate Swift adapter's unavailable state and the generated facade. Add common tests, then use [IOS-04B red](../briefs/IOS-04B/brief-test.md) and [green](../briefs/IOS-04B/brief.md) for the adapter. Run all vectors through JVM, Kotlin/Native and Swift, including the original Android consumer.
- **Exit** — apply [ADR-001's comparison and exit test](./decisions/adr-001-shared-rules.okf.md#selection) at [Gate 01](#gate-01). If KMP cannot link, meet the budget or demonstrate maintenance savings, retain Android Kotlin and the tested Swift implementation. On this path replace subsequent common-code tickets with paired contract tests and Swift ports.

### <a id="wu-05"></a>IOS-WU-05 · Follow one feed and persist the library
**Depends on** 04 and Gate 01. **Criteria** 01.1–2, 02.2, 10.1. **Decision** ADR-003.

- Frontier owns the SQLite schema, writer, migration harness, protection and safe event sink. Qwen drafts record mappings, RSS normalization, Latest, Shows, Add and detail views in separate tickets.
- Follow, refresh, change N, persist and reopen. Supply a fake player and transfer queue until 06–07. Exercise moved audio, failed feeds, oversized input and ID reuse.
- **Exit** — offline relaunch preserves the library. A failed transaction cannot erase it. Add a synthetic Android upgrade fixture to compare identity rules with the [schema contract](./data-schema.okf.md). The [Android migration gap](../test-spec.okf.md#3-gaps) still needs coverage.

### <a id="wu-06"></a>IOS-WU-06 · Download and recover
**Depends on** 05. **Criteria** 01.2, 08.1–3. **Decision** ADR-002.

- Qwen separates network facts and pure decisions, then drafts transfer states and waiting UI. Frontier integrates URLSession, path mapping, throttled progress, cancellation, expiry and partial-file reconciliation.
- Prove that a restricted transfer cannot automatically restart on cellular. Exercise audio and transcripts separately. Refresh remains available with background scheduling disabled.
- **Exit** — pass TC-08 including real path changes, force-quit and no duplicate job. If unproven, retain manual in-app transfer only and keep the gate open.

### <a id="wu-07"></a>IOS-WU-07 · Play, resume and reclaim storage
**Depends on** 06. **Criteria** 02.1–2, 03.1–2. **Decisions** ADR-002 and ADR-003.

- Qwen extracts resume math and drafts UI states, position tests and cleanup preview. Frontier owns audio session lifecycle, command handlers, loaded-item protection, generation checks and destructive paths.
- Deliver the mini-player, Now Playing, explicit streaming, storage rules, manual approval and unfollow. Exercise actual duration, interruptions, locked playback and storage exhaustion.
- **Exit** — [Gate 02](#gate-02) on a real iPhone with Wi-Fi disabled after download. Android still passes full checks.

### <a id="wu-08"></a>IOS-WU-08 · Find shows and passages without AI
**Depends on** 07 and Gate 02. **Criteria** 01.3, 04.1, 05.1–2. **Decisions** ADR-001 and ADR-004.

- Qwen drafts transcript parsing, source labels, chunking, paged BM25 and a directory adapter against fakes. Frontier measures interop and verifies ranking, source identity, no-hit behavior and direct RSS with the provider removed.
- **Exit** — synthetic search yields the same ordered IDs on both clients, tapping a cue seeks correctly, stale sources disappear. No directory calls in tests and no AI required.

### <a id="wu-09"></a>IOS-WU-09 · Opt-in answers, summaries and feedback
**Depends on** 08. **Criteria** 04–06, 07.2, 09–11. **Decision** ADR-004.

- Qwen drafts prompt and citation plans, deterministic reducers and fake server tests per ticket. Frontier owns consent, Keychain lifecycle, endpoint validation, cancellation, stream termination, immutable reporting and conditional writes.
- Integrate a user-selected HTTPS server, with AI off by default. Verify complete player and search operation when every backend is removed. Include a reviewable report draft. Gate optional HTTPS report delivery independently.
- **Exit** — TC-04–06 and TC-09–11 pass, a second fake server receives zero old data, no partial summary replaces a saved one, no weights ship.

### <a id="wu-10"></a>IOS-WU-10 · Prove portability and accessibility
**Depends on** 07 and Gate 02. **Criteria** 12.1–2. **Decision** ADR-003.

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

## Decisions and handoff

| Gate | Decision maker and evidence | State |
| --- | --- | --- |
| <a id="gate-01"></a>IOS-GATE-01 | Owner reviews the frontier comparison of parity, costs and Swift replacement and selects the implementation | Pending |
| <a id="gate-02"></a>IOS-GATE-02 | Frontier verifies player, lock screen, real network and file races. Owner reviews private build scope | Pending |
| <a id="gate-03"></a>IOS-GATE-03 | Owner approves a named archive for TestFlight with device, privacy and support evidence | Pending |
| <a id="gate-04"></a>IOS-GATE-04 | Owner reviews beta defects, updated requirements, disclosures and archive before App Store submission | Pending |

Record results in the [evidence map](./evidence-map.okf.md#record). A partial or blocked check cannot close a gate.
