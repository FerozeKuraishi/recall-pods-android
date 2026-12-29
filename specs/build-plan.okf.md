---
type: build-plan
title: "Recall Pods — Build Plan"
description: "Work units from prototype to release, with gates and handoffs."
resource: "../app/src/main/java/app/recall/pods/"
tags:
  - build-plan
aidlc:
  module_code: "POD"
  phase: "build"
  status: "in-progress"
  active_work_unit: "POD-WU-14"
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
  - resource: "./history/RELEASE_PLAN.md"
    description: "Original ticket definitions"
---

# Recall Pods — Build Plan

Units 1 to 10 group work that was already finished when this plan was written. Units 11 to 14 come from
[RELEASE_PLAN.md](./history/RELEASE_PLAN.md). Unit 15 is the first one specified here before its code.

## 1. Order

```mermaid
flowchart LR
    U1["01 Prototype"] --> U2["02 Redesign"] --> U3["03 R1–R5"] --> U4["04 Follow-ups"]
    U4 --> U5["05 L1, N1"] --> U6["06 N2, N3"] --> U7["07 L4, N4"] --> U8["08 L2, L3"] --> U9["09 G1, G2"] --> U10["10 G4"]
    U10 --> U15["15 One-way packages"]
    U10 --> U16["16 R8 release"]
    U15 --> U17["17 iOS feasibility and reuse plan"] --> U18["18 iPhone rules"] --> U19["19 iPhone app shell"]
    U16 --> U25["25 Easy show removal"] --> U26["26 Pick specific episodes"] --> U32["32 Spacious player controls"] --> U33["33 Android Auto (post-Production)"]
    U10 --> U11["11 G3 runtime"]
    U10 --> U12["12 G5 real files"]
    U10 --> U13["13 D1 policy"] --> U14["14 V1 checks"] --> G2{"Gate 02<br/>release"}
    U15 --> G1{"Gate 01<br/>merge"}
    classDef done fill:#d3f0db,stroke:#2f7d4a,color:#12351f
    classDef open fill:#fff3cd,stroke:#a37400,color:#3d2c00
    class U1,U2,U3,U4,U5,U6,U7,U8,U9,U10,U13,U15,U16,U17,U19,U25,U26,U32 done
    class U11,U12,U14,U18,U33,G1,G2 open
```

## 2. Work units

### <a id="wu-01"></a>`POD-WU-01`: Prototype
* **Status:** `completed`
* **Depends On:** `None`
* **Evidence:** `237e881`
  * [x] Feed sync, retention, playback, Ask and one on-device model

