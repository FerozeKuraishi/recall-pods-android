---
type: decision
title: "Recall Pods for iOS — IOS-ADR-014 · Answers from one chosen server"
description: "AI is off until the listener connects an HTTPS server. Each answer needs a tap, uses the passages found on the phone and is never saved."
resource: "../index.md"
tags:
  - ios
  - decision
aidlc:
  module_code: "IOS"
  phase: "architecture"
  status: "accepted"
  decision_id: "IOS-ADR-014"
  date: "2026-12-27"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-27T23:30:00Z"
sources:
  - resource: "./adr-004-optional-ai.okf.md"
    description: "Optional AI with explicit consent"
  - resource: "../product-spec.okf.md"
    description: "IOS-REQ-05, 06 and 09"
---

# IOS-ADR-014 · Answers from one chosen server

**Accepted** by the owner on 28 December 2026. Proposed on 27 December 2026 for tickets 09A–09D of [IOS-WU-09](../build-plan.okf.md#wu-09). It fills in [ADR-004](./adr-004-optional-ai.okf.md).

## Decision

1. **Search comes first and stays on the phone.** An answer is offered only below a question that found something. No match means no request.
2. **Two approvals.** Connecting a server shows what it will receive. After that, every answer needs its own tap, next to the server's name.
3. **What is sent:** the question, and for at most five passages the episode title and the text around the passage. Never audio, links, show names or the rest of the library.
4. **HTTPS only, also at home.** Android allows plain HTTP on the home network. The iPhone app doesn't, so App Transport Security stays on. A home server needs a certificate that the iPhone trusts.
5. **Any server with the common chat interface** (`/v1/chat/completions`), such as Ollama or llama.cpp behind HTTPS. A pasted address may end in `/v1`. All redirects are refused.
6. **The key is kept in the Keychain,** on this device only, under the exact scheme, host and port it was typed for. It is never in the database. The database remembers that a key is needed, so a restored phone asks for it again and doesn't send requests without it.
7. **A leftover key is no permission.** Keychain items survive deleting the app. When no server is connected at launch, all saved keys are deleted.
8. **Any change stops the running answer.** So do a new search, Stop, leaving the app and a passage that is gone. Late text is dropped. Nothing is retried elsewhere.
9. **Only a complete answer counts.** The server must say it finished. An answer cut short by a length limit or a lost connection is shown as failed.
10. **Answers aren't saved.** They are marked as AI-written and possibly wrong, and their numbers match the passages below.

## Consequences

- Without a server the app works as before.
- Prompts and the cleaning of replies follow Android. Both apps pass the same cases in `contracts/v1/answer.json`.
- A first connection to a server at home shows the iOS local network question. Denying it looks like an unreachable server, so the message mentions it.
- Summaries and reports of bad answers use the same connection and come in 09E and 09F. The app must not go to testers with AI before reports exist.
