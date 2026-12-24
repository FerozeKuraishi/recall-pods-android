---
type: decision
title: "POD-ADR-001: One AI interface, three runtimes"
description: "One AI interface, three runtimes."
resource: "../../app/src/main/java/app/recall/pods/"
tags:
  - decision
  - adr
aidlc:
  module_code: "POD"
  phase: "architecture"
  status: "accepted"
  decision_id: "POD-ADR-001"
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

# <a id="adr-001"></a>`POD-ADR-001`: One AI interface, three runtimes

* **Status:** `accepted`
* **Decided:** 2026-12-21 (`a3dd558`)
* **Record:** Reconstructed on 2026-12-24 from the code and commits

## Context
The prototype called one hardcoded Gemma model directly. Phones differ in memory, chips and built-in AI, and some listeners run models on their own computer.

## Options
1. **Chosen:** one `LlmBackend` interface with LiteRT-LM, Gemini Nano and an OpenAI-compatible server
2. Keep the single built-in model
3. Add llama.cpp for GGUF files as well. Planned as phase 2 in PLAN.md and not built

*Options taken from the plan, the earlier code or the commit. Others may have been considered and not recorded.*

## Decision
Ask, summaries and search rewording use only `LlmBackend`. `AiRuntime` picks the backend from the chosen `ModelSpec`. Streams return the whole answer so far, so screens don't have to join pieces.

## Consequences
* `+` A new model is a catalog entry; a new runtime is one class
* `+` AI features can be tested against a fake local server
* `-` Each runtime hides different limits, such as context size and sampling
* `-` Three runtimes need testing on real phones

## <a id="const-adr-001-01"></a>Rules for changes
- **MUST:** Reach a model through `AiRuntime` and `LlmBackend`.
- **MUST NOT:** Import a vendor SDK outside its backend class.
- **Checked by:** [`POD-TC-06`](../test-spec.okf.md#tc-06) and review
