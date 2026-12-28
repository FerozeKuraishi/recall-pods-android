---
type: test-spec
title: "Recall Pods for iOS — Test cases"
description: "Cross-client vectors, fixture controls, phone checks and measurable feasibility gates."
resource: "./index.md"
tags:
  - ios
  - test-spec
aidlc:
  module_code: "IOS"
  phase: "test"
  status: "proposed"
generated:
  by: "agent/codex"
  at: "2026-12-26T15:11:16Z"
sources:
  - resource: "../test-spec.okf.md"
    description: "Original coverage"
  - resource: "../../scripts/ux-fixture.cjs"
    description: "Synthetic endpoints"
  - resource: "./product-spec.okf.md"
    description: "Proposed requirements"
---

# Proposed test matrix

**Retention and feed cases have run**, on Linux and Android ([results](./evidence-map.okf.md#record)). They are in [retention.json](../../contracts/v1/retention.json), which adds R4 to R12 to the table below. Both apps also read [feed.json](../../contracts/v1/feed.json). The library package and app have their own unit and UI tests, which cover parts of IOS-TC-01, 02 and 10. Everything else is unrun. Common tests exercise pure functions. JVM/Android and Swift tests run shared examples through the actual consumer.
Simulator tests cover adapters and UI. A real phone must demonstrate audio, network transitions, storage protection and resource use.
A UI test may repeat one ignored tap per run, on the record ([IOS-TD-11](./tech-debt.okf.md#ignored-taps)).

## <a id="fixtures"></a>Fixture protocol

1. Run `node scripts/ux-fixture.cjs` on the test host. The existing [fixture](../../scripts/ux-fixture.cjs) binds loopback port 18763.
   It serves four items at `/feed`, 90-second silent WAVs, a cue at 12 seconds, `/fail` returning 503 and a two-part fake model stream.
   Suppress fixture startup output in retained test reports. Use Android reverse port forwarding only for Android.
2. Inject a test transport for the simulator and replay bundled responses on a physical phone. A phone's loopback refers to the phone.
   For real path checks, use a controlled reachable TLS fixture with generated content and test credentials. Do not ship a trust bypass, change production ATS or expose the development model.
3. Add separate stubs for directory, range support, changed validator, malformed XML, compressed oversize responses, delayed chunks, redirects, missing stream terminator, second server and report delivery. The existing fixture alone cannot exercise these.
4. Deny unregistered outbound traffic in tests. Use a request counter and safe field-presence checks. No real Apple searches, external support sends, private subscriptions, model weights or live inference. Use tiny synthetic bytes to exercise file integrity.
5. Store language-neutral cases under `contracts/v1/`. Include a case ID, rule version, input, expected ordered result and explicit platform exceptions. Have test adapters load the same data, fail on zero discovered cases and compare normalized results. Never generate expected results from the implementation under test.

## Worked cases

| Case | Inputs | Expected |
| --- | --- | --- |
| R1 | [Seven-episode example](../briefs/IOS-04A/brief-test.md), N = 3 | Download 7 then 6, delete 1. A protected 2 and kept 3 stay |
| R2 | Same example, N = −1, no other changes | Download 7, 6, 4. Delete nothing |
| R3 | Same example, N = 0 and automatic deletion off | Neither downloads nor deletions |
| P1 | Actual duration 90,000 ms, feed duration 60,000 ms, positions 84,999 and 85,000 | Save 84,999 then 0. With unknown actual length save 85,000 unless ended |
| S1 | Fixture feed with newest 3, query matching the first transcript | Three audio files. One matching timed source at 12 s. Tapping it loads that episode |
| A1 | Context 1,280, large mixed-script source | Each call reserves 320 reply and 48 formatting tokens, leaving at most 912 estimated content tokens including instructions |
| N1 | Slow partial, change policy, receive a stale completion, then restore an eligible path | One waiting job, no promoted file or failure, one resumed generation |

## Coverage by requirement

| Case | Exercise | Acceptance evidence |
| --- | --- | --- |
| <a id="tc-01"></a>IOS-TC-01 | Follow, duplicate, new enclosure, no GUID, tie, all, zero, disabled directory and no hits | Compare database before/after reopen and exact IDs, state and enqueue order. Oversized feed rejected before parse |
| <a id="tc-02"></a>IOS-TC-02 | Grace boundary ±1 ms, age, partials, kept/paused, preview changes, foreign path, failed unlink and unfollow | Only eligible approved files disappear. History survives cleanup. Re-follow gets a higher ID |
| <a id="tc-03"></a>IOS-TC-03 | Offline relaunch, lock screen, Bluetooth, interruption and route change on phone, short feed duration, unknown length, end and stale callback | Audio and controls match intent. Position persists for the correct item. A remote command cannot select another item |
| <a id="tc-04"></a>IOS-TC-04 | Transcript, notes, no text, long text, tiny budget, emoji, blank, cancellation, revision change and failed merge | At most six distributed windows. All prompts fit. Count exactly one successful save and zero invalid writes |
| <a id="tc-05"></a>IOS-TC-05 | SRT, VTT, plain, malformed, duplicate terms, stable ties, 50,000 chunks, no match, stale citation | Same source IDs, numbers and times across platforms. At most five. Zero calls on empty results. Unfollow removes answer |
| <a id="tc-06"></a>IOS-TC-06 | Absent, denied and removed provider, ready selection, new file arriving, memory pressure | AI stays optional, no silent model switch. Offline player and keyword search pass with backend removed |
| <a id="tc-07"></a>IOS-TC-07 | Feature off, fake data, 200/206/416, changed validator, wrong size/hash, import name collision, interrupted start | No unauthorized downloads. Only verified bytes promoted. No restart loop. Real file checks conditional on 12 |
| <a id="tc-08"></a>IOS-TC-08 | Audio, text and optional model. Unknown, blocked, Wi-Fi, cellular, wired, hotspot, VPN, Low Data Mode, expiry, force-quit | Check decision and byte counts at each transition. No retries spent on waiting. No duplicate task. No silent cellular continuation |
| <a id="tc-09"></a>IOS-TC-09 | Denied consent, locked key, port change, TLS failure, cleartext, A redirects to B, settings change midstream | Inspect fake receivers in memory. Zero unintended bytes or credentials reach B. No late publish or save |
| <a id="tc-10"></a>IOS-TC-10 | Inject private sentinel values into inputs, errors and recovery paths. Cancel and reopen review | No sentinel in diagnostics, job labels or captured app console. Reviewed and shared bytes match. Cancel sends nothing |
| <a id="tc-11"></a>IOS-TC-11 | Draft, missing mail client, copy, cancel, fake HTTPS 302/500/204 and retry | Exact six-field set, no question field, same retry ID, no redirect, only 204 succeeds in this sequence |
| <a id="tc-12"></a>IOS-TC-12 | Offline JSON round trip, duplicate identities, unknown version, signed 64-bit bounds, secret exclusion and accessibility | Independent reader reconstructs state. No service needed. VoiceOver and largest text tasks pass on small phone |
| <a id="tc-13"></a>IOS-TC-13 | Source ownership, common imports, Swift substitution, worker output restrictions and reproducible builds | One production copy of each moved rule, no leaked SDK types or unauthorized writes. Both consumers pass without Ollama |

## <a id="budgets"></a>Proposed feasibility thresholds

Set these before running the comparison. Record machine, OS, compiler, build type, library size and raw measurements.

- Both paths require exact results for all approved vectors on Android and native Swift. To adopt KMP at Gate 01,
  also require matching results through Kotlin/Native and the Swift adapter, plus the [maintenance comparison and exit test](./decisions/adr-001-shared-rules.okf.md#selection).
  Compare Android clean build, incremental build and release artifact size against the same baseline under the same conditions.
  Use median of five runs after priming dependencies. Investigate regressions over 15% in build time or 5% in size before proceeding.
- Compare native Swift control and bridged builds on the same Mac. Record compile/link time, framework size and conversion time.
  A failed replacement or unresolved build regression blocks expansion of shared code.
- For 50,000 synthetic chunks, time five warm searches on the oldest supported physical iPhone. Proposed median target ≤ 3 seconds.
  Record peak memory, page count and cancellation latency. Keep every disk read and scoring loop off the main thread.
  Fail on UI freeze, full-text table materialization or memory termination. Review misses before beta.
- Any protected-file loss, unintended disclosure, silent network-policy bypass, data reset or repeatable startup crash blocks release.
