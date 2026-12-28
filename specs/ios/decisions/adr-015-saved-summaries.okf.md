---
type: decision
title: "Recall Pods for iOS — IOS-ADR-015 · Summaries from the chosen server"
description: "A summary needs a tap, uses up to six parts of one episode's text and replaces the saved one only when it is complete."
resource: "../index.md"
tags:
  - ios
  - decision
aidlc:
  module_code: "IOS"
  phase: "architecture"
  status: "accepted"
  decision_id: "IOS-ADR-015"
  date: "2026-12-28"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-28T04:30:00Z"
sources:
  - resource: "./adr-014-one-answer-server.okf.md"
    description: "The connection that summaries share"
  - resource: "../product-spec.okf.md"
    description: "IOS-REQ-04 and 09"
---

# IOS-ADR-015 · Summaries from the chosen server

**Accepted** by the owner on 28 December 2026. Proposed on 28 December 2026 for ticket 09E of [IOS-WU-09](../build-plan.okf.md#wu-09).

## Decision

1. **The same server and the same consent screen** as [answers](./adr-014-one-answer-server.okf.md). That screen now also names summaries. No build with the older text has reached testers, so nobody has to agree again.
2. **Every summary needs its own tap,** next to the server's name and what the text is: a transcript, or show notes when there is no transcript. Without text there is no button.
3. **What is sent:** the episode's title and at most six parts of its text, spread from beginning to end. Long episodes take up to seven requests: one for each part and one that joins them. Never audio, links or show names.
4. **One summary at a time.** Starting another stops the first. The listener may leave the episode's page meanwhile, but not the app.
5. **One write at the end.** It happens only if the last reply is complete, and the episode and its text are still the same. Stop, failure, a changed server or new text keeps the old summary. Late text is dropped.
6. **A saved summary stays** when AI is turned off, the audio is removed or a transcript arrives later. It goes when the show is unfollowed.

## Consequences

- The `summary` column exists since schema version 1, so the schema doesn't change.
- Splitting, prompts and joining follow Android. Both apps pass the same cases in `contracts/v1/summary.json`.
- The app doesn't record whether a saved summary was made from a transcript or show notes.
- A long episode can take minutes on a slow server, and leaving the app stops it.
