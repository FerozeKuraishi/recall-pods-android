---
type: build-plan
title: "Recall Pods (POD) — Agentic Build Plan & Handoff State"
description: "Decomposes Product & Solution specs into atomic, dependency-ordered agent work units with explicit human approval gates and session handoff tracking."
resource: "app/src/main/java/app/recall/pods/"
tags:
  - build-plan
  - aidlc-state
  - agent-handoff
  - phase-3
  - build
aidlc:
  module_code: "POD"
  phase: "build"
  status: "in-progress"
  active_work_unit: "POD-WU-10"
  assigned_agent_role: "agent/qwen4-35b-a3b"
generated:
  by: "agent/qwen4-35b-a3b"
  at: "2026-12-24T18:00:00Z"
sources:
  - resource: "./history/PLAN.md"
    description: "Architecture and phase plan"
  - resource: "./history/UX_PLAN.md"
    description: "UX tickets UX01–UX14"
  - resource: "./history/RELEASE_PLAN.md"
    description: "Release tickets L1–L4, N1–N4, G1–G5, D1, V1"
  - resource: "./evidence-map.okf.md"
    description: "Requirement, code, test and commit evidence"
---

# Recall Pods (POD) — Agentic Build Plan & Handoff State

> **AGENT EXECUTION PROTOCOL:**
> 1. Work on **one Work Unit (`POD-WU-XX`) at a time** in dependency order.
> 2. Never cross a `[HUMAN GATE]` without explicit sign-off recorded in Section 3.
> 3. Before ending your turn or handing off to another agent, update **Section 4 (Session Handoff Log)** and `aidlc.active_work_unit` in the YAML frontmatter.

---

## 1. Work Unit Dependency & Execution Graph

```mermaid
flowchart LR
    WU01["WU-01: Prototype"] --> WU02["WU-02: Redesign"]
    WU02 --> WU03["WU-03: Release Fixes R1-R5"]
    WU03 --> WU04["WU-04: Follow-ups"]
    WU04 --> WU05["WU-05: L1+N1"]
    WU05 --> WU06["WU-06: N2+N3"]
    WU06 --> WU07["WU-07: L4+N4"]
    WU07 --> WU08["WU-08: L2+L3"]
    WU08 --> WU09["WU-09: G1+G2"]
    WU09 --> WU10["WU-10: G4 for 350M"]
    WU10 --> WU11["WU-11: G3"]
    WU11 --> WU12["WU-12: G5"]
    WU12 --> WU13["WU-13: D1"]
    WU13 --> WU14["WU-14: V1"]
```

---

## 2. Authoritative Work Unit Specifications

