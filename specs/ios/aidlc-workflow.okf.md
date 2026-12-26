---
type: workflow
title: "Recall Pods for iOS — Frontier model and Qwen 4"
description: "Who makes decisions, how to scope generation, what to review and how to resume work."
resource: "./index.md"
tags:
  - ios
  - workflow
aidlc:
  module_code: "IOS"
  phase: "build"
  status: "proposed"
generated:
  by: "agent/codex"
  at: "2026-12-26T15:11:16Z"
sources:
  - resource: "../aidlc-workflow.okf.md"
    description: "Existing process"
  - resource: "../../scripts/qwen/run_ticket.py"
    description: "Runner behavior"
  - resource: "../briefs/README.md"
    description: "Earlier tickets"
  - resource: "./decisions/adr-005-build-workers.okf.md"
    description: "Ownership"
---

# Frontier orchestration and Qwen 4 delivery

**State** — started on 26 December 2026. [Results so far](./evidence-map.okf.md#record).
One frontier model owns the dependency order, architecture and evidence. Qwen 4 drafts small changes locally.
Treat each model response as an unverified diff. Builds and acceptance criteria decide whether it works.

## Who does what

| Owner | Responsibility | Authority limit |
| --- | --- | --- |
| Frontier model | Choose one ready unit. Read both specs, ADRs and current sources. Define interfaces, fixtures, failing assertions, allowed paths and commands. Integrate project settings, concurrency, security and migrations. Inspect every hunk and run checks | Cannot claim device results from simulation, publish, accept its own scope changes or weaken an invariant |
| Qwen 4 test pass | Draft one focused test and synthetic inputs from the criterion. Identify edge cases and expected failure | Test files only. No product, toolchain or expected-output changes outside the ticket |
| Qwen 4 implementation pass | Draft a minimal fix against committed tests. Suitable tasks include Kotlin value rules, Swift mappings after calibration, views with fake state and adapter tests in their own test pass | No test edits, new SDKs, shell commands, signing, Git actions or production network use |
| Owner | Approve material scope differences, merge and distribution. Supply approved Mac and device access, signing and any real-weight authorization | Secrets stay outside prompts, Git, logs and review artifacts |

## <a id="runner"></a>Runner preflight

**Done for the runner itself** in `bbabf4c`: allowed paths, preview, replay checks and a Swift profile, tested by [test_run_ticket.py](../../scripts/qwen/test_run_ticket.py). It now defaults to `qwen4:35b-a3b`. The write-restricted sandbox in step 3 isn't set up. The next paragraph describes the old version.

Read [run_ticket.py](../../scripts/qwen/run_ticket.py) on the working branch. At `c8c1f57` it defaults to
`qwen3.6:27b-coding`, sends to loopback Ollama, writes the full exchange under its output directory,
assumes Kotlin/Android in its system message and **applies** recognized FILE or EDIT blocks.
Context paths supply inputs only. An EDIT checks a unique match. A FILE can replace a file.
It has no delete operation. An isolated branch alone cannot enforce path boundaries.

1. Check `ollama list` locally for the approved [historical tag](../briefs/README.md) `qwen4:35b-a3b` and record its digest.
   Always pass `--model`. Never pull, switch to a cloud service or silently use the default if absent.
   Continue frontier-owned planning, setup and verification. Mark model-authored work pending if unavailable.
2. Complete [02](./build-plan.okf.md#wu-02) before delegating writes. Add tested Kotlin-common and Swift profiles, exact canonical path restrictions,
   dry-run review, unchanged-base checks and whole-response rejection on invalid paths or edits. Exercise with synthetic saved answers via `--answer`,
   no inference required. Never ask the current Android prompt to generate Swift.
3. Use a dedicated clean worktree plus a write-restricted sandbox. Supply only the minimal reviewed files and excerpts.
   The exchange directory must be private, per round and outside Git. No device logs, private URLs, credentials, prompts from users, signing files,
   local properties or external transcripts. Keep code and fixture inputs synthetic where possible. Filter any runner output before retaining evidence.
4. Calibrate on a tiny Kotlin rule and Swift test separately. Require successful compilation on the intended host and review for inferred or invented APIs.
   A Windows model host can draft Swift. Transfer the reviewed commit to a Mac by Git and run Xcode there. No exposed inference port or unreviewed code on a signing machine.

## Ticket loop

```mermaid
flowchart LR
    P["Frontier commits plan and cases"] --> R["Qwen test brief"]
    R --> T{"Frontier sees intended failure?"}
    T -- no --> R
    T -- yes --> C["Commit test and freeze it"]
    C --> Q["Qwen implementation brief"]
    Q --> V{"Review, builds and contract checks"}
    V -- focused defect --> Q
    V -- unsafe or blocked --> F["Frontier splits or fixes"]
    F --> V
    V -- pass --> D["Device evidence and owner review"]
```

1. Recheck the working tree. Record base SHA, dependencies, one criterion and decision, input and output paths, test command and negative control.
   Commit the repository plan entry for code work and its matching iOS ticket before any code. Keep concurrent edits out of the diff.
2. Commit `specs/briefs/<ticket>/brief-test.md`. Ask for tests only. Check the assertion independently, run it and confirm the intended red.
   A broken build environment or missing SDK is a blocker. Commit the test separately with the observed failure and its SHA.
3. Write `brief.md` for the implementation against that red commit. Provide the test as read-only context. Review the proposed patch before applying.
   Compare all changed and new files with the allowlist, verify frozen tests and fixtures against the red commit, inspect error paths and run the focused test.
4. On a defect, send one small `feedback-N.md` with safe diagnostics, expected vs actual, permitted paths and a reproducer. Use `--feedback` with current files and a fresh output directory.
   After two unsuccessful repair rounds, split the ticket or let the frontier model fix it directly. Record actual authorship. Never design to a weakened test.
5. Run the [full relevant matrix](./live-ops.okf.md#build), inspect the staged diff, commit green, then refactor separately if needed.
   Store a sanitized handoff in the [evidence map](./evidence-map.okf.md#record). A Mac or phone check left open stays pending. Only an owner can merge.

## Example dispatch for IOS-04A

The runner supports these options now. IOS-04A itself is deferred to [IOS-WU-13](./build-plan.okf.md#wu-13), so use this as a pattern.
Run from the isolated repository root. Set `PRIVATE_RUNS` to a private folder outside it.

```sh
python3 scripts/qwen/run_ticket.py . specs/briefs/IOS-04A/brief-test.md "$PRIVATE_RUNS/04a-red" \
  --model qwen4:35b-a3b --profile android --dry-run \
  --allow app/src/test/java/app/recall/pods/SharedRetentionTest.kt -- \
  app/src/test/java/app/recall/pods/RetentionTest.kt \
  app/src/test/java/app/recall/pods/ArchitectureTest.kt \
  app/src/main/java/app/recall/pods/policy/Retention.kt
```

Review and replay the exact answer through the guarded runner with `--answer "$PRIVATE_RUNS/04a-red/answer.txt"` instead of `--dry-run`.
Verify no source changed since review. Only after [the red test](../briefs/IOS-04A/brief-test.md) is committed, run [the implementation brief](../briefs/IOS-04A/brief.md)
with `--profile common`, two `--allow` entries for the destination files, both originals and the frozen test as context.
Use new output directories for previews and replays. Handle source removal manually as described in that brief.
For [IOS-04B](../briefs/IOS-04B/brief-test.md), repeat the two-pass process with the Swift profile,
one output file per round and the actual generated API excerpt as context. Use Xcode to verify both passes.

## Restart instruction for the frontier model

> Read AGENTS.md, both module cards, the iOS evidence map and build plan. Compare the checkout with the recorded base.
> Take the first ready unit and name the criterion, gate, test host and files. Keep Qwen 4 on one brief at a time.
> Verify its work independently. Record the first unresolved check and the next safe step without claiming unobserved results.