### <a id="wu-02"></a>`POD-WU-02`: Redesign, storage cleanup and AI choices
* **Status:** `completed`
* **Depends On:** [`POD-WU-01`](#wu-01)
* **Evidence:** `a3dd558` / #1, [UX_PLAN.md](./history/UX_PLAN.md)
  * [x] UX01–UX14
  * [x] 59 unit tests passed at merge

### <a id="wu-03"></a>`POD-WU-03`: Release fixes R1–R5
* **Status:** `completed`
* **Depends On:** [`POD-WU-02`](#wu-02)
* **Evidence:** `8ee2d36`, `b08d534`, `312ff04`, `87f5f33`, `c0ab7cc` / #3
  * [x] Server keys, stable ids, safe summaries, in-app reports, disclosures
  * [x] 83 unit tests passed at merge

### <a id="wu-04"></a>`POD-WU-04`: Follow-ups and Gemini Nano setup
* **Status:** `completed`
* **Depends On:** [`POD-WU-03`](#wu-03)
* **Evidence:** #4, #5, #6, #7
  * [x] Large-library search, feed changes, Nano as the starting model, clear errors for bad model files

### <a id="wu-05"></a>`POD-WU-05`: L1 and N1: private logs, one network decision
* **Status:** `completed`
* **Depends On:** [`POD-WU-04`](#wu-04)
* **Evidence:** `c089f4f`, `030614d` / #8, briefs [L1](./briefs/L1/brief.md) and [N1](./briefs/N1/brief.md)
  * [x] 127 unit tests passed at merge

### <a id="wu-06"></a>`POD-WU-06`: N2 and N3: enforce the setting, show honest states
* **Status:** `completed`
* **Depends On:** [`POD-WU-05`](#wu-05)
* **Evidence:** `003f246`, `1d905ff` / #9, briefs [N2](./briefs/N2/brief.md) and [N3](./briefs/N3/brief-a.md)
  * [x] 147 unit tests passed at merge

### <a id="wu-07"></a>`POD-WU-07`: L4 and N4: recovery and one download job
* **Status:** `completed`
* **Depends On:** [`POD-WU-06`](#wu-06)
* **Evidence:** `df590ef`, `25bbfd3` / #10, briefs [L4](./briefs/L4/brief.md) and [N4](./briefs/N4/brief.md)
  * [x] 166 unit tests passed at merge

### <a id="wu-08"></a>`POD-WU-08`: L2 and L3: safe events and log review
* **Status:** `completed`
* **Depends On:** [`POD-WU-07`](#wu-07)
* **Evidence:** `8c9be83`, `01a5523` / #11, briefs [L2](./briefs/L2/brief.md) and [L3](./briefs/L3/brief.md)
  * [x] 196 unit tests passed at merge

### <a id="wu-09"></a>`POD-WU-09`: G1 and G2: small-model prompts, Granite 350M
* **Status:** `completed`
* **Depends On:** [`POD-WU-08`](#wu-08)
* **Evidence:** `798e9ff`, `2803db1` / #12, briefs [G1](./briefs/G1/brief.md) and [G2](./briefs/G2/brief.md)
  * [x] 223 unit tests passed at merge

### <a id="wu-10"></a>`POD-WU-10`: G4 for Granite 350M: keep the working model
* **Status:** `completed`
* **Depends On:** [`POD-WU-09`](#wu-09)
* **Evidence:** `26ca6d8` / #13, brief [G4](./briefs/G4/brief.md)
  * [x] 234 unit tests passed at merge

### <a id="wu-11"></a>`POD-WU-11`: G3: runtime that can open Granite 1B
* **Status:** `pending`
* **Depends On:** [`POD-WU-10`](#wu-10)
* **Evidence:** None yet
  * [ ] A physical phone opens the pinned 1B file, answers and summarizes on CPU
  * [ ] Gemma still works after the runtime update

### <a id="wu-12"></a>`POD-WU-12`: G5: real model files, end to end
* **Status:** `pending`
* **Depends On:** [`POD-WU-10`](#wu-10)
* **Evidence:** None yet
  * [ ] Download, interrupt, resume and check each enabled file
  * [ ] Ask and summarize offline, and record device, speed and failures

### <a id="wu-13"></a>`POD-WU-13`: D1: match the privacy policy to the app
* **Status:** `completed`
* **Depends On:** [`POD-WU-10`](#wu-10)
* **Evidence:** `0342403`, `12709df`, [`PrivacyPolicyTest`](../app/src/test/java/app/recall/pods/PrivacyPolicyTest.kt)
  * [x] Update the log and Hugging Face token wording
  * [x] The owner approved the published policy (#16)

### <a id="wu-14"></a>`POD-WU-14`: V1: release checks for 0.1.3
* **Status:** `pending`
* **Depends On:** [`POD-WU-13`](#wu-13)
* **Evidence:** None yet
  * [ ] Signed bundle, lint, 16 KB pages, upgrade and playback checks
  * [ ] [`POD-GATE-02`](#gate-02) approved

### <a id="wu-15"></a>`POD-WU-15`: One-way package dependencies
* **Status:** `completed`
* **Depends On:** [`POD-WU-10`](#wu-10)
* **Evidence:** [`POD-ADR-009`](./decisions/adr-009-one-way-packages.okf.md), brief [A1](./briefs/A1/brief.md)
  * [x] `ArchitectureTest` failed with four wrong imports in `2a24b64` and passes in `359952b`
  * [x] No package loops remain, and the moved code is unchanged
  * [x] All 239 unit tests, lint and the debug build pass

### <a id="wu-16"></a>`POD-WU-16`: Enable R8 shrinking and obfuscation for release builds
* **Status:** `completed`
* **Depends On:** [`POD-WU-10`](#wu-10)
* **Evidence:** `15cc467` (Red), `22acecf` (Green), `813326d` (Red `ComponentRegistrar`), `450b303` (Green `ComponentRegistrar`), [`ReleaseOptimizationTest`](../app/src/test/java/app/recall/pods/ReleaseOptimizationTest.kt)
  * [x] Enable R8 code shrinking, resource shrinking and obfuscation in `app/build.gradle.kts`
  * [x] Add `app/proguard-rules.pro` keeping LiteRT-LM, ML Kit GenAI, `ComponentRegistrar` constructors and `AppLogs.safeFrames` stack-frame metadata without `-repackageclasses`
  * [x] Verify signed `app-release.aab` embeds `proguard.map` and clears Play Console's DEX optimization warning requirement
  * [x] Smoke-test minified release build on device and emulator (verified on API 36 emulator and physical Pixel 11 Pro: 7/7 PASS including real Gemini Nano Summarize & Ask, Playback, Storage/Wi-Fi toggle/Privacy Policy/Email logs, 0 crashes; LiteRT-LM `.litertlm` model weight download/inference not run on device)

### <a id="wu-17"></a>`POD-WU-17` — Plan an iOS companion and reusable rules
* **Status:** `completed`
* **Depends On:** [POD-WU-15](#wu-15)
* **Scope** — Planning only. The [Android requirements](./product-spec.okf.md#4-requirements) and [package rules](./decisions/adr-009-one-way-packages.okf.md) remain the baseline. No change to Android release scope.
  * [x] Map all eleven requirements to [iOS behavior, tests and deliberate differences](./ios/evidence-map.okf.md).
  * [x] Document [reusable code and native services](./ios/solution-design.okf.md), parity checks and replacement options.
  * [x] Sequence the [build](./ios/build-plan.okf.md), [frontier review](./ios/aidlc-workflow.okf.md), [Qwen 4 briefs](./briefs/README.md#proposed-ios-tickets), device checks and release decisions.
  * [x] Validate both spec trees and record [checks and exclusions](./ios/evidence-map.okf.md). All iOS implementation work remains pending.

### <a id="wu-18"></a>`POD-WU-18`: Start the iPhone rules
* **Status:** `in-progress`
* **Depends On:** [`POD-WU-17`](#wu-17)
* **Scope:** [`IOS-WU-02`](./ios/build-plan.okf.md#wu-02) and [`IOS-WU-04`](./ios/build-plan.okf.md#wu-04). The Android app's own code doesn't change.
  * [x] The Qwen runner refuses files outside its ticket and can preview without writing (`ee4d987`, `bbabf4c`)
  * [x] Android and Swift pass the same retention cases (`951d736`, `6987dc3`, `0037077`)
  * [x] CI runs the runner tests and the Swift package tests ([first run](https://github.com/FerozeKuraishi/recall-pods-android/actions/runs/51984673121))

### <a id="wu-19"></a>`POD-WU-19`: iPhone app shell
* **Status:** `completed`
* **Depends On:** [`POD-WU-18`](#wu-18)
* **Scope:** [`IOS-WU-03`](./ios/build-plan.okf.md#wu-03). The Android app doesn't change.
  * [x] The app opens in Simulator with five tabs and calls the shared rules
  * [x] A hosted Mac builds it for a device without signing and runs its tests ([CI run](https://github.com/FerozeKuraishi/recall-pods-android/actions/runs/51991249110))

### <a id="wu-20"></a>`POD-WU-20`: Follow a feed on iPhone
* **Status:** `in-progress`
* **Depends On:** [`POD-WU-19`](#wu-19)
* **Scope:** [`IOS-WU-05`](./ios/build-plan.okf.md#wu-05). On Android, only a test is added.
  * [x] Android and Swift read the same sample feeds the same way
  * [x] The iPhone app follows a feed, refreshes it and still has it after a restart
  * [x] Screens pass in Simulator with a sample feed ([CI run](https://github.com/FerozeKuraishi/recall-pods-android/actions/runs/52037752837))

### <a id="wu-21"></a>`POD-WU-21`: Download episodes on iPhone
* **Status:** `in-progress`
* **Depends On:** [`POD-WU-20`](#wu-20)
* **Scope:** [`IOS-WU-06`](./ios/build-plan.okf.md#wu-06). The Android app doesn't change.
  * [x] One tested rule decides when a download may run
  * [x] A download stops when the network no longer qualifies, and resumes without counting a failure
  * [ ] Restarting the app leaves no lost or duplicate file
  * [x] Screens pass in Simulator with a sample feed
  * [x] A download can be removed, and a show with downloads can be unfollowed

### <a id="wu-22"></a>`POD-WU-22`: Play episodes on iPhone
* **Status:** `in-progress`
* **Depends On:** [`POD-WU-21`](#wu-21)
* **Scope:** [`IOS-WU-07`](./ios/build-plan.okf.md#wu-07). The Android app doesn't change.
  * [x] An episode plays from the phone and starts again where it stopped
  * [x] The loaded episode can't be removed, also while paused
  * [x] Player screens pass in Simulator with a sample file
  * [ ] Lock screen, interruptions and headphones checked on a real iPhone
  * [x] Cleanup follows the storage rules and asks before deleting

### <a id="wu-23"></a>`POD-WU-23`: Search saved episodes on iPhone
* **Status:** `in-progress`
* **Depends On:** [`POD-WU-22`](#wu-22)
* **Scope:** [`IOS-WU-08`](./ios/build-plan.okf.md#wu-08) without finding new podcasts. The Android app gets shared tests, no code change.
  * [x] Both apps rank the same texts in the same order
  * [x] Show notes and transcripts are searchable, and transcripts follow the Wi-Fi rule
  * [x] Results disappear when their episode or text does
  * [x] The search screen passes in Simulator with a sample transcript

### <a id="wu-24"></a>`POD-WU-24`: Find podcasts by name on iPhone
* **Status:** `in-progress`
* **Depends On:** [`POD-WU-23`](#wu-23)
* **Scope:** Ticket 08E of [`IOS-WU-08`](./ios/build-plan.okf.md#wu-08). The Android app doesn't change.
  * [x] Words go to Apple only after a tap, and a feed link never does
  * [x] No match, a link and a failed search are explained differently
  * [x] The Add screen passes in Simulator with a made-up directory

### <a id="wu-28"></a>`POD-WU-28`: AI answers on iPhone
* **Status:** `in-progress`
* **Depends On:** [`POD-WU-24`](#wu-24)
* **Scope:** Tickets 09A–09D of [`IOS-WU-09`](./ios/build-plan.okf.md#wu-09). The Android app gets shared tests, no code change.
  * [x] AI is off until a server is connected, and can be turned off again
  * [x] Both apps write the same prompt and clean replies the same way
  * [x] A key and a question reach only the chosen server, also after a change or a redirect
  * [x] Only a complete answer is shown as an answer
  * [x] The screens pass in Simulator with a made-up server

### <a id="wu-27"></a>`POD-WU-27`: Episode summaries on iPhone
* **Status:** `in-progress`
* **Depends On:** [`POD-WU-28`](#wu-28)
* **Scope:** Ticket 09E of [`IOS-WU-09`](./ios/build-plan.okf.md#wu-09). The Android app gets shared tests, no code change.
  * [x] Both apps cut long text into the same parts and write the same prompts
  * [x] A summary is saved once, only when complete and for unchanged text
  * [x] Stop, failure or another server keeps the old summary and sends nothing more
  * [x] The episode page passes in Simulator with a made-up server

### <a id="wu-29"></a>`POD-WU-29`: Reports of bad AI answers on iPhone
* **Status:** `completed`
* **Depends On:** [`POD-WU-27`](#wu-27)
* **Scope:** Ticket 09F of [`IOS-WU-09`](./ios/build-plan.okf.md#wu-09). The Android app gets shared tests, no code change.
  * [x] Both apps write the same six fields, subject and text
  * [x] What the listener reviews is what is emailed, shared or copied, and nothing is sent by the app
  * [x] A report names the model that wrote the text, also for a saved summary
  * [x] The screens pass in Simulator, also without an email app
  * [x] A UI test repeats an ignored tap once and records it. More than one in a run fails ([IOS-TD-11](./ios/tech-debt.okf.md#ignored-taps))

### <a id="wu-30"></a>`POD-WU-30`: Export the library on iPhone
* **Status:** `completed`
* **Depends On:** [`POD-WU-29`](#wu-29)
* **Scope:** Ticket 10A of [`IOS-WU-10`](./ios/build-plan.okf.md#wu-10). No Android change.
  * [x] An independent reader rebuilds the made-up library from the file, and refuses damaged ones
  * [x] Keys, the AI server, paths, transcripts and addresses with a password are never in the file
  * [x] Possibly private feeds start left out, and the listener sees what the file holds before saving
  * [x] The screen passes in Simulator, and cancelling saves nothing

### <a id="wu-31"></a>`POD-WU-31`: Largest text and VoiceOver on iPhone
* **Status:** `completed`
* **Depends On:** [`POD-WU-30`](#wu-30)
* **Scope:** Ticket 10B of [`IOS-WU-10`](./ios/build-plan.okf.md#wu-10). No Android change. Simulator only, because there is no iPhone to test on.
  * [x] On a small iPhone at the largest text size, a listener can follow, play, protect and approve a cleanup
  * [x] Apple's accessibility audit passes on the main screens in light and dark, or each exception is written down with its reason
  * [x] Failed playback, protection and finished downloads that the listener asked for are announced
  * [x] What only a real iPhone can show is listed as untested

### <a id="wu-34"></a>`POD-WU-34`: Prepare a signed iPhone build
* **Status:** `in-progress`
* **Depends On:** [`POD-WU-31`](#wu-31)
* **Scope:** The part of [`IOS-WU-11`](./ios/build-plan.okf.md#wu-11) that needs no Apple account, under [`IOS-ADR-018`](./ios/decisions/adr-018-signing-on-request.okf.md). No Android change. Nothing is signed, uploaded or paid for.
  * [ ] The app has an icon made from the Android icon's shapes
  * [ ] Apple's privacy file is in the built app and names every restricted system API that our code uses
  * [ ] The App Store privacy answers and the iPhone wording for the privacy policy are drafted for the owner
  * [ ] Testers have a checklist that covers what [Gate 02](./ios/build-plan.okf.md#gate-02) needs from a real iPhone
  * [ ] A signing job exists that pull requests can't start. It is off until the owner turns it on, and uploads only when asked
  * [ ] The accessibility audit measures text that Apple reports as too pale, and excuses it only at 4.5:1 or better. Apple named the same text in one run and not in another, on identical screens

### <a id="wu-25"></a>`POD-WU-25`: Easy show removal on Android
* **Status:** `completed`
* **Depends On:** [`POD-WU-16`](#wu-16)
* **Evidence:** [`POD-ADR-010`](./decisions/adr-010-direct-show-removal.okf.md), [`POD-REQ-12`](./product-spec.okf.md#req-12), `05c129c` (Red), `cdf1a39` (Green), [`ShowRemovalTest`](../app/src/test/java/app/recall/pods/ShowRemovalTest.kt), briefs [U1](./briefs/U1/brief-test.md)
  * [x] `policy/ShowRemoval.kt` defines menu actions and playback-loaded guards (pure JVM rules)
  * [x] `Shows` grid cards offer a `⋮` menu (`Choose download rule`, `Pick episodes`, `Remove show`)
  * [x] `ShowDetail` shows a prominent **Remove show** button with delete icon sharing the same confirmation dialog and playback guard
  * [x] `ShowRemovalTest` committed failing first, then passes without being modified by the code round
  * [x] Signed R8 `7 (0.1.5)` smoke-tested on API 36 emulator (`ShowDetail` buttons, playback removal guard, `⋮` menu remove)

### <a id="wu-26"></a>`POD-WU-26`: Pick specific or more episodes on Android
* **Status:** `completed`
* **Depends On:** [`POD-WU-25`](#wu-25)
* **Evidence:** [`POD-ADR-011`](./decisions/adr-011-manual-episode-picks-protected.okf.md), [`POD-REQ-13`](./product-spec.okf.md#req-13), `5f82ed4` (Red), `a085bd3` (Green), [`EpisodePickerTest`](../app/src/test/java/app/recall/pods/EpisodePickerTest.kt), briefs [U2](./briefs/U2/brief-test.md)
  * [x] `policy/EpisodePicker.kt` handles selectable IDs, `+3/+5 more` selection, title filtering, and manual download planning
  * [x] `Sync.downloadEpisodes` enforces `DownloadGate`, indexes text, and marks finished picks protected (`kept = true`)
  * [x] `SpecificEpisodesDialog` lets listeners search, pick specific episodes or `+3/+5 more`, and download them from `ShowDetail` or the `Shows` card `⋮` menu
  * [x] `EpisodePickerTest` committed failing first, then passes without being modified by the code round
  * [x] Signed R8 `7 (0.1.5)` smoke-tested on API 36 emulator (search filter, manual download, auto-protected `Protected` tag)

### <a id="wu-32"></a>`POD-WU-32`: Spacious playback controls on Android
* **Status:** `completed`
* **Depends On:** [`POD-WU-26`](#wu-26)
* **Evidence:** [`POD-AC-03.4`](./product-spec.okf.md#ac-03-4), `d77aa5f` (Red), `e917613` (Green), [`PlayerControlsLayoutTest`](../app/src/test/java/app/recall/pods/PlayerControlsLayoutTest.kt), briefs [U3 test](./briefs/U3/brief-test.md) and [U3 code](./briefs/U3/brief.md)
  * [x] `ui/PlayerControlsLayout.kt` defines `TransportLayoutSpec` and `PlayerControlsLayout` (`episodeDetail`, `miniPlayerWide`, `sliderTimeLabels`)
  * [x] `EpisodeDetail` shows the slider with elapsed/total timestamps underneath, above centered `−15s`, Play/Pause (`60dp`), and `+30s` controls with `28dp` spacing and outlined `56dp` skip targets
  * [x] Wide `MiniPlayer` separates skip buttons from Play/Pause with `8dp` spacing
  * [x] `PlayerControlsLayoutTest` committed failing first, then passes without being modified by the code round (`269/269` tests across `36` suites, `lintDebug` and `assembleDebug` passing)
  * [x] Verified on `RecallPods_API36` emulator and Pixel 11 Pro (`app.recall.pods.debug`, synthetic feed): `−15s`/`+30s` `56×56 dp`, Play/Pause `60.2×60.2 dp`, `28.2 dp` symmetric gaps, `+30s`/`−15s`/Pause seeks OK, Gemini Nano ready, `CRASH_COUNT=0`, light/dark screenshots inspected
  * [x] Signed R8 `8 (0.1.6)` release build verified (`29.7 MB` AAB, `jar verified.`, `proguard.map` embedded) and smoke-tested on `RecallPods_API36` emulator (`3/3 PASS`, `CRASH_COUNT=0`)

### <a id="wu-33"></a>`POD-WU-33`: Android Auto media browsing (deferred post-Production)
* **Status:** `pending`
* **Depends On:** [`POD-WU-32`](#wu-32)
* **Notes:** Bluetooth and steering-wheel Play/Pause/Skip controls already work via `PlaybackService` (`MediaSessionService`). Native Android Auto dashboard browsing (`automotive_app_desc.xml` + `MediaLibraryService`) is deferred until after Google Play Production approval because it triggers a separate Android Auto quality review and requires updating [`POD-AC-03.3`](./product-spec.okf.md#ac-03-3) to permit trusted Android Auto library selection only.
  * [ ] Declare `automotive_app_desc.xml` and migrate `PlaybackService` to `MediaLibraryService`
  * [ ] Allow trusted Android Auto controller library browsing/selection while keeping arbitrary external controllers blocked (`POD-AC-03.3`)
  * [ ] Test with Android Auto Desktop Head Unit before submitting for Play Auto review

## 3. Gates

| ID | Decision | Who | Status |
| :--- | :--- | :--- | :--- |
| <a id="gate-01"></a>`POD-GATE-01` | Merge the specs and `POD-WU-15` | Owner | `approved` |
| <a id="gate-02"></a>`POD-GATE-02` | Send a build to closed testing | Owner | `pending` |

## 4. Handoff log

| Date | Who | Unit | Done | Next |
| :--- | :--- | :--- | :--- | :--- |
| 2026-12-23 | `qwen4:35b-a3b`, Claude Opus 5.5 | 05–10 | Code, tests and emulator checks; six PRs merged | 11–14 |
| 2026-12-24 | `qwen4:35b-a3b`, Claude Opus 5.6 | — | Specs reconstructed and checked against `9fc78b0` | 15 |
| 2026-12-24 | `qwen4:35b-a3b`, Claude Opus 5.6 | 15 | Failing test, then the refactor | 11–14 |
| 2026-12-24 | Claude Opus 5.6 | 13 | Failing tests, then the policy text | Owner approves the wording |
| 2026-12-25 | Antigravity | 16 | Red (`15cc467`), Green (`22acecf`); tests, lint, signed R8 AAB & `proguard.map` verified | Smoke-test minified release build before bumping `versionCode = 6` |
| 2026-12-26 | Codex | 17 | [iPhone planning bundle](./ios/index.md) after planning commit `21be38b` | Begin [iOS baseline](./ios/build-plan.okf.md#wu-01) when implementation starts |
| 2026-12-26 | `qwen4:35b-a3b`, Claude Opus 5.6 | 18 | Plan reordered, runner guarded, retention rules in Swift | The [app shell](./ios/build-plan.okf.md#wu-03) |
| 2026-12-26 | Antigravity | 16 | Caught & fixed R8 `ComponentRegistrar.<init>()` stripping (`813326d`, `450b303`); Pixel 11 Pro 7/7 PASS (Gemini Nano Summarize/Ask, Playback, Storage/Wi-Fi/Policy/Logs, 0 crashes); bumped to `6 (0.1.4)` | Upload `6 (0.1.4)` `.aab` to Closed testing; LiteRT-LM `.litertlm` download/inference still untested on device |
| 2026-12-26 | `qwen4:35b-a3b`, Claude Opus 5.6 | 19 | iPhone app shell passes in Simulator | [Follow a feed and save the library](./ios/build-plan.okf.md#wu-05) |
| 2026-12-26 | `qwen4:35b-a3b`, Claude Opus 5.6 | 20 | iPhone follows a feed and saves the library | [Download and recover](./ios/build-plan.okf.md#wu-06) |
| 2026-12-27 | `qwen4` (Basalt), Antigravity | 25–26 | Added `--engine basalt` (`d92368c`), `POD-WU-25` (`05c129c`, `cdf1a39`) and `POD-WU-26` (`5f82ed4`, `a085bd3`); bumped to `7 (0.1.5)`, signed R8 `.aab` (`29.7 MB`, `proguard.map` embedded), API 36 emulator 4/4 PASS (`CRASH_COUNT=0`) | Merge PR and upload `7 (0.1.5)` `.aab` to Closed testing (`alpha` + `community`) |
| 2026-12-28 | `qwen4` (Basalt), Antigravity | 32 | `POD-WU-32` (`d77aa5f` Red `3.1s`/`204.7 tok/s`, `e917613` Green `5.8s`/`339.7 tok/s`, both raw compile PASS); `269/269` unit tests (`36` suites), `lintDebug`, `lintRelease`, `assembleDebug`, OKF `134` files 0 issues; Pixel 11 Pro debug `6/6 PASS` & signed R8 `8 (0.1.6)` (`29.7 MB` AAB, `jar verified.`, `proguard.map` embedded) API 36 emulator `3/3 PASS` (`CRASH_COUNT=0`) | Merge PR #33 and upload `8 (0.1.6)` `.aab` to Closed testing (`alpha` + `community`); Android Auto deferred to `POD-WU-33` post-Production |
