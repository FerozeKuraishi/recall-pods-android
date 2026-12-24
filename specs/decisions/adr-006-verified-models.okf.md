---
type: decision
title: "POD-ADR-006: Pinned and checked model files"
description: "Pinned and checked model files."
resource: "../../app/src/main/java/app/recall/pods/"
tags:
  - decision
  - adr
aidlc:
  module_code: "POD"
  phase: "architecture"
  status: "accepted"
  decision_id: "POD-ADR-006"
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

# <a id="adr-006"></a>`POD-ADR-006`: Pinned and checked model files

* **Status:** `accepted`
* **Decided:** 2026-12-21 (`a3dd558`, extended in `2803db1`)
* **Record:** Reconstructed on 2026-12-24 from the code and commits

## Context
Model files are 0.5 to 3.5 GB, come from another company's site, and are opened by native code. A branch link can change, and a long download can be cut off.

## Options
1. **Chosen:** pin a revision and check SHA-256 before the file gets its final name
2. Trust HTTPS and the file size
3. Ship a model inside the app, which makes it far larger

*Options taken from the plan, the earlier code or the commit. Others may have been considered and not recorded.*

## Decision
The catalog stores a fixed revision, size and SHA-256. Downloads go to a `.part` file, which is hashed and then renamed. A `.verified` marker records the hash, size and time. An imported file never gets one, even with the same name.

## Consequences
* `+` A changed or damaged download never becomes a usable model
* `+` An unchecked file gets a different error message from a checked one
* `-` Updating a model needs an app release
* `-` Checking a large file takes time after the download
* `-` The file isn't hashed again on each start; the marker relies on size and time

## <a id="const-adr-006-01"></a>Rules for changes
- **MUST:** Change the revision, `sizeBytes` and `sha256` together.
- **MUST NOT:** Point a download at a branch such as `main`.
- **Checked by:** [`POD-TC-07`](../test-spec.okf.md#tc-07)
