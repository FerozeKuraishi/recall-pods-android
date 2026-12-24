---
type: workflow
title: "Recall Pods — AIDLC Workflow and State"
description: "How work moves from a written spec through a local model, review and checks to a release, and where the project stands."
resource: "."
tags:
  - aidlc
  - workflow
aidlc:
  current_phase: "test"
  governance_mode: "human-gated"
  adoption_profile: "full"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-24T18:01:00Z"
sources:
  - resource: "./index.md"
    description: "Navigation index"
  - resource: "./evidence-map.okf.md"
    description: "Commits, authorship and gaps"
---

# Recall Pods — AIDLC Workflow and State

## 1. State

| Module | Path | Profile | Phase | Status |
| :--- | :--- | :--- | :--- | :--- |
| `POD` | [`app/`](../app/) | `full` | `test` | 0.1.3 built. Draft in Play Console, production inactive |

The app is one Gradle module whose features cross packages, so its specs sit together in `specs/` instead
of beside each package. This is the one intended difference from the
[OKF templates](https://github.com/FerozeKuraishi/okf-specs).

## 2. The loop

```mermaid
flowchart LR
    Spec["Spec or ticket<br/>acceptance criteria"] --> Brief["Brief<br/>rules, files, edge cases"]
    Brief --> Red["Failing test<br/>committed first"]
    Red --> Draft["Local model writes code<br/>qwen4 in Ollama"]
    Draft --> Review{"Review the diff,<br/>build and test"}
    Review -- "problems" --> Feedback["Written feedback<br/>or a direct fix"]
    Feedback --> Draft
    Review -- "passes" --> Device["Emulator checks<br/>made-up feeds"]
    Device --> PR["Pull request<br/>checks and what wasn't tested"]
    PR --> Gate{"Owner merges"}
    Gate --> Spec
```

This loop ran for tickets L1–L4, N1–N4, G1, G2 and G4 on 2026-12-23, without the failing test first. That step
starts with `POD-WU-15`; see the [TDD plan](./tdd-plan.okf.md). Read the
[briefs](./briefs/README.md) and [who wrote what](./evidence-map.okf.md#4-who-wrote-what).

## 3. How the process developed

| When | How work was specified |
| :--- | :--- |
| 2026-10-06 | Prototype first, no written spec |
| 2026-12-20 to 12-21 | UX tickets with pass conditions, committed before the redesign |
| 2026-12-21 to 12-22 | Release fixes R1–R5 and follow-ups, from a review |
| 2026-12-22 to 12-23 | Release plan committed first, then one brief, commit and review per ticket |
| 2026-12-24 | OKF specs reconstructed from the code and history. New work starts from them |

## 4. Rules

- The spec or work unit is committed first, then a failing test, then the code.
- Only the owner merges, changes Play Console or approves a release.
- A document says when something wasn't tested. The [evidence map](./evidence-map.okf.md#5-gaps) lists open gaps.
- Ids start with `POD-`: `REQ`, `AC`, `NFR`, `ADR`, `TD`, `TBL`, `EP`, `WU`, `GATE`, `TC`, `RUNBOOK`.
