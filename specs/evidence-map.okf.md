---
type: evidence-map
title: "Recall Pods — Requirement, Code, Test and Commit Evidence"
description: "Links each requirement and decision to the code, tests, commits and pull requests that show it, and lists what has no evidence yet."
resource: "../app/src/main/java/app/recall/pods/"
tags:
  - evidence
  - traceability
aidlc:
  module_code: "POD"
  phase: "test"
  status: "active"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-24T18:01:00Z"
sources:
  - resource: "./history/PLAN.md"
    description: "Architecture and phase plan"
  - resource: "./history/UX_PLAN.md"
    description: "UX tickets UX01-UX14"
  - resource: "./history/RELEASE_PLAN.md"
    description: "Release tickets L, N, G, D and V"
---

# Recall Pods — Requirement, Code, Test and Commit Evidence

Baseline: commit `9fc78b0`, version 0.1.3 (versionCode 4). Kotlin paths start at
[`app/src/main/java/app/recall/pods/`](../app/src/main/java/app/recall/pods/) and tests at
[`app/src/test/java/app/recall/pods/`](../app/src/test/java/app/recall/pods/).

## 1. How to read this

The OKF specs were written on 2026-12-24 from the code, tests and history. They are a reconstruction,
not the documents the app was first built from. The original plans and briefs are unchanged apart from
their relative links and one script path, and they carry the dates that matter:

| Document | First committed | What followed |
| :--- | :--- | :--- |
| [PLAN.md](./history/PLAN.md) | `a3dd558`, 2026-12-21 | Committed together with the work it describes, so git doesn't show it came first |
| [UX_PLAN.md](./history/UX_PLAN.md) | `466eced`, 2026-12-20 | The redesign in `a3dd558`, the next day |
| [RELEASE_PLAN.md](./history/RELEASE_PLAN.md) | `2aa67f9`, 2026-12-22 | Tickets L1–L4, N1–N4, G1, G2 and G4 on 2026-12-23 |
| [briefs/](./briefs/README.md) | Written before each ticket on 2026-12-23; added to git on 2026-12-24 | One brief per model run, plus review feedback |

The first version (`237e881`, 2026-10-06) was a working prototype with no spec.

## 2. Requirements

