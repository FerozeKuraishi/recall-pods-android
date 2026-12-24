---
type: decision
title: "POD-ADR-007: Each AI job stays on one backend, and keys stay with their server"
description: "Each AI job stays on one backend, and keys stay with their server."
resource: "../../app/src/main/java/app/recall/pods/"
tags:
  - decision
  - adr
aidlc:
  module_code: "POD"
  phase: "architecture"
  status: "accepted"
  decision_id: "POD-ADR-007"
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

# <a id="adr-007"></a>`POD-ADR-007`: Each AI job stays on one backend, and keys stay with their server

* **Status:** `accepted`
* **Decided:** 2026-12-21 (`b08d534`)
* **Record:** Reconstructed on 2026-12-24 from the code and commits

## Context
A long summary makes several model calls. If the listener changed servers midway, later parts and the API key could go to the new address. A redirect could do the same.

## Options
1. **Chosen:** fix the backend when the job starts, stop if settings change, and tie each key to an origin
2. Read the settings before every call, as before

*Options taken from the plan, the earlier code or the commit. Others may have been considered and not recorded.*

## Decision
`AiRuntime.session()` copies the server settings and remembers a settings counter. Each call and each streamed value checks the counter. A key is stored with its scheme, host and port, and sent only there. Redirects are off.

## Consequences
* `+` Episode text from one job never reaches two servers
* `+` A key saved before this rule is never sent; the listener enters it again
* `-` Any AI settings change stops the current job, even an unrelated one
* `-` Changing a port means entering the key again

## <a id="const-adr-007-01"></a>Rules for changes
- **MUST:** Get one session per job and send through `ServerPolicy.target`.
- **MUST NOT:** Turn on redirects for model or report requests.
- **Checked by:** [`POD-TC-09`](../test-spec.okf.md#tc-09)
