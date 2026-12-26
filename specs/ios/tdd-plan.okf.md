---
type: tdd-plan
title: "Recall Pods for iOS — Test-first delivery"
description: "Expected failures and smallest passing changes for the proposed work units."
resource: "./index.md"
tags:
  - ios
  - tdd-plan
aidlc:
  module_code: "IOS"
  phase: "test"
  status: "proposed"
generated:
  by: "agent/codex"
  at: "2026-12-26T15:11:16Z"
sources:
  - resource: "../tdd-plan.okf.md"
    description: "Repository cycle"
  - resource: "./build-plan.okf.md"
    description: "Units"
  - resource: "./test-spec.okf.md"
    description: "Coverage"
---

# Test-first delivery

Use [the repository cycle](../tdd-plan.okf.md#1-the-cycle). Documentation, baseline observation and device checks produce records.
Any change to source, tests' supporting infrastructure or build settings starts with a committed plan and a separately committed failing test.
An existing correct behavior gets a characterization check. A new architecture or integration assertion supplies the genuine red for extraction.
Never introduce a production defect to manufacture the initial failure.

## First ticket in each unit

| Unit | First observed failure to seek | Smallest change to pass | Next independent check |
| --- | --- | --- | --- |
| 01 | Observation only. Record Android results on unmodified code | No fix in a baseline ticket | Distinguish existing gaps from iOS scope |
| 02 | A synthetic runner response writes a second disallowed file in a disposable directory | Validate the complete patch and allowed paths before writing | Recheck replay, unchanged bases, parent paths, symlinks, mixed edits, Swift profile and original Android calls |
| 03 | A repository structure test sees only `:app` and no shared scheme | Add build targets and shared scheme | Assert a linked call from Swift in a separate ticket, then build both hosts |
| 04 · Swift baseline | The native protocol cannot produce the expected download and deletion IDs for case R1 | Implement retention in Swift using the same rule contract | Compare all cases against Android before evaluating KMP |
| 04 · KMP experiment | [SharedRetentionTest](../briefs/IOS-04A/brief-test.md) reports Android sources where a shared owner is required | [Move two unchanged files](../briefs/IOS-04A/brief.md) | JVM, native and Swift fixtures, SQL cutoff, maintenance comparison and replacement drill |
| 05 | Re-follow after deleting the highest ID reuses a stale reference in a scratch store | Allocate from a transactional high-water mark | Close, reopen, migrate, refresh a moved enclosure and interrupt a write |
| 06 | A change from Wi-Fi to cellular during a slow transfer advances bytes after the next gate check | Cancel the task and persist waiting state | Confirm no failure count or duplicate file after relaunch on device |
| 07 | A paused item selected in an earlier preview can be unlinked | Recheck the loaded identity at deletion | Headset removal, interruption, lock, end, item switch and stale approval |
| 08 | A fixture match on page two is absent or points at the wrong cue | Read pages by ordered key and preserve ranked identity | Compare Unicode, tied scores and cancellation across clients |
| 09 | After changing server during a streamed summary, late text can overwrite the saved summary | Invalidate the captured session and guard the write | Two isolated endpoints, no-hit, truncation, redirect and consent cases |
| 10 | An independent reader cannot reconstruct the fixture's position or protection bit | Encode those fields with stable identity | Reject malformed exports, check sensitive exclusions and run VoiceOver journeys |
| 11 | A release preflight accepts a synthetic archive missing its reviewed privacy resources | Require matching bundled resources and review evidence | Run the actual signed archive on owner-approved hardware |
| 12 | A corrupt miniature file reaches the fake engine | Verify pinned size and digest before load | Simulate interrupted initialization, cancel and unsupported devices before approved hardware evaluation |

These are prospective failures. If an assertion already passes, preserve it and find the missing behavior before changing code.
Use a test double or the project structure for the first executable assertion in an empty target.
An unrelated compiler, host, signing or fixture error proves nothing about the criterion.

## Review and regression control

- Commit red with the observed assertion and safe failure category. Hash the committed test and expected fixture. Keep both immutable during green.
- Run the focused test, then every affected host in [the build matrix](./live-ops.okf.md#build). A skipped target remains unverified.
- For high-risk rules use a disposable copy for one deliberate negative control after green, such as ignoring a protected ID or accepting a redirect. Verify the intended test catches it. Discard that copy.
- If a reviewer finds a bad oracle, stop implementation, correct the requirement or test in a separate reviewed commit and re-establish red. Never edit the oracle in a fix brief.
