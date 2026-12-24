---
type: decision
title: "POD-ADR-003: Keyword search without embeddings"
description: "Keyword search without embeddings."
resource: "../../app/src/main/java/app/recall/pods/"
tags:
  - decision
  - adr
aidlc:
  module_code: "POD"
  phase: "architecture"
  status: "accepted"
  decision_id: "POD-ADR-003"
  date: "2026-10-06"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-24T18:01:00Z"
sources:
  - resource: "../evidence-map.okf.md"
    description: "Evidence"
  - resource: "../solution-design.okf.md"
    description: "Architecture"
---

# <a id="adr-003"></a>`POD-ADR-003`: Keyword search without embeddings

* **Status:** `accepted`
* **Decided:** 2026-10-06 (`237e881`; paging added 2026-12-22 in `8366d61`)
* **Record:** Reconstructed on 2026-12-24 from the code and commits

## Context
Ask needs a few relevant excerpts from text on the phone, on every device, before any AI model is installed.

## Options
1. **Chosen:** BM25 in Kotlin over chunks of about 1,200 characters
2. SQLite FTS5. Planned as phase 4 in PLAN.md
3. Embeddings combined with keyword search. Also phase 4

*Options taken from the plan, the earlier code or the commit. Others may have been considered and not recorded.*

## Decision
BM25 needs no index, model or native library. The first version loaded every chunk and froze the screen in large libraries. Now chunks are read 2,000 at a time and only matching scores are kept.

## Consequences
* `+` Works offline on every supported phone, with ranking that can be unit-tested
* `+` 50,000 chunks took about 1.5 s in an emulator debug build
* `-` Different wording can find nothing
* `-` Every question reads all text, so time grows with the library
* `-` Words are `a`–`z` and digits only

## <a id="const-adr-003-01"></a>Rules for changes
- **MUST:** Read chunks in pages, off the main thread.
- **MUST NOT:** Load the whole `chunks` table into memory.
- **Checked by:** [`POD-TC-05`](../test-spec.okf.md#tc-05)
