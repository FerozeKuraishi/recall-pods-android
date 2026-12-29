---
type: test-spec
title: "Recall Pods — Test Spec"
description: "What is tested for each requirement, what was checked by hand, and what isn't covered."
resource: "../app/src/test/java/app/recall/pods/"
tags:
  - test-spec
aidlc:
  module_code: "POD"
  phase: "test"
  status: "active"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-24T18:01:00Z"
sources:
  - resource: "./product-spec.okf.md"
    description: "Requirements"
  - resource: "./solution-design.okf.md"
    description: "Architecture"
  - resource: "./evidence-map.okf.md"
    description: "Code, test and commit evidence"
  - resource: "./build-plan.okf.md"
    description: "Work units"
---

# Recall Pods — Test Spec

**Result at `9fc78b0`:** 234 unit tests in 24 classes passed on 2026-12-24, and debug lint and the debug build
succeeded. The [red checks](./tdd-plan.okf.md#red-checks) led to one more test and [`POD-WU-15`](./build-plan.okf.md#wu-15) added four. [`POD-WU-13`](./build-plan.okf.md#wu-13) added two, so there are now 241 in 26 classes. All are JVM tests. Some use local fake servers. There are no instrumentation or Compose UI tests.

```mermaid
flowchart TB
    unit["JVM unit tests<br/>241, every change"] --> build["Lint and debug build<br/>every change"]
    build --> emu["Emulator checks with made-up feeds<br/>by hand or driven by a local model"]
    emu --> phone["Real phone<br/>few checks so far"]
```

## 1. Coverage by requirement

| ID | Requirement | Test classes | Covered | Not covered by unit tests |
| :--- | :--- | :--- | :--- | :--- |
| <a id="tc-01"></a>`POD-TC-01` | [`POD-REQ-01`](./product-spec.okf.md#req-01) Follow and keep the latest | `RetentionTest`, `FeedParserTest` | Newest N, all episodes, equal dates, played and removed episodes, feed formats | `AC-01.3` (moved audio link): emulator only, #4 |
| <a id="tc-02"></a>`POD-TC-02` | [`POD-REQ-02`](./product-spec.okf.md#req-02) Cleanup protects what matters | `RetentionTest`, `UxHelpersTest` | Waiting time, protected episodes, unticked files stay | The loaded-episode rule in `MemorySaver` and `Store` |
| <a id="tc-03"></a>`POD-TC-03` | [`POD-REQ-03`](./product-spec.okf.md#req-03) Playback and resume | `UxHelpersTest`, `KaiFindingsTest`, `PlayerControlsLayoutTest` | Resume point, audio longer than the feed says, only this app loads audio, player control spacing and timestamp labels | Background playback: emulator only, #3; visual tap-through on device |
| <a id="tc-04"></a>`POD-TC-04` | [`POD-REQ-04`](./product-spec.okf.md#req-04) Summaries keep the saved one | `AiUtilsTest`, `PromptBudgetTest` | Blank or unfinished answers aren't saved, every window and merge fits | Database write after a failure: emulator only, #3 |
| <a id="tc-05"></a>`POD-TC-05` | [`POD-REQ-05`](./product-spec.okf.md#req-05) Ask with sources | `TranscriptsTest`, `FollowUpTest`, `PromptBudgetTest`, `EpisodeIdentityTest` | Ranking, large libraries, citation numbers, response limits, answers from a removed show | Whether answers are correct |
| <a id="tc-06"></a>`POD-TC-06` | [`POD-REQ-06`](./product-spec.okf.md#req-06) Choice of AI | `DeviceProfilerTest`, `DefaultModelTest`, `ModelActionsTest`, `SystemModelWaitTest` | Device tiers, starting model, every button state, no silent switch | The screens themselves |
| <a id="tc-07"></a>`POD-TC-07` | [`POD-REQ-07`](./product-spec.okf.md#req-07) Checked model downloads | `AiUtilsTest`, `ModelJobsTest`, `GraniteCatalogTest` | Pinned links, wrong and truncated files, markers, one job at a time | A real Granite download (`POD-WU-12`) |
| <a id="tc-08"></a>`POD-TC-08` | [`POD-REQ-08`](./product-spec.okf.md#req-08) Download network setting | `DownloadAndLogsTest`, `DownloadGateTest` | Every row of the network table, checks during a transfer, data plan prompt | Real mobile data |
| <a id="tc-09"></a>`POD-TC-09` | [`POD-REQ-09`](./product-spec.okf.md#req-09) Keys and text stay with the chosen server | `ServerPolicyTest` | Address rules, key for server A never reaches B, no redirects, job stops on change | A live HTTPS server |
| <a id="tc-10"></a>`POD-TC-10` | [`POD-REQ-10`](./product-spec.okf.md#req-10) Private, reviewed logs | `DownloadAndLogsTest`, `ErrorEventsTest`, `LogReviewTest`, `RecoveryTest`, `PrivacyPolicyTest` | No free text or marker words in entries, size limits, unchanged preview, exit types | No email app, unavailable clipboard |
| <a id="tc-11"></a>`POD-TC-11` | [`POD-REQ-11`](./product-spec.okf.md#req-11) Report an AI response | `ReportSendTest`, `UxHelpersTest` | Six fields, only 2xx counts, no redirects, same id on retry | Sending a real report email from a phone |
| <a id="tc-12"></a>`POD-TC-12` | [`POD-ADR-004`](./decisions/adr-004-ids-never-reused.okf.md) Ids | `EpisodeIdentityTest` | Freed ids aren't given out again, stale sources don't play | Database migrations |
| <a id="tc-13"></a>`POD-TC-13` | [`POD-ADR-002`](./decisions/adr-002-crash-guard.okf.md) Crash guard | `CrashGuardTest`, `ModelOpenTest` | Crash, normal close, app update, replaced file | A real driver crash on a phone |
| <a id="tc-14"></a>`POD-TC-14` | [`POD-ADR-009`](./decisions/adr-009-one-way-packages.okf.md) One-way packages | `ArchitectureTest` | Every import between packages, a rule for each package, no loops in the rules | Reflection |
| <a id="tc-15"></a>`POD-TC-15` | [`POD-REQ-12`](./product-spec.okf.md#req-12) Easy show removal | `ShowRemovalTest` | Card menu actions and playback-loaded guard | Compose tap-through on device |
| <a id="tc-16"></a>`POD-TC-16` | [`POD-REQ-13`](./product-spec.okf.md#req-13) Pick specific episodes | `EpisodePickerTest` | Selectable ids, `+3/+5 more`, title filter, manual download planning, retention protection | Compose tap-through and live batch download on device |

Acceptance criteria and the test-first plan are in [tdd-plan.okf.md](./tdd-plan.okf.md).

## 2. Checked by hand

| Check | Where | Record |
| :--- | :--- | :--- |
| Follow, play, Ask, summary, cleanup, large text | API 36 emulator, made-up feed and model server | #1, #3 |
| Upgrade keeps the library and settings | Emulator | #3 |
| Wi-Fi loss and tightened setting during an episode download | Emulator, slowed local server | #9 |
| Crash banner after a Java and a native crash | Emulator | #10 |
| Marker words absent from logs, Logcat and job data | Emulator | #8, #11 |
| Full Gemma 4 E2B download, resumed and checked | Emulator | #1 |
| Gemini Nano set up and answering a question | Pixel 11 Pro | #5 |
| Easy show removal (`⋮` menu, `Remove show`, playback guard) and **Pick episodes** (filter, download, auto-protect) | API 36 emulator, signed R8 `7 (0.1.5)` APK, made-up feed | `POD-WU-25`, `POD-WU-26` |
| Spacious playback controls (`EpisodeDetail` slider + centered `56×56 dp` skip / `60.2×60.2 dp` play, `28.2 dp` gaps; wide `MiniPlayer` spacing) | `RecallPods_API36` emulator (debug light/dark + signed R8 `8 / 0.1.6` APK) and Pixel 11 Pro (`app.recall.pods.debug`), made-up feed | `POD-WU-32` |

A local model drove many of the emulator checks. It sometimes reported a pass that was wrong, so its results
were compared with logs and screenshots.

## 3. Gaps

- Compose screens, the database and `Sync` have no automated tests.
- Answer quality hasn't been measured for any model.
- API 31 hasn't been tested.
- The full release checks haven't been run for 0.1.3 (`POD-WU-14`).
