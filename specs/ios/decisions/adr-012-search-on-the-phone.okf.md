---
type: decision
title: "Recall Pods for iOS — IOS-ADR-012 · Search saved text on the phone"
description: "Keyword search reads transcripts and show notes on the phone. No AI, no index and no query leaves the phone."
resource: "../index.md"
tags:
  - ios
  - decision
aidlc:
  module_code: "IOS"
  phase: "architecture"
  status: "proposed"
  decision_id: "IOS-ADR-012"
  date: "2026-12-27"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-27T20:00:00Z"
sources:
  - resource: "../product-spec.okf.md"
    description: "IOS-REQ-05"
  - resource: "../data-schema.okf.md"
    description: "Tables and differences"
---

# IOS-ADR-012 · Search saved text on the phone

**Proposed** on 27 December 2026 for tickets 08A–D of [IOS-WU-08](../build-plan.okf.md#wu-08).

## Decision

1. **Ranking is Android's** ([POD-ADR-003](../../decisions/adr-003-bm25-search.okf.md)): BM25 over pieces of about 1,200 characters, read 2,000 at a time. Both apps pass `contracts/v1/transcript.json` and `contracts/v1/search.json`. At most five passages are shown.
2. **The rules live in `RecallLibrary`,** because BM25 needs a logarithm and `RecallRules` imports nothing.
3. **An episode becomes searchable when its audio is on the phone.** Its text stays after the audio is removed, and goes when the show is unfollowed.
4. **The publisher's transcript is preferred, show notes are the fallback,** and each result says which it is. A transcript is fetched over HTTPS, at most 8 MiB, under the same Wi-Fi rule as audio. Show notes are searchable at once, so waiting for Wi-Fi hides nothing.
5. **A failed transcript is tried again the next time the app opens.** Waiting for the network isn't a failure. JSON and HTML transcripts aren't supported yet, so those episodes use show notes.
6. **A result is a snapshot with a text revision.** Results whose episode is gone or whose text changed are dropped, and are checked again before playing.
7. **Searching starts only when the listener asks.** The question is never saved, logged or sent.

## Consequences

- Search works offline and without AI, but different wording can find nothing.
- Time grows with the library. The 50,000-piece target needs a real iPhone.
- A piece can start about a minute before the matching words. The result shows the words around the match.
- Finding new podcasts by name sends words to Apple. It is a separate ticket, 08E.
