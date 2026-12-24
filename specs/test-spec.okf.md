---
type: test-spec
title: "Recall Pods (POD) — Agentic Test & Verification Specification"
description: "Co-located verification matrix mapping Product Acceptance Criteria, Interface Contracts, Data Invariants, and NFRs to executable unit, integration, contract, and load tests."
resource: "app/src/test/java/app/recall/pods/"
tags:
  - test-spec
  - verification
  - quality-gates
  - phase-3
  - test
aidlc:
  module_code: "POD"
  phase: "test"
  status: "draft"
  coverage_targets:
    domain_branch_coverage: "100%"
    application_line_coverage: "90%"
generated:
  by: "agent/qwen4-35b-a3b"
  at: "2026-12-24T18:00:00Z"
sources:
  - resource: "../01-product/product-spec.okf.md"
    description: "Product requirements and acceptance criteria"
  - resource: "../02-architecture/solution-design.okf.md"
    description: "Quality attributes and NFRs"
  - resource: "../02-architecture/interface-contract.okf.md"
    description: "API, idempotency, and event contracts"
  - resource: "../02-architecture/data-schema.okf.md"
    description: "Database tables and transaction invariants"
  - resource: "./build-plan.okf.md"
    description: "Work units and completion gates"
---

# Recall Pods (POD) — Agentic Test & Verification Specification

> **VERIFICATION INTEGRITY RULES FOR AGENTS:**
> 1. **Never Weaken a Test to Make It Pass:** If a test fails, fix the implementation code or escalate if an upstream spec has a contradiction.
> 2. **No Mocking Inside Integration Tests:** Integration tests (`*.int.test.*`) must run against real ephemeral database/broker containers, never mocked SQL repositories.
> 3. **1:1 Traceability:** Every `POD-REQ-XX` must have at least one automated assertion in Section 2.

---

## 1. End-to-End Traceability Summary