| ID | Requirement | Code | Tests | Commits / PR |
| :--- | :--- | :--- | :--- | :--- |
| `POD-REQ-01` | Follow shows and keep the latest episodes on the phone | `data/Sync.kt`, `policy/Retention.kt`, `feed/FeedParser.kt`, `work/RefreshWorker.kt` | `RetentionTest`, `FeedParserTest` | `237e881`, `a3dd558` |
| `POD-REQ-02` | Clean up storage without touching protected or loaded episodes | `data/MemorySaver.kt`, `policy/Retention.kt`, `policy/PlaybackFiles.kt`, `work/CleanupWorker.kt` | `RetentionTest`, `UxHelpersTest` | `a3dd558` / #1 |
| `POD-REQ-03` | Play in the background and resume in the right place | `play/PlaybackService.kt`, `play/PlaybackRules.kt`, `ui/Player.kt`, `ui/PlayerControlsLayout.kt`, `ui/Screens.kt` | `UxHelpersTest`, `KaiFindingsTest`, `PlayerControlsLayoutTest` | `2c387ae` / #2, `cf7ac78` / #3, `d77aa5f`, `e917613` (`POD-WU-30`) |
| `POD-REQ-04` | Summarize an episode without losing the saved summary | `ai/Features.kt` (`Summarizer`), `ai/PromptBudget.kt` | `AiUtilsTest`, `PromptBudgetTest` | `8ee2d36` / #3, `798e9ff` / #12 |
| `POD-REQ-05` | Answer questions from episodes on the phone, with sources | `ai/Features.kt` (`Ask`), `ai/Bm25.kt` | `TranscriptsTest`, `FollowUpTest`, `PromptBudgetTest` | `8366d61` / #4, `798e9ff` / #12 |
| `POD-REQ-06` | Let the listener choose where AI runs | `ai/LlmBackend.kt`, `ai/AiRuntime.kt`, `ai/DeviceProfiler.kt`, `ui/ModelActions.kt` | `DeviceProfilerTest`, `DefaultModelTest`, `ModelActionsTest`, `SystemModelWaitTest` | `a3dd558` / #1, `90bb56d` / #6, `26ca6d8` / #13 |
| `POD-REQ-07` | Download models that resume and are checked before use | `work/ModelDownloadWorker.kt`, `feed/Net.kt`, `ai/ModelCatalog.kt` | `AiUtilsTest`, `ModelJobsTest`, `GraniteCatalogTest` | `25bbfd3` / #10, `2803db1` / #12, `26ca6d8` / #13 |
| `POD-REQ-08` | Honor the download network setting for the whole transfer | `policy/DownloadPolicy.kt`, `policy/DownloadGate.kt` | `DownloadAndLogsTest`, `DownloadGateTest` | `030614d` / #8, `003f246` and `1d905ff` / #9 |
| `POD-REQ-09` | Send keys and episode text only to the server the listener chose | `ai/ServerPolicy.kt`, `ai/LocalHttpBackend.kt`, `ai/AiRuntime.kt` (`AiSession`) | `ServerPolicyTest` | `b08d534` / #3 |
| `POD-REQ-10` | Keep private data out of logs; share them only after review | `diag/AppLogs.kt`, `diag/ErrorText.kt`, `ui/LogReportDialog.kt` | `DownloadAndLogsTest`, `ErrorEventsTest`, `LogReviewTest`, `RecoveryTest` | `c089f4f` / #8, `df590ef` / #10, `8c9be83` and `01a5523` / #11 |
| `POD-REQ-11` | Report an AI response from inside the app | `ai/AiReport.kt`, `ui/ReportDialog.kt` | `ReportSendTest`, `UxHelpersTest` | `87f5f33` / #3 |
| `POD-REQ-12` | Remove a show easily with playback safety | `policy/ShowRemoval.kt`, `ui/Screens.kt`, `ui/AppViewModel.kt`, `MainActivity.kt` | `ShowRemovalTest` | `05c129c`, `cdf1a39` (`POD-WU-25`) |
| `POD-REQ-13` | Pick specific or more episodes after following a show | `policy/EpisodePicker.kt`, `data/Sync.kt`, `ui/SpecificEpisodesDialog.kt`, `ui/Screens.kt`, `ui/AppViewModel.kt` | `EpisodePickerTest` | `5f82ed4`, `a085bd3` (`POD-WU-26`) |

## 3. Decisions

| ID | Decision | Commit | Main evidence |
| :--- | :--- | :--- | :--- |
| `POD-ADR-001` | One `LlmBackend` interface, three runtimes | `a3dd558` | `ai/LlmBackend.kt`, PLAN.md "Provider-Agnostic Architecture" |
| `POD-ADR-002` | A saved sentinel detects native crashes while a model starts | `a3dd558`, `8366d61`, `ef8e698` | `ai/CrashGuard.kt`, `CrashGuardTest`, `ModelOpenTest` |
| `POD-ADR-003` | BM25 keyword search over pages of chunks, no embeddings | `237e881`, `8366d61` | `ai/Bm25.kt`, `FollowUpTest` |
| `POD-ADR-004` | Show and episode ids are never reused | `312ff04` | `data/Store.kt` (`id_counters`), `EpisodeIdentityTest` |
| `POD-ADR-005` | One network decision, rechecked during each transfer | `030614d`, `003f246` | `policy/DownloadPolicy.kt`, `policy/DownloadGate.kt` |
| `POD-ADR-006` | Models are pinned to a revision and checked with SHA-256 | `a3dd558`, `2803db1` | `ai/ModelCatalog.kt`, `GraniteCatalogTest` |
| `POD-ADR-007` | Each AI job stays on one backend; keys are tied to an origin | `b08d534` | `ai/AiRuntime.kt`, `ai/ServerPolicy.kt`, `ServerPolicyTest` |
| `POD-ADR-008` | Logs hold event codes, never free text | `c089f4f`, `8c9be83` | `diag/AppLogs.kt`, `DownloadAndLogsTest` |
| `POD-ADR-009` | Packages depend in one direction | `2a24b64`, `359952b` | `ArchitectureTest`, [brief A1](./briefs/A1/brief.md) |
| `POD-ADR-010` | Direct show removal from the Shows grid and show page | `05c129c`, `cdf1a39` | `policy/ShowRemoval.kt`, `ShowRemovalTest`, [brief U1](./briefs/U1/brief.md) |
| `POD-ADR-011` | Separate manual episode picker with auto-protected downloads | `5f82ed4`, `a085bd3` | `policy/EpisodePicker.kt`, `EpisodePickerTest`, [brief U2](./briefs/U2/brief-policy-sync.md) |

