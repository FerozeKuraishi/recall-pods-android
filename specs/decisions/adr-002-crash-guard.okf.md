---
type: decision
title: "POD-ADR-002: Detect native crashes with a saved marker"
description: "Detect native crashes with a saved marker."
resource: "../../app/src/main/java/app/recall/pods/"
tags:
  - decision
  - adr
aidlc:
  module_code: "POD"
  phase: "architecture"
  status: "accepted"
  decision_id: "POD-ADR-002"
  date: "2026-12-21"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-24T18:01:00Z"
sources:
  - resource: "../evidence-map.okf.md"
    description: "Evidence"
  - resource: "../solution-design.okf.md"
    description: "Architecture"
---

# <a id="adr-002"></a>`POD-ADR-002`: Detect native crashes with a saved marker

* **Status:** `accepted`
* **Decided:** 2026-12-21 (`a3dd558`, refined in `8366d61` and `ef8e698`)
* **Record:** Reconstructed on 2026-12-24 from the code and commits

## Context
Starting a model on a GPU or NPU can crash inside native code. Kotlin can't catch that, and trying again on every launch would trap the app in a crash loop.

## Options
1. **Chosen:** save a marker before each start and check it on the next launch
2. CPU only, which is safer but slower
3. Catch exceptions, which doesn't see native crashes

*Options taken from the plan, the earlier code or the commit. Others may have been considered and not recorded.*

## Decision
The marker is written with `commit()` so it survives the process dying. On the next launch, Android's exit reason tells a crash or freeze from a normal close. A crash turns off that accelerator, or that exact file when it was on the CPU. An app update clears the list.

## Consequences
* `+` At most one crash for each accelerator or file, per app version
* `+` A replaced model file gets a new try
* `-` An unknown exit reason counts as a crash, so a working accelerator can be skipped
* `-` The guard must be created once per process. A second one would mistake a start in progress for a crash

## <a id="const-adr-002-01"></a>Rules for changes
- **MUST:** Call `beginInit` before native code and `markSuccess` or `markFailed` after it.
- **MUST NOT:** Create a `CrashGuard` outside `AiRuntime.crashGuard()`.
- **Checked by:** [`POD-TC-13`](../test-spec.okf.md#tc-13)