### <a id="wu-01"></a>`POD-WU-01`: Prototype
* **Status:** `completed`
* **Depends On:** `None`
* **Traces To:** [`POD-REQ-01`](./evidence-map.okf.md#2-requirements), [`POD-REQ-03`](./evidence-map.okf.md#2-requirements), [`POD-REQ-05`](./evidence-map.okf.md#2-requirements), [`POD-REQ-06`](./evidence-map.okf.md#2-requirements), [`POD-REQ-07`](./evidence-map.okf.md#2-requirements), [`POD-ADR-003`](./evidence-map.okf.md#3-decisions), [`POD-ADR-004`](./evidence-map.okf.md#3-decisions)
* **Target Files to Create / Modify:**
  * `app/src/main/java/app/recall/pods/data/Sync.kt`
  * `app/src/main/java/app/recall/pods/feed/FeedParser.kt`
  * `app/src/main/java/app/recall/pods/play/PlaybackService.kt`
  * `app/src/main/java/app/recall/pods/ai/Transcripts.kt`
  * `app/src/main/java/app/recall/pods/ai/LlmBackend.kt`
  * `app/src/main/java/app/recall/pods/data/Store.kt`
* **Implementation Instructions for Agent:**
  * Not recorded. This unit was completed at commit `237e881` (2026-10-06) with no spec.
* **Completion Gate Criteria:**
  * [x] Working prototype committed at `237e881`.
  * [x] Unit tests and two real feeds verified.

---

### <a id="wu-02"></a>`POD-WU-02`: Redesign
* **Status:** `completed`
* **Depends On:** [`POD-WU-01`](#wu-01)
* **Traces To:** [`POD-REQ-02`](./evidence-map.okf.md#2-requirements), [`POD-REQ-06`](./evidence-map.okf.md#2-requirements), [`POD-ADR-001`](./evidence-map.okf.md#3-decisions), [`POD-ADR-002`](./evidence-map.okf.md#3-decisions), [`POD-ADR-006`](./evidence-map.okf.md#3-decisions)
* **Target Files to Create / Modify:**
  * `app/src/main/java/app/recall/pods/data/MemorySaver.kt`
  * `app/src/main/java/app/recall/pods/policy/Retention.kt`
  * `app/src/main/java/app/recall/pods/ai/AiRuntime.kt`
  * `app/src/main/java/app/recall/pods/ai/ModelCatalog.kt`
  * `app/src/main/java/app/recall/pods/ai/CrashGuard.kt`
* **Implementation Instructions for Agent:**
  * Not recorded. This unit was completed at commit `a3dd558` (2026-12-21). UX tickets were drafted by `gpt-oss:20b` through Ollama, then heavily corrected or rewritten by Claude Opus 5.5.
* **Completion Gate Criteria:**
  * [x] Redesign committed at `a3dd558`.
  * [x] Emulator checks driven by `qwen4:35b-a3b`; Claude compared results with logs and screenshots.

---

### <a id="wu-03"></a>`POD-WU-03`: Release Fixes R1–R5
* **Status:** `completed`
* **Depends On:** [`POD-WU-02`](#wu-02)
* **Traces To:** [`POD-REQ-03`](./evidence-map.okf.md#2-requirements), [`POD-REQ-04`](./evidence-map.okf.md#2-requirements), [`POD-REQ-09`](./evidence-map.okf.md#2-requirements), [`POD-REQ-11`](./evidence-map.okf.md#2-requirements), [`POD-ADR-004`](./evidence-map.okf.md#3-decisions), [`POD-ADR-007`](./evidence-map.okf.md#3-decisions)
* **Target Files to Create / Modify:**
  * `app/src/main/java/app/recall/pods/ai/ServerPolicy.kt`
  * `app/src/main/java/app/recall/pods/data/Store.kt`
  * `app/src/main/java/app/recall/pods/ai/Features.kt`
  * `app/src/main/java/app/recall/pods/ai/AiReport.kt`
* **Implementation Instructions for Agent:**
  * Not recorded. This unit was completed across commits `b08d534`, `312ff04`, `8ee2d36`, `87f5f33`, `c0ab7cc` and merged after `162f00d`.
* **Completion Gate Criteria:**
  * [x] R1–R5 merged after `162f00d`.
  * [x] `qwen4:35b-a3b` ran most emulator checks for R1–R4.

---

### <a id="wu-04"></a>`POD-WU-04`: Follow-ups
* **Status:** `completed`
* **Depends On:** [`POD-WU-03`](#wu-03)
* **Traces To:** [`POD-REQ-04`](./evidence-map.okf.md#2-requirements), [`POD-REQ-05`](./evidence-map.okf.md#2-requirements), [`POD-REQ-07`](./evidence-map.okf.md#2-requirements), [`POD-REQ-10`](./evidence-map.okf.md#2-requirements)
* **Target Files to Create / Modify:**
  * `app/src/main/java/app/recall/pods/ai/PromptBudget.kt`
  * `app/src/main/java/app/recall/pods/ai/Transcripts.kt`
  * `app/src/main/java/app/recall/pods/ai/ModelCatalog.kt`
  * `app/src/main/java/app/recall/pods/diag/AppLogs.kt`
* **Implementation Instructions for Agent:**
  * Not recorded. This unit was completed across commits `798e9ff`, `2803db1`, `26ca6d8`, `df590ef`, `8c9be83`, `01a5523` and merged after `162f00d`.
* **Completion Gate Criteria:**
  * [x] Follow-ups merged after `162f00d`.

---

### <a id="wu-05"></a>`POD-WU-05`: L1 + N1
* **Status:** `completed`
* **Depends On:** [`POD-WU-04`](#wu-04)
* **Traces To:** [`POD-REQ-08`](./evidence-map.okf.md#2-requirements), [`POD-REQ-10`](./evidence-map.okf.md#2-requirements), [`POD-ADR-005`](./evidence-map.okf.md#3-decisions), [`POD-ADR-008`](./evidence-map.okf.md#3-decisions)
* **Target Files to Create / Modify:**
  * `app/src/main/java/app/recall/pods/diag/AppLogs.kt`
  * `app/src/main/java/app/recall/pods/policy/DownloadPolicy.kt`
  * `app/src/main/java/app/recall/pods/policy/DownloadGate.kt`
  * `app/src/test/java/app/recall/pods/DownloadAndLogsTest.kt`
  * `app/src/test/java/app/recall/pods/DownloadGateTest.kt`
* **Implementation Instructions for Agent:**
  * Not recorded. This unit was completed across commits `030614d`, `003f246`, `1d905ff` and merged after `162f00d`.
* **Completion Gate Criteria:**
  * [x] L1 and N1 merged after `162f00d`.

---

### <a id="wu-06"></a>`POD-WU-06`: N2 + N3
* **Status:** `completed`
* **Depends On:** [`POD-WU-05`](#wu-05)
* **Traces To:** [`POD-REQ-08`](./evidence-map.okf.md#2-requirements), [`POD-ADR-005`](./evidence-map.okf.md#3-decisions)
* **Target Files to Create / Modify:**
  * `app/src/main/java/app/recall/pods/data/Sync.kt`
  * `app/src/main/java/app/recall/pods/feed/Net.kt`
  * `app/src/main/java/app/recall/pods/work/ModelDownloadWorker.kt`
  * `app/src/main/java/app/recall/pods/ui/MemorySaverScreen.kt`
  * `app/src/main/java/app/recall/pods/ui/ModelActions.kt`
* **Implementation Instructions for Agent:**
  * Not recorded. This unit was completed and merged after `162f00d`.
* **Completion Gate Criteria:**
  * [x] N2 and N3 merged after `162f00d`.

---

### <a id="wu-07"></a>`POD-WU-07`: L4 + N4
* **Status:** `completed`
* **Depends On:** [`POD-WU-06`](#wu-06)
* **Traces To:** [`POD-REQ-08`](./evidence-map.okf.md#2-requirements), [`POD-REQ-10`](./evidence-map.okf.md#2-requirements), [`POD-ADR-005`](./evidence-map.okf.md#3-decisions)
* **Target Files to Create / Modify:**
  * `app/src/main/java/app/recall/pods/MainActivity.kt`
  * `app/src/main/java/app/recall/pods/RecallApp.kt`
  * `app/src/main/java/app/recall/pods/diag/AppLogs.kt`
  * `app/src/main/java/app/recall/pods/work/RefreshWorker.kt`
  * `app/src/main/java/app/recall/pods/work/ModelDownloadWorker.kt`
  * `app/src/main/java/app/recall/pods/ui/AppViewModel.kt`
* **Implementation Instructions for Agent:**
  * Not recorded. This unit was completed and merged after `162f00d`.
* **Completion Gate Criteria:**
  * [x] L4 and N4 merged after `162f00d`.

---

### <a id="wu-08"></a>`POD-WU-08`: L2 + L3
* **Status:** `completed`
* **Depends On:** [`POD-WU-07`](#wu-07)
* **Traces To:** [`POD-REQ-10`](./evidence-map.okf.md#2-requirements), [`POD-ADR-008`](./evidence-map.okf.md#3-decisions)
* **Target Files to Create / Modify:**
  * `app/src/main/java/app/recall/pods/ui/AppViewModel.kt`
  * `app/src/main/java/app/recall/pods/data/Sync.kt`
  * `app/src/main/java/app/recall/pods/work/ModelDownloadWorker.kt`
  * `app/src/main/java/app/recall/pods/play/PlaybackService.kt`
  * `app/src/main/java/app/recall/pods/ui/LogReportDialog.kt`
  * `app/src/main/java/app/recall/pods/diag/AppLogs.kt`
* **Implementation Instructions for Agent:**
  * Not recorded. This unit was completed and merged after `162f00d`.
* **Completion Gate Criteria:**
  * [x] L2 and L3 merged after `162f00d`.

---

### <a id="wu-09"></a>`POD-WU-09`: G1 + G2
* **Status:** `completed`
* **Depends On:** [`POD-WU-08`](#wu-08)
* **Traces To:** [`POD-REQ-07`](./evidence-map.okf.md#2-requirements), [`POD-ADR-006`](./evidence-map.okf.md#3-decisions)
* **Target Files to Create / Modify:**
  * `app/src/main/java/app/recall/pods/ai/Features.kt`
  * `app/src/main/java/app/recall/pods/ai/DeviceProfiler.kt`
  * `app/src/main/java/app/recall/pods/ai/ModelCatalog.kt`
  * `app/src/main/java/app/recall/pods/ai/AiRuntime.kt`
  * `app/src/main/java/app/recall/pods/ai/LiteRtLmBackend.kt`
  * `app/src/test/java/app/recall/pods/AiUtilsTest.kt`
* **Implementation Instructions for Agent:**
  * Not recorded. This unit was completed and merged after `162f00d`.
* **Completion Gate Criteria:**
  * [x] G1 and G2 merged after `162f00d`.

---

### <a id="wu-10"></a>`POD-WU-10`: G4 for 350M
* **Status:** `completed`
* **Depends On:** [`POD-WU-09`](#wu-09)
* **Traces To:** [`POD-REQ-07`](./evidence-map.okf.md#2-requirements), [`POD-ADR-006`](./evidence-map.okf.md#3-decisions)
* **Target Files to Create / Modify:**
  * `app/src/main/java/app/recall/pods/ui/AiModelsDialog.kt`
  * `app/src/main/java/app/recall/pods/ui/ModelActions.kt`
  * `app/src/main/java/app/recall/pods/ui/AppViewModel.kt`
  * `app/src/main/java/app/recall/pods/work/ModelDownloadWorker.kt`
  * `app/src/main/java/app/recall/pods/ai/ModelCatalog.kt`
  * `app/src/test/java/app/recall/pods/ModelActionsTest.kt`
  * `app/src/test/java/app/recall/pods/AiUtilsTest.kt`
* **Implementation Instructions for Agent:**
  * Not recorded. This unit was completed and merged after `162f00d`.
* **Completion Gate Criteria:**
  * [x] G4 for 350M merged after `162f00d`.

---

### <a id="wu-11"></a>`POD-WU-11`: G3
* **Status:** `pending`
* **Depends On:** [`POD-WU-10`](#wu-10)
* **Traces To:** [`POD-REQ-07`](./evidence-map.okf.md#2-requirements), [`POD-ADR-006`](./evidence-map.okf.md#3-decisions)
* **Target Files to Create / Modify:**
  * `app/build.gradle.kts`
  * `app/src/main/java/app/recall/pods/ai/LiteRtLmBackend.kt`
  * `app/src/main/java/app/recall/pods/ai/CrashGuard.kt`
* **Implementation Instructions for Agent:**
  * Isolate the dependency change from the catalog edit. Evaluate a pinned compatible stable release from Google Maven, starting with 0.19.1. Recheck minimum SDK, APIs, native libraries and 16 KB compatibility.
  * Pass when a physical ARM64 phone opens the pinned 1B candidate via test import, answers a question and summarizes on CPU. Exercise GPU fallback, cancellation, unload and an existing Gemma model. If this fails, keep 1B disabled with a reason, record the failure and proceed with 350M independently.
* **Completion Gate Criteria:**
  * [ ] Physical ARM64 device test passed or 1B kept disabled with recorded failure.
  * [ ] Dependency change isolated from catalog edit.

---

### <a id="wu-12"></a>`POD-WU-12`: G5
* **Status:** `pending`
* **Depends On:** [`POD-WU-11`](#wu-11)
* **Traces To:** [`POD-REQ-07`](./evidence-map.okf.md#2-requirements), [`POD-ADR-006`](./evidence-map.okf.md#3-decisions)
* **Target Files to Create / Modify:**
  * `app/src/main/java/app/recall/pods/ai/ModelCatalog.kt`
  * `app/src/main/java/app/recall/pods/ui/ModelActions.kt`
  * `app/src/main/java/app/recall/pods/work/ModelDownloadWorker.kt`
* **Implementation Instructions for Agent:**
  * With an approved test device and network, download each enabled file from the picker. Compare its full SHA-256 with the record. Interrupt, resume, restart the app, disconnect the network, ask a cited question and summarize a long episode. Check Use, delete, re-download and return to the previous model. Record device, ABI, runtime, backend, elapsed time and failure reason. Withhold any failing entry independently. Never substitute another Granite variant, GGUF or safetensors file under these IDs.
* **Completion Gate Criteria:**
  * [ ] Full SHA-256 verified for each enabled file on a physical device.
  * [ ] Device, ABI, runtime, backend, elapsed time and failure reason recorded.

---

### <a id="wu-13"></a>`POD-WU-13`: D1
* **Status:** `pending`
* **Depends On:** [`POD-WU-12`](#wu-12)
* **Traces To:** [`POD-REQ-10`](./evidence-map.okf.md#2-requirements), [`POD-ADR-008`](./evidence-map.okf.md#3-decisions)
* **Target Files to Create / Modify:**
  * `docs/legal/privacy-policy.md`
  * `README.md`
  * `store-listing/PLAY_CONSOLE_GUIDE.md`
  * `app/src/test/java/app/recall/pods/UxHelpersTest.kt`
* **Implementation Instructions for Agent:**
  * After L4, N4 and the enabled Granite work, reconcile the privacy policy, README and Play Console guide. Document the download default and scope, diagnostic fields, local retention, preview, copy, deletion, support recipient and user-initiated email. Check Android logging guidance and Play Data safety guidance. Run `UxHelpersTest.kt` and compare the bundled and public policy. Keep owner decisions explicit.
* **Completion Gate Criteria:**
  * [ ] Privacy policy, README and Play Console guide reconciled with final behavior.
  * [ ] `UxHelpersTest.kt` passes.

---

### <a id="wu-14"></a>`POD-WU-14`: V1
* **Status:** `pending`
* **Depends On:** [`POD-WU-13`](#wu-13)
* **Traces To:** [`POD-REQ-01`](./evidence-map.okf.md#2-requirements), [`POD-REQ-02`](./evidence-map.okf.md#2-requirements), [`POD-REQ-03`](./evidence-map.okf.md#2-requirements), [`POD-REQ-04`](./evidence-map.okf.md#2-requirements), [`POD-REQ-05`](./evidence-map.okf.md#2-requirements), [`POD-REQ-06`](./evidence-map.okf.md#2-requirements), [`POD-REQ-07`](./evidence-map.okf.md#2-requirements), [`POD-REQ-08`](./evidence-map.okf.md#2-requirements), [`POD-REQ-09`](./evidence-map.okf.md#2-requirements), [`POD-REQ-10`](./evidence-map.okf.md#2-requirements), [`POD-REQ-11`](./evidence-map.okf.md#2-requirements)
* **Target Files to Create / Modify:**
  * `app/build.gradle.kts`
  * `scripts/ux-fixture.cjs`
* **Implementation Instructions for Agent:**
  * Run from the repository root with JDK 17 and Android SDK 37. Execute all unit tests, assemble debug, run lint and bundle release. Record the commit, version, bundle hash, signatures, lint and test counts. Repeat 16 KB packaging and runtime checks, clean install and upgrade, background playback and model download with notifications denied. The owner verifies live reporting, the upload key, version code availability, listing and foreground service declarations before internal testing. Report outstanding device or Console checks as pending. This plan authorizes no upload.
* **Completion Gate Criteria:**
  * [ ] All unit tests pass.
  * [ ] Debug and release builds succeed.
  * [ ] Bundle hash, signatures, lint and test counts recorded.
  * [ ] R1–R5 regression checks reconfirmed on the final candidate.
  * [ ] Owner verifies live reporting and Console readiness.

---

## 3. Human Approval Gates

| Gate ID | Checkpoint Scope | Required Reviewer | Status | Sign-off Timestamp & Notes |
| :--- | :--- | :--- | :--- | :--- |
| `POD-GATE-01` | Pre-production readiness: D1 disclosures reconciled, V1 evidence recorded | Product Owner / Architect | `pending` | — |

---

## 4. Multi-Agent Session Handoff Log (Context Continuity)

| Timestamp (UTC) | Agent / Human | Work Unit | What Was Done | Next Exact Step / Blocker |
| :--- | :--- | :--- | :--- | :--- |
| *(No sessions recorded yet)* | — | — | — | Start `POD-WU-11` |
