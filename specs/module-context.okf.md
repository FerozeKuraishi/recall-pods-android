---
type: module-context
title: "Recall Pods — Co-Located Agent Context Card"
description: "Fast-loading local memory card for coding agents operating in app/src/main/java/app/recall/pods/. Summarizes boundaries, entrypoints, invariants, active decisions, and local commands."
resource: "app/src/main/java/app/recall/pods/"
tags:
  - module-context
  - agent-memory
  - co-located
  - phase-build
  - android
aidlc:
  module_code: "POD"
  phase: "build"
  status: "active"
generated:
  by: "agent/qwen4-35b-a3b"
  at: "2026-12-24T18:00:00Z"
sources:
  - resource: "./evidence-map.okf.md"
    description: "Requirement, code, test and commit evidence"
  - resource: "./history/PLAN.md"
    description: "Architecture and phase plan"
  - resource: "./history/UX_PLAN.md"
    description: "UX tickets UX01–UX14"
  - resource: "./history/RELEASE_PLAN.md"
    description: "Release tickets L, N, G, D and V"
---

# `Recall Pods` — Co-Located Agent Context Card

> **AGENT READ-FIRST DIRECTIVE:**
> You are inside `app/src/main/java/app/recall/pods/`. Read this file **before** reading or editing source files in this directory. It provides the local bounded context, entrypoints, and non-negotiable guardrails.

---

## 1. Module Purpose & Bounded Context

* **What This Module Owns:** Recall Pods is an Android podcast player that follows shows, downloads and retains episodes, plays audio in the background with resume, and runs on-device or server AI for summarization and question-answering. The module owns all domain logic, data persistence, AI orchestration, playback, and background work scheduling.
* **What This Module Explicitly Does NOT Own:** The app is a single Android application module (`app.recall.pods`). There are no sibling modules. All code lives under one namespace. External services (report receiver, Hugging Face model hosting) are not owned by this module.
* **Upstream Product Value Link:** Implements `POD-REQ-01` through `POD-REQ-11` as recorded in the evidence map. The app is a draft in Play Console; production is inactive.

---

## 2. Public Surface Area & Entrypoints

> External modules may **ONLY** import from the public entrypoints listed below. Deep imports into `domain/` or `infrastructure/` from outside this folder are forbidden.

| Entrypoint File | Exported Symbol(s) | Consumer Type | Contract Reference |
| :--- | :--- | :--- | :--- |
| `RecallApp.kt` | `RecallApp` (Application) | Android framework lifecycle | Not recorded |
| `ai/LlmBackend.kt` | `LlmBackend` interface | Internal AI subsystem | `POD-ADR-001` |
| `ai/AiRuntime.kt` | `AiRuntime`, `AiSession` | Internal AI subsystem | `POD-ADR-007` |
| `play/PlaybackService.kt` | `PlaybackService` | Android MediaSession | `POD-REQ-03` |
| `work/RefreshWorker.kt` | `RefreshWorker` | WorkManager | `POD-REQ-01` |
| `work/CleanupWorker.kt` | `CleanupWorker` | WorkManager | `POD-REQ-02` |
| `work/ModelDownloadWorker.kt` | `ModelDownloadWorker` | WorkManager | `POD-REQ-07` |

---

## 3. Co-Located File Map

```text
app/src/main/java/app/recall/pods/
├── RecallApp.kt                        # Application entrypoint; memory-pressure AI unload
├── ai/                                   # LLM backends, runtime, crash guard, transcripts, prompts
│   ├── LlmBackend.kt                     # One interface, three runtimes (POD-ADR-001)
│   ├── AiRuntime.kt                      # Session lifecycle, backend pinning (POD-ADR-007)
│   ├── CrashGuard.kt                      # Sentinel detects native crashes (POD-ADR-002)
│   ├── Transcripts.kt                     # BM25 keyword search (POD-ADR-003)
│   ├── ModelCatalog.kt                    # Pinned revisions, SHA-256 checks (POD-ADR-006)
│   ├── ServerPolicy.kt                    # Keys tied to origin (POD-ADR-007)
│   ├── LocalHttpBackend.kt                # Server backend implementation
│   ├── DeviceProfiler.kt                  # On-device model selection
│   ├── PromptBudget.kt                    # Token budget management
│   ├── Features.kt                        # Summarizer, Ask
│   ├── AiReport.kt                        # Report submission
│   └── ModelCatalog.kt                    # Model revision pinning
├── data/                                   # Persistence layer
│   ├── Store.kt                            # Database, id_counters (POD-ADR-004)
│   ├── Sync.kt                             # Feed sync, storage cleanup
│   └── MemorySaver.kt                      # Storage cleanup logic
├── policy/                                 # Retention, download policy
│   ├── Retention.kt                        # Episode retention rules
│   ├── DownloadPolicy.kt                   # Network decision (POD-ADR-005)
│   └── DownloadGate.kt                     # Rechecks during transfer
├── feed/                                   # Feed parsing and network
│   ├── FeedParser.kt                       # RSS/Atom parsing
│   └── Net.kt                              # HTTP client for feeds and models
├── play/                                   # Playback
│   ├── PlaybackService.kt                  # Media3 ExoPlayer service
│   └── PlaybackFiles.kt                    # Protect loaded episode, position logic
├── work/                                   # Background workers
│   ├── RefreshWorker.kt                    # Periodic feed refresh
│   ├── CleanupWorker.kt                    # Periodic storage cleanup
│   └── ModelDownloadWorker.kt              # Resumable model download
├── ui/                                     # Compose UI
│   ├── Player.kt                            # Player controls
│   ├── ModelActions.kt                     # Model selection UI
│   ├── LogReportDialog.kt                  # Log sharing dialog
│   └── ReportDialog.kt                     # AI report dialog
├── diag/                                   # Diagnostics
│   ├── AppLogs.kt                           # Event-code-only logging (POD-ADR-008)
│   └── ErrorText.kt                         # Error text sanitization
└── module-context.okf.md                    # [THIS FILE]
```

