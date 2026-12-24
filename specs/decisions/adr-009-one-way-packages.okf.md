---
type: decision
title: "POD-ADR-009: Packages depend in one direction"
description: "Packages depend in one direction."
resource: "../../app/src/main/java/app/recall/pods/"
tags:
  - decision
  - adr
aidlc:
  module_code: "POD"
  phase: "architecture"
  status: "proposed"
  decision_id: "POD-ADR-009"
  date: "2026-12-24"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-24T18:01:00Z"
sources:
  - resource: "../evidence-map.okf.md"
    description: "Evidence"
  - resource: "../solution-design.okf.md"
    description: "Architecture"
---

# <a id="adr-009"></a>`POD-ADR-009`: Packages depend in one direction

* **Status:** `accepted`
* **Decided:** 2026-12-24 (`POD-WU-15`, `359952b`)
* **Record:** Written before the code on 2026-12-24

## Context
`ai` and `data` imported each other, `data` and `play` imported each other, and `diag` closed a longer loop. See [`POD-TD-01`](../tech-debt.okf.md#td-01). Nothing in the build prevented more loops.

## Options
1. **Chosen:** move three helpers down and test the direction of imports
2. Split the app into Gradle modules now. Stronger, but impossible until the loops are gone
3. Leave it and rely on review

*Options considered on 2026-12-24.*

## Decision
The allowed direction is `ui` → `work` → `ai` → `data` → `diag` → `feed` → `policy` and `model`. `play` sits beside `ai`: `ui` may use it, and it may use `data` and the layers below. Transcript parsing moves from `ai` to `feed`. `PlaybackFiles` moves from `play` to `policy`. The email check moves to `policy`, and `RecallApp` gives the log a way to get the model name.

## Consequences
* `+` Packages can become Gradle modules later
* `+` A new loop fails a unit test
* `-` Files move, so older links and `git blame` need one more step
* `-` The test reads import lines, so it can't see reflection

## <a id="const-adr-009-01"></a>Rules for changes
- **MUST:** Keep `ArchitectureTest` passing.
- **MUST NOT:** Add an exception to it without a new decision record.
- **Checked by:** `ArchitectureTest`, in every pull request
