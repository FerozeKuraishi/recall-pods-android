---
type: tdd-plan
title: "Recall Pods — TDD Build Plan"
description: "The test that defines each feature, proof that it can fail, the order tests and code were really written in, and the test-first plan for new work."
resource: "../app/src/test/java/app/recall/pods/"
tags:
  - tdd
  - test-plan
aidlc:
  module_code: "POD"
  phase: "test"
  status: "active"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-24T18:01:00Z"
sources:
  - resource: "./product-spec.okf.md"
    description: "Acceptance criteria"
  - resource: "./build-plan.okf.md"
    description: "Work units"
  - resource: "./test-spec.okf.md"
    description: "Coverage and gaps"
  - resource: "./briefs/README.md"
    description: "Briefs and reviews"
---

# Recall Pods — TDD Build Plan

**In short:** features up to 0.1.3 weren't built test-first. Many tickets had written pass conditions, and tests came with or after the code.
The [red checks](#red-checks) show that their tests catch a broken rule, and found one that they missed. Work from
[`POD-WU-15`](./build-plan.okf.md#wu-15) on is test-first, with the failing test in its own commit.

## 1. The cycle

```mermaid
flowchart LR
    AC["Acceptance criterion"] --> Red["Red<br/>write a test, see it fail,<br/>commit it"]
    Red --> Green["Green<br/>smallest code that passes,<br/>commit it"]
    Green --> Refactor["Refactor<br/>tidy up, tests stay green"]
    Refactor --> More{"More criteria?"}
    More -- "yes" --> AC
    More -- "no" --> Done["Lint, build, device check, PR"]
    style Red fill:#ffe3e3,stroke:#c92a2a,color:#4a1010
    style Green fill:#d3f9d8,stroke:#2b8a3e,color:#12351f
    style Refactor fill:#d0ebff,stroke:#1971c2,color:#0b2e4a
```

1. Take one acceptance criterion from the [product spec](./product-spec.okf.md#4-requirements) and name the test after what the listener gets.
2. Run it and check that it fails for the expected reason. Commit the test with that output in the message.
3. Write only enough code to pass, then run the full suite. Commit.
4. Tidy up in a separate commit if needed.

With a local model, the test and the code are two briefs. The model writing the code may not edit the test.

## 2. How each feature is tested

Each rule sits in a function without Android types, so a JVM test can state it directly.

| Requirement | Pass condition | Rule under test | Main test |
| :--- | :--- | :--- | :--- |
| `POD-REQ-01` Latest episodes | [`AC-01.1`](./product-spec.okf.md#ac-01-1) | `Retention.plan` | `downloadsNewestUnplayedOnly` |
| `POD-REQ-02` Cleanup | [`AC-02.2`](./product-spec.okf.md#ac-02-2) | `Retention.plan` | `keptEpisodesAreNeverDeleted` |
| `POD-REQ-03` Resume | [`AC-03.2`](./product-spec.okf.md#ac-03-2), [`AC-03.4`](./product-spec.okf.md#ac-03-4) | `positionToSave`, `PlayerControlsLayout` | `audio longer than the feed says keeps its place`, `PlayerControlsLayoutTest` |
| `POD-REQ-04` Summaries | [`AC-04.2`](./product-spec.okf.md#ac-04-2) | `Summarizer.summaryToSave` | `onlyNonBlankSummariesAreSaved` |
| `POD-REQ-05` Ask | [`AC-05.1`](./product-spec.okf.md#ac-05-1) | `Ask.planPrompt`, `Ask.buildPrompt` | `ask_buildPromptFitsAndCitationsCorrect` |
| `POD-REQ-06` Choice of AI | [`AC-06.2`](./product-spec.okf.md#ac-06-2) | `switchAfterDownload` | `a working model is never replaced after a download` |
| `POD-REQ-07` Model downloads | [`AC-07.2`](./product-spec.okf.md#ac-07-2) | `Net.download` with a local server | `downloadKeepsOnlyAFileThatMatchesItsChecksum` |
| `POD-REQ-08` Network setting | [`AC-08.1`](./product-spec.okf.md#ac-08-1) | `DownloadPolicy.decide` | `decide - cellular even unmetered waits when wifi only on` |
| `POD-REQ-09` Server keys | [`AC-09.1`](./product-spec.okf.md#ac-09-1) | `ServerPolicy.target` with two local servers | `aKeyForServerANeverReachesServerB` |
| `POD-REQ-10` Private logs | [`AC-10.1`](./product-spec.okf.md#ac-10-1) | `AppLogs.formatEvent` | `a log line never holds free text` |
| `POD-REQ-11` Reports | [`AC-11.2`](./product-spec.okf.md#ac-11-2) | `AiReports.send` with a local server | `onlyA2xxCountsAsDelivered` |
| `POD-REQ-12` Easy show removal | [`AC-12.1`](./product-spec.okf.md#ac-12-1), [`AC-12.2`](./product-spec.okf.md#ac-12-2) | `ShowRemoval.menuActions`, `blocker`, `blockerForShow` | `ShowRemovalTest` |
| `POD-REQ-13` Pick specific episodes | [`AC-13.1`](./product-spec.okf.md#ac-13-1), [`AC-13.2`](./product-spec.okf.md#ac-13-2) | `EpisodePicker`, `Retention.plan` | `EpisodePickerTest` |

Screens, the database and background playback have no such tests yet. See the [gaps](./test-spec.okf.md#3-gaps).

## <a id="red-checks"></a>3. Red checks: can these tests fail?

A test written with or after its code may never have been seen failing. On 2026-12-24,
[`scripts/red_checks.py`](../scripts/red_checks.py) broke one rule at a time in a separate copy of `9fc78b0`, ran every test
and restored the rule.

**Tests caught 12 of 13 breaks at first.** Nothing noticed when free text could reach the log (`POD-REQ-10`). The code was right, but
the tests checked only the helper `safeCode`, not that `formatEvent` calls it. The new test
`a log line never holds free text` closes that gap, and it failed when the check ran again.

| Requirement | Rule broken on purpose | Failed | Tests that noticed |
| :--- | :--- | ---: | :--- |
| `POD-REQ-01` | Download played episodes too | 2 | `RetentionTest.allEpisodesDoesNotRedownloadPlayedRemovedOrExistingAudio`<br/>`RetentionTest.downloadsNewestUnplayedOnly` |
| `POD-REQ-02` | Clean up protected episodes | 2 | `RetentionTest.allEpisodesHasNoLatestCutoffButStillHonorsCleanupAndProtection`<br/>`RetentionTest.keptEpisodesAreNeverDeleted` |
| `POD-REQ-03` | Resume a finished episode at its end | 1 | `UxHelpersTest.audio longer than the feed says keeps its place` |
| `POD-REQ-04` | Save an empty summary | 1 | `AiUtilsTest.onlyNonBlankSummariesAreSaved` |
| `POD-REQ-05` | Number excerpts from 2 | 1 | `PromptBudgetTest.ask_buildPromptFitsAndCitationsCorrect` |
| `POD-REQ-06` | Switch away from a working model | 1 | `ModelActionsTest.a working model is never replaced after a download` |
| `POD-REQ-07` | Accept a file with the wrong checksum | 2 | `AiUtilsTest.aWrongHashIsReportedAndCheckingIsAnnounced`<br/>`AiUtilsTest.downloadKeepsOnlyAFileThatMatchesItsChecksum` |
| `POD-REQ-08` | Treat mobile data as Wi-Fi | 3 | `DownloadAndLogsTest.decide - cellular even unmetered waits when wifi only on`<br/>`DownloadAndLogsTest.decide - vpn over cellular or wifi plus cellular waits`<br/>`DownloadGateTest.usesDataPlan detects cellular with wifiOnly false` |
| `POD-REQ-09` | Send a key to another server | 2 | `ServerPolicyTest.aKeyForServerANeverReachesServerB`<br/>`ServerPolicyTest.aKeyOnlyGoesToTheOriginItWasEnteredFor` |
| `POD-REQ-10` | Write free text to the log | 0 | None, on the first run |
| `POD-REQ-10` | The same, after adding a test | 1 | `DownloadAndLogsTest.a log line never holds free text` |
| `POD-REQ-11` | Count any answer as delivered | 2 | `ReportSendTest.aRedirectIsNotFollowedAndItsTargetGetsNothing`<br/>`ReportSendTest.onlyA2xxCountsAsDelivered` |
| `POD-ADR-002` | Forget which start crashed | 3 | `CrashGuardTest.aScreenAskingDuringGpuStartDoesNotDemoteIt`<br/>`CrashGuardTest.demotesAcceleratorAfterNativeCrash`<br/>`ModelOpenTest.aCrashWhileOpeningOnCpuMarksThatFileUntilItIsReplaced` |
| `POD-ADR-004` | Reuse a deleted episode's id | 1 | `EpisodeIdentityTest.idsFreedByAnUnsubscribeAreNeverHandedOutAgain` |

This covers one rule per requirement, not every line.

## 4. The order tests and code were really written in

| Work | Pass condition | Tests and code | Seen failing first? |
| :--- | :--- | :--- | :--- |
| Prototype, `237e881` | None written | Same commit | Not recorded |
| UX tickets, `a3dd558` | Before the code, in [UX_PLAN.md](./history/UX_PLAN.md) | Same commit | Not recorded |
| R1–R4, #3 | Not recorded | Each fix and its tests in one commit | Bugs were reproduced on the old build "where possible". No failing test run was recorded |
| Follow-ups, #4 | Not recorded | Same commit | The 14.6 s freeze was measured before the fix |
| Gemini Nano and model files, #5–#7 | Not recorded | Same commit | #5 was seen on a Pixel 11 Pro. No failing test run was recorded |
| L1–L4, N1–N4 | Before the code, in [RELEASE_PLAN.md](./history/RELEASE_PLAN.md) | The model wrote both in the same answer. The L1 ticket asked for tests first | No |
| G1, G2 | Same | Tests asked for together with the code, then rewritten in later rounds | No |
| G4 | Same | Tests in a separate round, after the code | No |
| [`POD-WU-15`](./build-plan.okf.md#wu-15) | Before the code, in the [first](./briefs/A1/brief-test.md) and [second](./briefs/A1/brief.md) briefs | [Failing test](../app/src/test/java/app/recall/pods/ArchitectureTest.kt) in `2a24b64`, code in `359952b` | Yes. It listed four wrong imports, now fixed |
| [`POD-WU-13`](./build-plan.okf.md#wu-13) | Before the code, in this plan | [Failing tests](../app/src/test/java/app/recall/pods/PrivacyPolicyTest.kt) in `0342403`, policy in `12709df` | Yes. Both failed on the old wording |
| [`POD-WU-25`](./build-plan.okf.md#wu-25) | Before the code, in [U1 brief](./briefs/U1/brief-test.md) | [Failing test](../app/src/test/java/app/recall/pods/ShowRemovalTest.kt) in `05c129c`, code in `cdf1a39` | Yes. Failed on missing `ShowRemoval` types |
| [`POD-WU-26`](./build-plan.okf.md#wu-26) | Before the code, in [U2 brief](./briefs/U2/brief-test.md) | [Failing test](../app/src/test/java/app/recall/pods/EpisodePickerTest.kt) in `5f82ed4`, code in `a085bd3` | Yes. Failed on missing `EpisodePicker` types |
| [`POD-WU-32`](./build-plan.okf.md#wu-32) | Before the code, in [U3 brief](./briefs/U3/brief-test.md) | [Failing test](../app/src/test/java/app/recall/pods/PlayerControlsLayoutTest.kt) in `d77aa5f`, code in `e917613` | Yes. Failed on missing `PlayerControlsLayout` |

The order for L, N and G tickets comes from the saved model answers, which aren't in git.

## 5. Test-first plan for open work

| Unit | First failing test | Smallest change that passes | Then |
| :--- | :--- | :--- | :--- |
| [`POD-WU-11`](./build-plan.okf.md#wu-11) Granite 1B | `the 1B row offers Download then Use`, replacing `the 1B row stays import-only` | Update the runtime and add the pinned link, size and checksum | A real phone opens the file. A unit test can't show that |
| [`POD-TD-03`](./tech-debt.okf.md#td-03) Database | An upgrade from schema version 3 keeps every id and position | Add the first instrumentation tests; fix what they find | Run them in CI |

[`POD-WU-12`](./build-plan.okf.md#wu-12) and [`POD-WU-14`](./build-plan.okf.md#wu-14) are checks on real files and builds. Any bug they find starts
with a test that reproduces it.
