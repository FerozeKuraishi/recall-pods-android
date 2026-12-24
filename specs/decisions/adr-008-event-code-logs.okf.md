---
type: decision
title: "POD-ADR-008: Logs hold event codes, never free text"
description: "Logs hold event codes, never free text."
resource: "../../app/src/main/java/app/recall/pods/"
tags:
  - decision
  - adr
aidlc:
  module_code: "POD"
  phase: "architecture"
  status: "accepted"
  decision_id: "POD-ADR-008"
  date: "2026-12-23"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-24T18:01:00Z"
sources:
  - resource: "../evidence-map.okf.md"
    description: "Evidence"
  - resource: "../solution-design.okf.md"
    description: "Architecture"
---

# <a id="adr-008"></a>`POD-ADR-008`: Logs hold event codes, never free text

* **Status:** `accepted`
* **Decided:** 2026-12-23 (`c089f4f`, `8c9be83`)
* **Record:** Reconstructed on 2026-12-24 from the code and commits

## Context
The first log stored messages and full stack traces, then tried to remove secrets with patterns. Search words, titles and private feed links still got through.

## Options
1. **Chosen:** allow only known-safe fields
2. Add more patterns to remove private text, as the first version did
3. Keep no log

*Options taken from the plan, the earlier code or the commit. Others may have been considered and not recorded.*

## Decision
An entry has a time, component, fixed event code, error class names, a status number and app stack frames. Text that isn't a valid code becomes `invalid_event`. Error messages are never read. Logs in the old format are deleted once.

## Consequences
* `+` A new caller can't leak text by accident
* `+` The listener can read the whole report before sharing it
* `-` Some problems are harder to diagnose without the message
* `-` Each new failure needs its own code

## <a id="const-adr-008-01"></a>Rules for changes
- **MUST:** Record a fixed code from the calling code.
- **MUST NOT:** Pass titles, links, search words or `error.message` to the log.
- **Checked by:** [`POD-TC-10`](../test-spec.okf.md#tc-10)