| Test ID | Test Level | Source Spec ID(s) | Scenario / Assertion Summary | Test File Path | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| [`POD-TC-01`](#tc-01) | `Unit` | `POD-REQ-01` | Retention policy keeps latest episodes; feed parser extracts valid entries | `RetentionTest`, `FeedParserTest` | `pending` |
| [`POD-TC-02`](#tc-02) | `Unit` | `POD-REQ-02` | Memory saver cleans unprotected episodes; retention policy protects loaded/playing files | `RetentionTest`, `UxHelpersTest` | `pending` |
| [`POD-TC-03`](#tc-03) | `Unit` | `POD-REQ-03` | Background playback resumes from saved position; playback files survive cleanup | `UxHelpersTest`, `KaiFindingsTest` | `pending` |
| [`POD-TC-04`](#tc-04) | `Unit` | `POD-REQ-04` | Summarizer produces summary; prompt budget prevents overflow; saved summaries persist | `AiUtilsTest`, `PromptBudgetTest` | `pending` |
| [`POD-TC-05`](#tc-05) | `Unit` | `POD-REQ-05` | BM25 keyword search retrieves relevant transcript chunks; follow-up questions use sources | `TranscriptsTest`, `FollowUpTest`, `PromptBudgetTest` | `pending` |
| [`POD-TC-06`](#tc-06) | `Unit` | `POD-REQ-06` | Device profiler selects backend; model actions UI reflects runtime choice; system model wait handles loading | `DeviceProfilerTest`, `DefaultModelTest`, `ModelActionsTest`, `SystemModelWaitTest` | `pending` |
| [`POD-TC-07`](#tc-07) | `Unit` | `POD-REQ-07` | Model download worker resumes partial downloads; catalog validates SHA-256; Granite catalog pins revision | `AiUtilsTest`, `ModelJobsTest`, `GraniteCatalogTest` | `pending` |
| [`POD-TC-08`](#tc-08) | `Unit` | `POD-REQ-08` | Download policy honors network setting; download gate rechecks during transfer | `DownloadAndLogsTest`, `DownloadGateTest` | `pending` |
| [`POD-TC-09`](#tc-09) | `Unit` | `POD-REQ-09` | Server policy blocks non-HTTPS for remote hosts; keys tied to origin; pinned backend keeps destination | `ServerPolicyTest` | `pending` |
| [`POD-TC-10`](#tc-10) | `Unit` | `POD-REQ-10` | App logs hold event codes only; error text sanitizes free text; log review dialog gates sharing | `DownloadAndLogsTest`, `ErrorEventsTest`, `LogReviewTest`, `RecoveryTest` | `pending` |
| [`POD-TC-11`](#tc-11) | `Unit` | `POD-REQ-11` | AI report dialog sends feedback; UX helpers format report payload | `ReportSendTest`, `UxHelpersTest` | `pending` |
| [`POD-TC-12`](#tc-12) | `Unit` | `POD-ADR-002` | Crash guard demotes accelerator after native crash; sentinel clears on success; emulator defaults to CPU | `CrashGuardTest` | `pending` |
| [`POD-TC-13`](#tc-13) | `Unit` | `POD-ADR-004` | Episode identity test verifies show and episode ids are never reused | `EpisodeIdentityTest` | `pending` |
| [`POD-TC-14`](#tc-14) | `Unit` | `POD-ADR-007` | Server policy test verifies each AI job stays on one backend; keys tied to origin | `ServerPolicyTest` | `pending` |
| [`POD-TC-15`](#tc-15) | `Unit` | `POD-ADR-008` | Download and logs test verifies logs hold event codes, never free text | `DownloadAndLogsTest` | `pending` |

---

## 2. Authoritative Test Case Specifications

### <a id="tc-01"></a>`POD-TC-01`: Follow Shows & Episode Retention (`Unit`)
* **Status:** `pending`
* **Target Files:** `app/src/test/java/app/recall/pods/RetentionTest.kt`, `app/src/test/java/app/recall/pods/FeedParserTest.kt`
* **Required Scenarios:**
  1. `RetentionTest` verifies the retention policy keeps the latest N episodes per show.
  2. `FeedParserTest` verifies the feed parser extracts valid episode entries from RSS/Atom feeds.

---

### <a id="tc-02"></a>`POD-TC-02`: Storage Cleanup Without Data Loss (`Unit`)
* **Status:** `pending`
* **Target Files:** `app/src/test/java/app/recall/pods/RetentionTest.kt`, `app/src/test/java/app/recall/pods/UxHelpersTest.kt`
* **Required Scenarios:**
  1. `RetentionTest` verifies the memory saver cleans unprotected episodes while preserving loaded/playing files.
  2. `UxHelpersTest` verifies UX helpers correctly identify protected episodes.

---

### <a id="tc-03"></a>`POD-TC-03`: Background Playback & Resume Position (`Unit`)
* **Status:** `pending`
* **Target Files:** `app/src/test/java/app/recall/pods/UxHelpersTest.kt`, `app/src/test/java/app/recall/pods/KaiFindingsTest.kt`
* **Required Scenarios:**
  1. `UxHelpersTest` verifies playback position is saved and restored correctly.
  2. `KaiFindingsTest` verifies playback files survive cleanup operations.

---

### <a id="tc-04"></a>`POD-TC-04`: Episode Summarization (`Unit`)
* **Status:** `pending`
* **Target Files:** `app/src/test/java/app/recall/pods/AiUtilsTest.kt`, `app/src/test/java/app/recall/pods/PromptBudgetTest.kt`
* **Required Scenarios:**
  1. `AiUtilsTest` verifies the summarizer produces a summary from episode text.
  2. `PromptBudgetTest` verifies the prompt budget prevents token overflow.

---

### <a id="tc-05"></a>`POD-TC-05`: On-Device Q&A with Sources (`Unit`)
* **Status:** `pending`
* **Target Files:** `app/src/test/java/app/recall/pods/TranscriptsTest.kt`, `app/src/test/java/app/recall/pods/FollowUpTest.kt`, `app/src/test/java/app/recall/pods/PromptBudgetTest.kt`
* **Required Scenarios:**
  1. `TranscriptsTest` verifies BM25 keyword search retrieves relevant transcript chunks.
  2. `FollowUpTest` verifies follow-up questions use retrieved sources.
  3. `PromptBudgetTest` verifies prompt budget prevents overflow during Q&A.

---

### <a id="tc-06"></a>`POD-TC-06`: Listener Chooses AI Backend (`Unit`)
* **Status:** `pending`
* **Target Files:** `app/src/test/java/app/recall/pods/DeviceProfilerTest.kt`, `app/src/test/java/app/recall/pods/DefaultModelTest.kt`, `app/src/test/java/app/recall/pods/ModelActionsTest.kt`, `app/src/test/java/app/recall/pods/SystemModelWaitTest.kt`
* **Required Scenarios:**
  1. `DeviceProfilerTest` verifies the device profiler selects an appropriate backend.
  2. `DefaultModelTest` verifies the default model selection logic.
  3. `ModelActionsTest` verifies the model actions UI reflects the runtime choice.
  4. `SystemModelWaitTest` verifies the system model wait handles loading states.

---

### <a id="tc-07"></a>`POD-TC-07`: Model Download & Integrity (`Unit`)
* **Status:** `pending`
* **Target Files:** `app/src/test/java/app/recall/pods/AiUtilsTest.kt`, `app/src/test/java/app/recall/pods/ModelJobsTest.kt`, `app/src/test/java/app/recall/pods/GraniteCatalogTest.kt`
* **Required Scenarios:**
  1. `AiUtilsTest` verifies model download worker resumes partial downloads.
  2. `ModelJobsTest` verifies model catalog validates SHA-256 checksums.
  3. `GraniteCatalogTest` verifies the Granite catalog pins model revisions.

---

### <a id="tc-08"></a>`POD-TC-08`: Download Network Policy (`Unit`)
* **Status:** `pending`
* **Target Files:** `app/src/test/java/app/recall/pods/DownloadAndLogsTest.kt`, `app/src/test/java/app/recall/pods/DownloadGateTest.kt`
* **Required Scenarios:**
  1. `DownloadAndLogsTest` verifies the download policy honors the network setting.
  2. `DownloadGateTest` verifies the download gate rechecks the network during transfer.

---

### <a id="tc-09"></a>`POD-TC-09`: Server Policy & Key Isolation (`Unit`)
* **Status:** `pending`
* **Target Files:** `app/src/test/java/app/recall/pods/ServerPolicyTest.kt`
* **Required Scenarios:**
  1. `ServerPolicyTest` verifies plain HTTP is only allowed for loopback and home network addresses.
  2. `ServerPolicyTest` verifies invalid addresses and embedded credentials are rejected.
  3. `ServerPolicyTest` verifies a key entered for server A never reaches server B.
  4. `ServerPolicyTest` verifies redirects are not followed with keys or prompts.
  5. `ServerPolicyTest` verifies a job stops when the provider changes mid-stream.
  6. `ServerPolicyTest` verifies a pinned backend keeps its destination.

---

### <a id="tc-10"></a>`POD-TC-10`: Private Data in Logs (`Unit`)
* **Status:** `pending`
* **Target Files:** `app/src/test/java/app/recall/pods/DownloadAndLogsTest.kt`, `app/src/test/java/app/recall/pods/ErrorEventsTest.kt`, `app/src/test/java/app/recall/pods/LogReviewTest.kt`, `app/src/test/java/app/recall/pods/RecoveryTest.kt`
* **Required Scenarios:**
  1. `DownloadAndLogsTest` verifies app logs hold event codes only, never free text.
  2. `ErrorEventsTest` verifies error text sanitizes free text.
  3. `LogReviewTest` verifies the log review dialog gates sharing.
  4. `RecoveryTest` verifies recovery flows do not leak private data.

---

### <a id="tc-11"></a>`POD-TC-11`: AI Response Reporting (`Unit`)
* **Status:** `pending`
* **Target Files:** `app/src/test/java/app/recall/pods/ReportSendTest.kt`, `app/src/test/java/app/recall/pods/UxHelpersTest.kt`
* **Required Scenarios:**
  1. `ReportSendTest` verifies the AI report dialog sends feedback.
  2. `UxHelpersTest` verifies UX helpers format the report payload.

---

### <a id="tc-12"></a>`POD-TC-12`: Native Crash Guard (`Unit`)
* **Status:** `pending`
* **Target Files:** `app/src/test/java/app/recall/pods/CrashGuardTest.kt`
* **Required Scenarios:**
  1. `CrashGuardTest` verifies the crash guard demotes an accelerator after a native crash.
  2. `CrashGuardTest` verifies a screen asking during GPU start does not demote it.
  3. `CrashGuardTest` verifies the sentinel clears on success and resets on new app version.
  4. `CrashGuardTest` verifies the emulator defaults to CPU and debug override wins.

---

### <a id="tc-13"></a>`POD-TC-13`: Episode Identity Never Reused (`Unit`)
* **Status:** `pending`
* **Target Files:** `app/src/test/java/app/recall/pods/EpisodeIdentityTest.kt`
* **Required Scenarios:**
  1. `EpisodeIdentityTest` verifies show and episode ids are never reused.

---

### <a id="tc-14"></a>`POD-TC-14`: Backend Pinning & Key Origin (`Unit`)
* **Status:** `pending`
* **Target Files:** `app/src/test/java/app/recall/pods/ServerPolicyTest.kt`
* **Required Scenarios:**
  1. `ServerPolicyTest` verifies each AI job stays on one backend.
  2. `ServerPolicyTest` verifies keys are tied to an origin.

---

### <a id="tc-15"></a>`POD-TC-15`: Event Codes in Logs (`Unit`)
* **Status:** `pending`
* **Target Files:** `app/src/test/java/app/recall/pods/DownloadAndLogsTest.kt`
* **Required Scenarios:**
  1. `DownloadAndLogsTest` verifies logs hold event codes, never free text.

---

## 3. Deterministic Test Data & Fixtures

* **Fixture Location:** `app/src/test/java/app/recall/pods/fixtures/`
* **Synthetic Data Rules:**
  * Never use production PII or real customer emails/IDs in fixtures.
  * Use deterministic seeded UUIDs (`00000000-0000-7000-8000-000000000001`) and frozen clocks (`2026-12-24T18:00:00Z`) so assertions are reproducible across runs.

---

## 4. Manual Checks & Gaps

The following items have no automated test evidence today. They must not be described as done in any spec.

| Gap ID | Description | Evidence Status |
| :--- | :--- | :--- |
| `POD-GAP-01` | Release: the app is a draft in Play Console and production is inactive. | No automated check. Owner's console, 2026-12-24. |
| `POD-GAP-02` | On-device answers: no recorded check of answer or summary quality from Gemma 4, Granite or Gemini Nano. | No automated check. |
| `POD-GAP-03` | G3 and G5: Granite 1B is import-only, and no Granite file has been downloaded and run in full. | No automated check. |
| `POD-GAP-04` | D1: the privacy policy still says logs include "recent error messages" and that a Hugging Face token is sent with a download. Since L1 and G4 neither is true for the built-in models. | No automated check. |
| `POD-GAP-05` | V1: the full release checks haven't been recorded for 0.1.3. | No automated check. |
| `POD-GAP-06` | Report service: the receiver's operator, retention and deletion process are undecided. | No automated check. |
| `POD-GAP-07` | Speech-to-text, semantic search, GGUF models, OPML: planned in PLAN.md phases 2–5 and not built. | No automated check. |
| `POD-GAP-08` | UI tests: there are no automated Compose or instrumentation tests. | No automated check. |
