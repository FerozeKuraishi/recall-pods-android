---
type: decision
title: "POD-ADR-004: Never reuse show or episode ids"
description: "Never reuse show or episode ids."
resource: "../../app/src/main/java/app/recall/pods/"
tags:
  - decision
  - adr
aidlc:
  module_code: "POD"
  phase: "architecture"
  status: "accepted"
  decision_id: "POD-ADR-004"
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

# <a id="adr-004"></a>`POD-ADR-004`: Never reuse show or episode ids

* **Status:** `accepted`
* **Decided:** 2026-12-21 (`312ff04`)
* **Record:** Reconstructed on 2026-12-24 from the code and commits

## Context
SQLite can give a new row the id of a deleted one. The player, saved answers, summaries and audio file names all point to an episode by id, so a reused id could show one show's data under another.

## Options
1. **Chosen:** a counter table that remembers the highest id ever used
2. Leave ids to SQLite, as before
3. SQLite `AUTOINCREMENT`. Not recorded as considered; it would also have prevented reuse

*Options taken from the plan, the earlier code or the commit. Others may have been considered and not recorded.*

## Decision
`id_counters` stores the last id for shows and episodes. A new id is above both the counter and the table's highest id. Summaries also check the show and GUID before saving.

## Consequences
* `+` Old references find nothing, never the wrong episode
* `+` The upgrade keeps every existing id
* `-` Every insert has to go through `insertWithNewId`
* `-` Ids deleted before version 4 can only be guessed from leftover files

## <a id="const-adr-004-01"></a>Rules for changes
- **MUST:** Insert shows and episodes with `insertWithNewId`.
- **MUST NOT:** Reset or lower a counter.
- **Checked by:** [`POD-TC-12`](../test-spec.okf.md#tc-12)
