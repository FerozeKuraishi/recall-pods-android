---
type: decision
title: "POD-ADR-005: One network decision, rechecked during transfers"
description: "One network decision, rechecked during transfers."
resource: "../../app/src/main/java/app/recall/pods/"
tags:
  - decision
  - adr
aidlc:
  module_code: "POD"
  phase: "architecture"
  status: "accepted"
  decision_id: "POD-ADR-005"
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

# <a id="adr-005"></a>`POD-ADR-005`: One network decision, rechecked during transfers

* **Status:** `accepted`
* **Decided:** 2026-12-23 (`030614d`, `003f246`)
* **Record:** Reconstructed on 2026-12-24 from the code and commits

## Context
"Wi-Fi only" checked just whether the network was metered, once per batch. Unmetered mobile data passed, a failed check counted as allowed, and a transfer kept going after Wi-Fi was lost.

## Options
1. **Chosen:** one pure decision, plus a gate that repeats it during the transfer
2. Rely on WorkManager's `UNMETERED` constraint, which doesn't mean Wi-Fi
3. Check once before each batch, as before

*Options taken from the plan, the earlier code or the commit. Others may have been considered and not recorded.*

## Decision
`DownloadPolicy.decide` turns network facts and the setting into allowed, wait for Wi-Fi or wait for a connection. `DownloadGate` repeats it before each file and about once a second while bytes arrive. Unknown means wait.

## Consequences
* `+` The whole rule table is unit-tested without Android
* `+` A model download keeps its partial file and doesn't use up its retries while waiting
* `-` The gate runs when bytes arrive, so a stalled transfer isn't checked until then
* `-` Ethernet waits too, unless any network is allowed

## <a id="const-adr-005-01"></a>Rules for changes
- **MUST:** Use a `DownloadGate` for every offline download.
- **MUST NOT:** Count a policy pause as a failure.
- **Checked by:** [`POD-TC-08`](../test-spec.okf.md#tc-08)
