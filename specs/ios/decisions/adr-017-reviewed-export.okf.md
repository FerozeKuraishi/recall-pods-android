---
type: decision
title: "Recall Pods for iOS — IOS-ADR-017 · Export the listener reviews"
description: "The listener picks the shows, sees what the file holds, and saves it where they choose. Possibly private feeds start left out."
resource: "../index.md"
tags:
  - ios
  - decision
aidlc:
  module_code: "IOS"
  phase: "architecture"
  status: "accepted"
  decision_id: "IOS-ADR-017"
  date: "2026-12-28"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-28T23:30:00Z"
sources:
  - resource: "../product-spec.okf.md"
    description: "IOS-REQ-12"
  - resource: "../data-schema.okf.md"
    description: "Portable snapshot"
---

# IOS-ADR-017 · Export the listener reviews

**Accepted** by the owner. Proposed on 28 December 2026 for ticket 10A of [IOS-WU-10](../build-plan.okf.md#wu-10).

## Decision

1. **The file is the [portable snapshot](../data-schema.okf.md#export), version 1,** readable JSON. It adds one optional field, `summaryModel`, so a restored summary can still be reported with its model.
2. **The listener picks the shows.** The screen says what the file holds and what it leaves out, before anything is saved.
3. **A feed address that may be private starts unticked,** with the reason. That is an address with a query, or with a long run of letters and digits or a long hex number in its path. The same goes for an episode ID that is really its audio address. This is a guess: it flags some public feeds and can miss a private one, so the screen warns about that too.
4. **An address with a user name or password in it is never exported.** Such a show can't be ticked. Such an episode is left out and counted.
5. **iOS saves the file where the listener chooses.** The app keeps the file in memory and writes no copy of its own. Cancelling saves nothing.
6. **There is no import yet.** The screen says so. An independent Python reader proves that the file is enough to rebuild the library.

## Consequences

- Downloads, transcripts, keys and the AI server are not in the file. After a future import they must be fetched or entered again.
- Titles, episode IDs and summaries can hold private words that no rule can find. The warning covers them.
- Android can adopt the same format. Its export is separate work.