## 4. Who wrote what

Sources: commit trailers, pull request descriptions, the briefs, and the owner's local session records.

| Work | Written by | Checked by |
| :--- | :--- | :--- |
| Prototype, `237e881` | Claude Sonnet 5.5 with the owner | Unit tests, two real feeds |
| UX tickets, `a3dd558` | Drafted by `gpt-oss:20b` through Ollama, then heavily corrected or rewritten by Claude Opus 5.5 | `qwen4:35b-a3b` drove most emulator checks; Claude compared its results with logs and screenshots |
| R1–R5 and follow-ups, #3–#7 | Claude Opus 5.5 | `qwen4:35b-a3b` ran most emulator checks for R1–R4 |
| First download setting and log email, `17d5358` | Gemini, according to RELEASE_PLAN.md | Reviewed in RELEASE_PLAN.md; reworked by L1–L4 and N1–N4 |
| L1–L4, N1–N4, G1, G2, G4, #8–#13 | `qwen4:35b-a3b` through Ollama, from the [briefs](./briefs/README.md) | Claude Opus 5.5 reviewed every round, sent back or made fixes, built and tested |
| These specs | Drafted by `qwen4:35b-a3b` | Checked against the code and rewritten by Claude Opus 5.6 |
| `POD-WU-25`, `POD-WU-26` | `qwen4` through Basalt (`233–331 tok/s`), from [U1](./briefs/U1/brief.md) and [U2](./briefs/U2/brief-policy-sync.md) briefs | Supervised by Antigravity: `4/5` raw drafts compiled; `SpecificEpisodesDialog.kt` imports/layout and `Screens.kt` nullable `player` fixed during review |
| `POD-WU-30` | `qwen4` through Basalt (`204.7` and `339.7 tok/s`), from [U3 test](./briefs/U3/brief-test.md) and [U3 code](./briefs/U3/brief.md) briefs | Supervised by Antigravity: `2/2` raw drafts applied and compiled cleanly with zero edits |

## 5. Gaps

These have no evidence today. No spec should describe them as done.

- **Release:** the app is a draft in Play Console and production is inactive (owner's console, 2026-12-24).
- **On-device answers:** Gemini Nano set itself up and answered correctly on a Pixel 11 Pro (#5). Quality hasn't been measured for any model, and there is no recorded answer or summary from Gemma 4 or Granite on a phone.
- **G3 and G5:** Granite 1B is import-only, and no Granite file has been downloaded and run in full.
- **V1:** the full release checks haven't been recorded for 0.1.3.
- **AI reports:** the owner chose email on 2026-12-24. The app can also post to a report service, but none is set up.
- **Speech-to-text, semantic search, GGUF models, OPML:** planned in PLAN.md phases 2–5 and not built.
- **UI tests:** there are no automated Compose or instrumentation tests.
- **Test-first:** features up to 0.1.3 weren't built test-first. The [TDD plan](./tdd-plan.okf.md#4-the-order-tests-and-code-were-really-written-in) shows the real order.
