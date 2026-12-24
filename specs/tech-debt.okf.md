---
type: tech-debt
title: "Recall Pods — Technical Debt"
description: "Known compromises, what they cost and when to fix them."
resource: "../app/src/main/java/app/recall/pods/"
tags:
  - tech-debt
aidlc:
  module_code: "POD"
  phase: "architecture"
  status: "active"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-24T18:01:00Z"
sources:
  - resource: "./solution-design.okf.md"
    description: "Architecture"
  - resource: "./evidence-map.okf.md"
    description: "Code, test and commit evidence"
---

# Recall Pods — Technical Debt

Found by reading the code at `9fc78b0`. Unless a source is named, the reason wasn't recorded when the code was written.

## 1. Active

### <a id="td-01"></a>`POD-TD-01`: Packages import each other
* **Status:** `active` · **Severity:** `medium`
* **Where:** `ai` ↔ `data`, `data` ↔ `play`, and `data` → `diag` → `ai` → `data`
* **Why it exists:** Shared helpers sit in the package that first needed them: `Transcripts` in `ai`, `PlaybackFiles` in `play`, the model name and email check in `ai`
* **Cost of keeping it:** None of these packages can become its own module or be tested alone
* **Until it's fixed:** Don't add another import from a lower package to a higher one
* **Fix when:** Now. [`POD-WU-15`](./build-plan.okf.md#wu-15)

### <a id="td-02"></a>`POD-TD-02`: Two very large UI files
* **Status:** `active` · **Severity:** `medium`
* **Where:** `ui/Screens.kt` (1,062 lines) and `ui/AppViewModel.kt` (896 lines)
* **Why it exists:** Not recorded
* **Cost of keeping it:** Unrelated tickets change the same files, so they have to run one after another
* **Until it's fixed:** Put new logic in a small pure helper with tests, as `ModelActions` does
* **Fix when:** The next feature that adds a screen

### <a id="td-03"></a>`POD-TD-03`: No automated tests for screens, database or sync
* **Status:** `active` · **Severity:** `high`
* **Where:** `ui/`, `data/`
* **Why it exists:** Checks were done by hand on an emulator
* **Cost of keeping it:** The snackbar bug fixed in #10 hid every message, and no test noticed
* **Until it's fixed:** List manual checks and untested cases in each PR
* **Fix when:** Before production access

### <a id="td-04"></a>`POD-TD-04`: Unencrypted HTTP is allowed for the whole app
* **Status:** `active` · **Severity:** `medium`
* **Where:** `res/xml/network_security_config.xml`
* **Why it exists:** Some podcast hosts still serve audio and art over `http://`
* **Cost of keeping it:** Android can't block an accidental `http://` request
* **Until it's fixed:** Server, report and token code must check `https://` themselves, as they do now
* **Fix when:** If media can be limited to a separate path

### <a id="td-05"></a>`POD-TD-05`: Search matches words, not meaning
* **Status:** `active` · **Severity:** `low`
* **Where:** `ai/Transcripts.kt` (`Bm25`)
* **Why it exists:** [`POD-ADR-003`](./decisions/adr-003-bm25-search.okf.md)
* **Cost of keeping it:** A question worded differently from the episode can find nothing. Only `a`–`z` and digits count as words, so other scripts aren't searchable
* **Until it's fixed:** Don't promise search in every language
* **Fix when:** Testers report missed answers, or a non-English release

### <a id="td-06"></a>`POD-TD-06`: Most episodes have no transcript
* **Status:** `active` · **Severity:** `medium`
* **Where:** `data/Sync.kt` (`indexText`)
* **Why it exists:** Few feeds publish one, and speech-to-text isn't built
* **Cost of keeping it:** Ask and summaries often work from show notes only
* **Until it's fixed:** Always show which text was used
* **Fix when:** Planned as phase 3 in [PLAN.md](./history/PLAN.md)

## 2. Resolved

| Debt | Fixed in |
| :--- | :--- |
| Every search loaded all text into memory and froze the screen | `8366d61` / #4 |
| A deleted show's ids could be reused | `312ff04` / #3 |
| Logs held free text | `c089f4f` / #8 |