---

## 4. Non-Negotiable Local Rules for Coding Agents

1. **Domain Purity:** Zero I/O, zero framework decorators, zero database or HTTP imports inside pure domain logic. The `policy/` package holds pure decision logic (`Retention`, `DownloadPolicy`, `DownloadGate`).
2. **Backend Pinning (`POD-ADR-007`):** Each AI job stays on one backend. Keys are tied to an origin via `ServerPolicy`. Never mix backends within a single job.
3. **Log Hygiene (`POD-ADR-008`):** Logs hold event codes, never free text. `AppLogs` enforces this. Never log episode content, API keys, or user text.
4. **ID Never Reused (`POD-ADR-004`):** Show and episode ids are never reused. `Store.kt` uses `id_counters` to guarantee monotonic assignment.
5. **Model Integrity (`POD-ADR-006`):** Models are pinned to a revision and checked with SHA-256 before use. Never skip the checksum.
6. **Download Network Gate (`POD-ADR-005`):** One network decision, rechecked during each transfer via `DownloadGate`. Never cache the decision across transfers.
7. **Crash Guard (`POD-ADR-002`):** A saved sentinel detects native crashes while a model starts. `CrashGuard` writes the sentinel before model load and checks it on restart.
8. **Tech Debt Containment:**
   - The privacy policy still says logs include "recent error messages" and that a Hugging Face token is sent with a download. Since L1 and G4 neither is true for the built-in models. This is a known gap (D1).
   - No automated Compose or instrumentation UI tests exist.
   - Speech-to-text, semantic search, GGUF models, and OPML are planned in PLAN.md phases 2–5 and not built.

---

## 5. Local Verification Commands (Run Before Completing Any Task)

```text
1. Typecheck & static analysis : ./gradlew compileDebugKotlin
2. Lint & boundary check       : ./gradlew lintDebug
3. Unit & contract tests       : ./gradlew testDebugUnitTest
4. Build release (requires RECALL_REPORT_URL) : ./gradlew assembleRelease
```

---

## 6. Key Architectural Decisions (Quick Reference)

| ID | Decision | Key Files |
| :--- | :--- | :--- |
| `POD-ADR-001` | One `LlmBackend` interface, three runtimes | `ai/LlmBackend.kt` |
| `POD-ADR-002` | Saved sentinel detects native crashes during model start | `ai/CrashGuard.kt` |
| `POD-ADR-003` | BM25 keyword search over pages of chunks, no embeddings | `ai/Transcripts.kt` |
| `POD-ADR-004` | Show and episode ids are never reused | `data/Store.kt` |
| `POD-ADR-005` | One network decision, rechecked during each transfer | `policy/DownloadPolicy.kt`, `policy/DownloadGate.kt` |
| `POD-ADR-006` | Models pinned to a revision, checked with SHA-256 | `ai/ModelCatalog.kt` |
| `POD-ADR-007` | Each AI job stays on one backend; keys tied to origin | `ai/AiRuntime.kt`, `ai/ServerPolicy.kt` |
| `POD-ADR-008` | Logs hold event codes, never free text | `diag/AppLogs.kt` |

---

## 7. Build Configuration Notes

* **Namespace:** `app.recall.pods`
* **Min SDK:** 31, Target SDK: 36, Compile SDK: 37
* **Version:** 0.1.3 (versionCode 4)
* **Debug builds** append `.debug` to the application ID and `-debug` to the version name.
* **Release builds** require `RECALL_REPORT_URL` (HTTPS, no credentials) in `~/.gradle/gradle.properties`. The `checkReportEndpoint` task enforces this.
* **Signing** requires `RECALL_STORE_FILE` and `RECALL_STORE_PASSWORD` in `~/.gradle/gradle.properties`. Without them, release builds stay unsigned.
* **Key dependencies:** Compose BOM 2026.09.00, Media3 1.11.1, OkHttp 5.5.0, LiteRT-LM 0.17.1, ML Kit GenAI Prompt 1.0.0-beta4, WorkManager 2.12.0, Navigation Compose 2.10.2.
