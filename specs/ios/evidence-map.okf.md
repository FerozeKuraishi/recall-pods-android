---
type: evidence-map
title: "Recall Pods for iOS — Parity and evidence"
description: "Trace each Android requirement to a proposed iOS behavior, test and owner."
resource: "./index.md"
tags:
  - ios
  - evidence-map
aidlc:
  module_code: "IOS"
  phase: "test"
  status: "proposed"
generated:
  by: "agent/codex"
  at: "2026-12-26T15:11:16Z"
sources:
  - resource: "../evidence-map.okf.md"
    description: "Android history"
  - resource: "../test-spec.okf.md"
    description: "Android tests"
  - resource: "./build-plan.okf.md"
    description: "Proposed work"
  - resource: "./test-spec.okf.md"
    description: "Proposed evidence"
---

# Parity and evidence

**Planning baseline** — Android 0.1.3, version code 5, commit `c8c1f57`. The Android release remains independent.
The [Android evidence](../evidence-map.okf.md) describes its own historical revisions. No Android result counts as an iPhone pass.

## Requirement map

Each Android link leads to the original criteria. The matching [Android test catalog](../test-spec.okf.md#1-coverage-by-requirement)
lists unit coverage and gaps. The iOS links describe intended results. **Every target case is pending.**

| Android | iOS | Proposed parity or difference | Units | Evidence to collect |
| --- | --- | --- | --- | --- |
| [POD-01](../product-spec.okf.md#req-01) | [IOS-01](./product-spec.okf.md#req-01) | Match newest N, all and moved enclosures. Direct RSS first, replaceable directory later. Omit page and query rewriting at beta | 04–06, 08 | [TC-01](./test-spec.okf.md#tc-01) |
| [POD-02](../product-spec.okf.md#req-02) | [IOS-02](./product-spec.okf.md#req-02) | Match protection and stale preview rules, add interrupted mutation recovery. Automatic cleanup starts off | 04–07 | [TC-02](./test-spec.okf.md#tc-02) |
| [POD-03](../product-spec.okf.md#req-03) | [IOS-03](./product-spec.okf.md#req-03) | Match resume and controller authority with native Now Playing | 07 | [TC-03](./test-spec.okf.md#tc-03) |
| [POD-04](../product-spec.okf.md#req-04) | [IOS-04](./product-spec.okf.md#req-04) | Match six windows and atomic save. Generation requires a configured backend | 08–09 | [TC-04](./test-spec.okf.md#tc-04) |
| [POD-05](../product-spec.okf.md#req-05) | [IOS-05](./product-spec.okf.md#req-05) | Match citations, no-hit and unfollow. Expose local results with AI off | 08–09 | [TC-05](./test-spec.okf.md#tc-05) |
| [POD-06](../product-spec.okf.md#req-06) | [IOS-06](./product-spec.okf.md#req-06) | Replace the Nano default with explicit opt-in. Preserve the active choice | 09, 12 | [TC-06](./test-spec.okf.md#tc-06) |
| [POD-07](../product-spec.okf.md#req-07) | [IOS-07](./product-spec.okf.md#req-07) | No initial weight catalog. Require equivalent verification and safe startup if enabled | 09, 12 | [TC-07](./test-spec.okf.md#tc-07) |
| [POD-08](../product-spec.okf.md#req-08) | [IOS-08](./product-spec.okf.md#req-08) | Wi-Fi and path-cost approximation. Pause transfers outside active use. OS controls refresh timing | 06, 12 | [TC-08](./test-spec.okf.md#tc-08) |
| [POD-09](../product-spec.okf.md#req-09) | [IOS-09](./product-spec.okf.md#req-09) | Match origin and session isolation. HTTPS only, including local servers | 09 | [TC-09](./test-spec.okf.md#tc-09) |
| [POD-10](../product-spec.okf.md#req-10) | [IOS-10](./product-spec.okf.md#req-10) | Event codes and exact preview. Use iOS sharing facilities | 05, 09 | [TC-10](./test-spec.okf.md#tc-10) |
| [POD-11](../product-spec.okf.md#req-11) | [IOS-11](./product-spec.okf.md#req-11) | Match six fields. Draft first, optional HTTPS submission with stable retries | 09 | [TC-11](./test-spec.okf.md#tc-11) |
| Additional proposal | [IOS-12](./product-spec.okf.md#req-12) | Portable library snapshot and iPhone accessibility | 10–11 | [TC-12](./test-spec.okf.md#tc-12) |
| [POD-ADR-009](../decisions/adr-009-one-way-packages.okf.md) | [IOS-ADR-001](./decisions/adr-001-shared-rules.okf.md) and [005](./decisions/adr-005-build-workers.okf.md) | One source owner, tested framework exit and bounded model writes | 02–04 | [TC-13](./test-spec.okf.md#tc-13) |

## Planning observations · 26 December 2026

- [Gradle setup](../../settings.gradle.kts) has one Android target. The [existing CI](../../.github/workflows/ci.yml) runs OKF and Android checks on Linux. No Mac job is present.
- Android debug checks on Windows with JDK 17 and SDK 37 succeeded. A separate offline `:app:testDebugUnitTest --rerun` executed 243 tests across 27 suites with zero failures, errors or skips. Debug lint reported 0 errors, 51 warnings and 7 hints. Gradle warned about deprecated features. Inspect before changing the toolchain.
- [Android storage](../../app/src/main/java/app/recall/pods/data/Store.kt) also implements newest-N selection in SQL. [Sync](../../app/src/main/java/app/recall/pods/data/Sync.kt) checks permission before transcript indexing and uses `Net.getString`. Avoid assuming the audio byte-progress gate automatically covers transcripts. Test both paths explicitly.
- [The runner](../../scripts/qwen/run_ticket.py) and [prior briefs](../briefs/README.md) differ on the default model. Both [Kotlin and Swift brief pairs](../briefs/README.md#proposed-ios-tickets) are drafts for future execution.
- No iOS implementation, KMP build, Mac, simulator, physical-device, Qwen inference, external service, real weight, signing or distribution checks were performed in this documentation task.

## <a id="record"></a>Handoff format

Append one entry per ticket after independent verification. Include the actual commit and sanitized result for each check.
Never include raw conversations, user data, signing material or screenshots of real libraries.

| Ticket and state | AC, ADR and case | Base, plan, red and green commits | Worker and reviewer | Host and checks | Gaps and next action |
| --- | --- | --- | --- | --- | --- |
| IOS-02 runner done, sandbox open | ADR-005, TC-13 | Plan `72aa902`, red `ee4d987`, green `bbabf4c` | Claude Opus 5.6 wrote it. No second reviewer | Windows, Python 3.11: 9 tests pass | No write-restricted sandbox |
| IOS-04C code done | AC-01.2, AC-02.1, ADR-006, ADR-007, cases R1–R12 | Plan `72aa902`, Android test `951d736`, red `6987dc3`, green `0037077` | `qwen4:35b-a3b` (`2590105c1e3f`) drafted both tests and the rule, two rounds each for the Android test and the rule. Claude Opus 5.6 reviewed, changed one word and wrote the cases and limit tests | Swift 6.4.4 on Linux and a hosted `macos-26` runner: 3 tests pass ([CI run](https://github.com/FerozeKuraishi/recall-pods-android/actions/runs/51984673121)). Windows: 244 Android tests, lint and debug build pass. Removing loaded-item protection makes both contract tests fail | Not run on an iPhone. The SQL inbox cutoff isn't compared yet. Next: IOS-WU-03 |
| IOS-03A done | ADR-006, ADR-007 | Plan `230efa1`, project red `eb4714c`, project `ee8db95`, app red `ca24de8`, green `24d3636` | `qwen4:35b-a3b` (`2590105c1e3f`) drafted the tests in one round and the app in two. Claude Opus 5.6 wrote the project file and CI, reviewed the drafts and applied the last edit by hand because its end marker was misspelled | iPhone 17 Simulator, iOS 26.2, Xcode 26.3: 6 tests pass and five screenshots reviewed. Unsigned device build passes with Xcode 26.6 ([CI run](https://github.com/FerozeKuraishi/recall-pods-android/actions/runs/51991249110)) | No physical iPhone, iOS 17, dark mode, large text or VoiceOver check. No app icon. Next: IOS-WU-05 |
| IOS-02 marker check | ADR-005 | Red `25d6a49`, green `d0c20d7` | Claude Opus 5.6 | 10 runner tests pass | A misspelled end marker had been written into a source file. Such answers are now refused |
| IOS-05 A–E done | AC-01.1, AC-01.2, AC-10.1, ADR-003, ADR-008, feeds F1–F13 | Plan `0eb2dc5`. The commits name their ticket and red or green step | `qwen4:35b-a3b` (`2590105c1e3f`) drafted the feed tests and parser in one round, the model and screens in two. Claude Opus 5.6 wrote the store, downloader, project and CI, reviewed the drafts and fixed small gaps | Swift 6.4.4 on Linux and a hosted Mac: 35 library tests pass. iPhone 17 Simulator, iOS 26.2: 9 app tests pass and ten screenshots reviewed ([CI run](https://github.com/FerozeKuraishi/recall-pods-android/actions/runs/52037752837)). Two layout fixes followed that run. Sample data is absent from the release build | No real feed, physical iPhone, iOS 17, dark mode, large text or VoiceOver check. A real http redirect is only tested with a stub on the Mac. Backup exclusion and file protection are set but unverified. The Android upgrade fixture is open. Next: IOS-WU-06 |
| IOS-06 A–C code done | AC-01.2, AC-08.1, AC-08.2, ADR-009, parts of TC-08 | Plan `f21e584`. Red `0633bd3`, `6763682`, `06a9033`. Green `edb8b28`, `5e7b5bc`, `cc5190f` | `qwen4:35b-a3b` (`2590105c1e3f`) drafted the 06A tests and rule in one round each. Claude Opus 5.6 fixed a compile error and a missed backwards clock, and wrote 06B and 06C. No second reviewer | Swift 6.4.4 on Linux: 11 rule tests and 58 library tests pass, with made-up servers only | Not connected to the app. No real network change, phone or real redirect. 06D and 06E are open |
| IOS-06D code done | AC-01.2, AC-08.2, ADR-009, parts of TC-08 | Plan `25b70a8`, red `62e3827`, green `ecc3b34` | `qwen4:35b-a3b` (`2590105c1e3f`) drafted the queue tests and the queue in one round each. Claude Opus 5.6 corrected the tests' store calls, added two tests, wrote the store changes and fixed four gaps in the queue. No second reviewer | Swift 6.4.4 on Linux: 73 library tests pass. The unfixed draft fails 3 of them | Not connected to the app. The first Mac run of 06C failed because Apple's URLSession joined the fake server's pieces. The test was fixed in `2ad995a`. Next: 06E |
| IOS-06E code done | AC-01.2, AC-08.1–3, ADR-009, parts of TC-08 | Plan `82a5aaa`, red `82268c8`, green in the commits named IOS-06E up to `e1173f5` | `qwen4:35b-a3b` (`2590105c1e3f`) drafted the status wording, screens and app tests in one round each. Claude Opus 5.6 fixed two compile errors, a wrong HTTP code and an optional queue, and wrote removal, progress, the monitor and pausing. No second reviewer | Swift 6.4.4 on Linux: 87 library tests pass. iPhone 17 Simulator: all app tests pass and eight screenshots reviewed. Mac and unsigned device builds pass ([CI run](https://github.com/FerozeKuraishi/recall-pods-android/actions/runs/52105042098)). The status line's spacing was fixed after that run | Sample downloads use no network. The real path monitor, pausing on leaving the app, force-quit, a real podcast server, a physical iPhone, iOS 17, dark mode, large text and VoiceOver are untested. Next: those phone checks, and IOS-WU-07 |
| IOS-07 A–D code done | AC-03.1–2 and part of AC-02.2, ADR-010, case P1, parts of TC-02 and TC-03 | Plan and red `940a91b`. The commits name their ticket and red or green step | `qwen4:35b-a3b` (`2590105c1e3f`) drafted the playback rules, their tests and the player screens in one round each. The rules were used unchanged. Claude Opus 5.6 corrected the screens and wrote the store changes, player, AVPlayer adapter and lock screen. No second reviewer | Swift 6.4.4 on Linux: 15 rule and 102 library tests pass with a fake engine. iPhone 17 Simulator: a generated silent WAV file plays, seeks, is protected and starts again at its place after a relaunch. Mac and unsigned device builds pass, and the built app declares background audio ([CI run](https://github.com/FerozeKuraishi/recall-pods-android/actions/runs/52113287684)). A gap above the tab bar was added after that run | Sound, MP3 and AAC files, the lock screen, calls, headphones, Bluetooth, streaming, a physical iPhone and iOS 17 are untested. |
| IOS-07 E code done | AC-02.1 and part of AC-02.2, ADR-011, cleanup parts of TC-02 | Plan `c164989`, red `56da6d7` (store) and `97ce1a0` (app), green `296f14f` | `qwen4:35b-a3b` (`2590105c1e3f`) drafted the cleanup screens in one round. Claude Opus 5.6 corrected them (the review now uses a fixed list, so files that weren't shown can't be approved) and wrote the rules, removal and tests. No second reviewer | Swift 6.4.4 on Linux: 114 library tests pass. iPhone 17 Simulator: a protected episode is left out of the review, only the approved download is removed, and automatic cleanup asks before it turns on ([CI run](https://github.com/FerozeKuraishi/recall-pods-android/actions/runs/52125342420), second attempt; the first was cancelled because no hosted Mac was free). An earlier run failed because the app test looked for the button by part of its label | Automatic cleanup when the app opens passes only in the Linux tests, not in the app. A physical iPhone, iOS 17, dark mode, large text and VoiceOver are untested |
| IOS-08 A–D code done | AC-05.1 with AI off, part of AC-05.2, ADR-012, case S1, parts of TC-05 and TC-08 | Plan `88e6c0f`, red `87e39d3`, `ec9c310` and `071979e`, green `2e89f84` and `e618179` | `qwen4:35b-a3b` (`2590105c1e3f`) drafted the transcript reader, ranking and search screen in one round each. Claude Opus 5.6 corrected them (accented text got the wrong length, an emoji could cause an endless loop, other digits caused a crash) and wrote the store, transcript download, app connection and tests. No second reviewer | Android and Swift pass the same 11 transcript and 13 ranking cases. Swift 6.4.4 on Linux: 142 library and 15 rule tests pass. iPhone 17 Simulator: a transcript passage is found and plays from 0:12, and a word that isn't there says so ([CI run](https://github.com/FerozeKuraishi/recall-pods-android/actions/runs/52164528093), second attempt). The Mac tests and unsigned device build got no hosted Mac in either attempt. See the checks on the pull request | A physical iPhone, real podcast servers, 50,000 pieces, JSON and HTML transcripts, iOS 17, dark mode, large text and VoiceOver are untested. Android can still cut an emoji in half between two pieces. |
| IOS-06 download queue fix | AC-08.2, ADR-009 | Red "an interrupted download is found while another one runs", then the fix in the next commit | Claude Opus 5.6. No second reviewer | A hosted Mac timed out once in `testReturningWhileTheAppIsStillLeavingContinues` ([CI run](https://github.com/FerozeKuraishi/recall-pods-android/actions/runs/52174848129)). Leaving and returning at the wrong moment left an episode marked as downloading with nothing working on it. A temporary stress test on Linux failed 7 of 1,200 times before the fix and 0 of 1,200 after | The guards in the app for returning before leaving is finished compile, but have no test |
| IOS-08 E code done | AC-01.3, ADR-013, IOS-EP-04, directory part of TC-01 | Plan `f35dd56`. The commits name their ticket and red or green step | `qwen4:35b-a3b` (`2590105c1e3f`) drafted the directory and the Add screen in one round each. The screen was used unchanged. Claude Opus 5.6 corrected the directory (a search never finished, full Apple links weren't recognized) and wrote the tests and app connection. No second reviewer | Swift 6.4.4 on Linux: 150 library and 15 rule tests pass. iPhone 17 Simulator with a made-up directory: a show is found and followed, a link is refused and no match is explained. Mac tests, including the refused redirect, and the unsigned device build pass ([CI run](https://github.com/FerozeKuraishi/recall-pods-android/actions/runs/52186376436), second attempt; the first got no hosted Mac) | A real search, a physical iPhone, iOS 17, dark mode, large text and VoiceOver are untested |
| IOS-09 A–D code done | AC-05.1, AC-06.1, AC-09.1–2, ADR-014, parts of TC-05, TC-06 and TC-09 | Plan `8c4cab7`, red `e655a7a` (rules) and `41ff4c9` (app), green `09e8619` and `37b3985` | `qwen4:35b-a3b` (`2590105c1e3f`) drafted the prompts and reply cleaning in one round (`909e634`). Claude Opus 5.6 corrected the cleaning and wrote the server requests, connection, answers, screens and tests. No second reviewer | All five checks pass: Android and Swift with the same cases, Swift on Linux and a hosted Mac, iPhone 17 Simulator and the unsigned device build ([CI run](https://github.com/FerozeKuraishi/recall-pods-android/actions/runs/52214239464)). In Simulator a made-up server is connected, answers, is stopped and is turned off after a restart | `09e8619` changed `AnswerServerTests.swift` together with the code, and `9471999` updated the project check after it. A real server, a physical iPhone, the local network question, iOS 17, dark mode, large text and VoiceOver are untested. Next: 09E |
| IOS-01 pending | Baseline and parity | Android reference `c8c1f57` | Frontier to assign | See observations above | Reconfirm active branch, toolchains, devices and initial costs |

For Qwen work record model tag, digest, profile, brief links, repair count, who edited the final patch and exact test commands.
For Mac runs record Xcode, SDK, OS, device class, build type and result. For a gate record named build, reviewer, date and decision.
Never infer approval from elapsed time, a simulator screenshot or the worker's own report.
