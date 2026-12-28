---
type: decision
title: "Recall Pods for iOS — IOS-ADR-016 · Reports the listener sends"
description: "A report of a bad AI answer is shown in full, then emailed, shared or copied by the listener. The app sends nothing itself."
resource: "../index.md"
tags:
  - ios
  - decision
aidlc:
  module_code: "IOS"
  phase: "architecture"
  status: "accepted"
  decision_id: "IOS-ADR-016"
  date: "2026-12-28"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-28T12:30:00Z"
sources:
  - resource: "../product-spec.okf.md"
    description: "IOS-REQ-11"
  - resource: "../interface-contract.okf.md"
    description: "IOS-EP-08"
---

# IOS-ADR-016 · Reports the listener sends

**Accepted** by the owner on 28 December 2026. Proposed the same day for ticket 09F of [IOS-WU-09](../build-plan.okf.md#wu-09). The owner was told points 1–4 and chose the support address.

## Decision

1. **Every finished answer and saved summary can be reported,** also while AI is off. Unfinished text can't.
2. **Six fields, as on Android:** type, reason, note, AI text, model and app version. The question, episode, show and server address are not added. The screen warns that the AI text can repeat private words.
3. **The listener sees the whole report first,** and emails, shares or copies exactly that text. The AI text is the one that was on the screen when Report was tapped.
4. **The app never says that a report was sent.** An open email draft is only a draft. Automatic HTTPS delivery is not built, so its part of [TC-11](../test-spec.okf.md#tc-11) doesn't apply yet.
5. **The support address is a build setting,** `RECALL_SUPPORT_EMAIL`. Its default is the public one in the privacy policy. Without an address, sharing and copying remain.
6. **The model is saved with each summary** in a new column, `summary_model`. For an older summary the report says "Not recorded".

## Consequences

- Android names the model that is selected when a summary is reported, which can be another one. The iPhone app differs on purpose.
- Both apps write the same subject and text. They pass the same cases in `contracts/v1/report.json`.
- The draft opens in the listener's default email app through a `mailto` link. An app may cut a very long one short, so copying stays available.
