---
type: tech-debt
title: "Recall Pods (POD) — Technical Debt Registry"
description: "Co-located ledger of intentional architectural/technical trade-offs, ongoing interest costs, remediation triggers, and strict containment rules for coding agents."
resource: "app/src/main/java/app/recall/pods/"
tags:
  - tech-debt
  - guardrails
  - remediation
  - phase-2
aidlc:
  module_code: "POD"
  phase: "architecture"
  status: "draft"
  owner: "Not recorded"
generated:
  by: "agent/qwen4-35b-a3b"
  at: "2026-12-24T18:00:00Z"
sources:
  - resource: "./evidence-map.okf.md"
    description: "Requirement, code, test and commit evidence"
  - resource: "./solution-design.okf.md"
    description: "Module solution architecture"
  - resource: "./decision-record.okf.md"
    description: "Originating MADR decision records"
---

# Recall Pods (POD) — Technical Debt Registry

> **CRITICAL CONTAINMENT RULE FOR AGENTS:**
> Any pattern documented in this file as `active` technical debt is a **contained compromise**, NOT a reference implementation.
> 1. **Do NOT copy or propagate** debt patterns (`POD-TD-XX`) into new files, handlers, or modules.
> 2. If your task in [`build-plan.okf.md`](../03-build-test-live/build-plan.okf.md) touches an `Affected Code Path` and meets a `Remediation Trigger`, flag it for paydown before adding new complexity on top.

---

## 1. Active Tech Debt Records

### <a id="td-01"></a>`POD-TD-01`: Circular Import Between `ai/data` and `data/play`

* **Status:** `draft`
* **Fowler Quadrant:** `inadvertent-prudent`
* **Severity:** `medium`
* **Origin Decision:** Not recorded
* **Affected Code Path (`resource`):** `ai/`, `data/`, `play/`

#### 1.1 Context & Why the Compromise Was Taken
The `ai/` package imports from `data/` (e.g., `Sync.kt` calls `Transcripts.parse` and `Transcripts.chunk` from `ai/Transcripts.kt`). The `data/` package imports from `play/` (e.g., `PlaybackFiles.kt` is used by cleanup logic). The `play/` package imports from `data/` (e.g., `PlaybackFiles.kt` protects episodes that `data/Store.kt` manages). This creates a circular dependency at the package level within the single Gradle module. The compromise was taken because the app started as a single-module prototype (`237e881`) and the packages grew organically without a formal boundary enforcement step.

#### 1.2 Principal vs. Interest (Cost Breakdown)
* **The Principal (Effort to Fix):** Extract shared interfaces and data types into a `model/` or `contracts/` package that both `ai/` and `data/` depend on, breaking the cycle. Estimated at a moderate refactor touching imports across all three packages.
* **The Interest (Ongoing Cost of Leaving Unfixed):**
  * **Operational / Performance Cost:** None at runtime; the JVM does not enforce package-level cycles.
  * **Developer / Agent Friction:** Agents and developers cannot reason about dependency direction. Adding a new feature that touches two packages risks deepening the cycle. Static analysis tools that detect cycles will flag this.
  * **Blast Radius / Risk:** If the module is ever split into multiple Gradle modules, the cycle becomes a build failure. The longer the cycle grows, the harder the split.

#### 1.3 Agent Containment Guardrails
* **DO NOT:** Add new cross-package imports that deepen the cycle. Do not create new files in `ai/` that import from `play/` or vice versa without going through `data/` or `model/`.
* **INSTEAD:** Route shared types through `model/` (which already holds `Episode`, `Show`, `Segment`, `TextSource`). Any new shared contract should live in `model/` or a new `contracts/` package.

#### 1.4 Remediation Trigger & Paydown Plan
* **Hard Trigger Condition:** When the app is split into multiple Gradle modules, or when a new package is added that would create a three-way cycle.
* **Target Remediation Steps:**
  1. Identify all cross-package imports that form the cycle.
  2. Extract shared interfaces and data classes into `model/` or a new `contracts/` package.
  3. Rewrite imports in `ai/`, `data/`, and `play/` to depend only on `model/`.
  4. Verify via existing unit tests (`TranscriptsTest`, `EpisodeIdentityTest`, `RetentionTest`).
  5. Move `POD-TD-01` to Section 2.

---

### <a id="td-02"></a>`POD-TD-02`: Large Files — `AppViewModel` (896 lines) and `Screens` (1062 lines)

* **Status:** `draft`
* **Fowler Quadrant:** `inadvertent-prudent`
* **Severity:** `medium`
* **Origin Decision:** Not recorded
* **Affected Code Path (`resource`):** `ui/AppViewModel.kt`, `ui/Screens.kt`

#### 1.1 Context & Why the Compromise Was Taken
The app was built rapidly from a prototype. `AppViewModel` accumulated state management, navigation, AI orchestration, and sync coordination in one class. `Screens` holds all Compose screen composables in one file. The compromise was taken to ship working features quickly without establishing file-level decomposition rules.

#### 1.2 Principal vs. Interest (Cost Breakdown)
* **The Principal (Effort to Fix):** Split `AppViewModel` into focused view models or use cases. Split `Screens` into per-screen files. Moderate effort; mostly mechanical extraction.
* **The Interest (Ongoing Cost of Leaving Unfixed):**
  * **Operational / Performance Cost:** None at runtime.
  * **Developer / Agent Friction:** Large files are harder to navigate, review, and test. Merge conflicts are more likely. Agents may add unrelated logic to the wrong file.
  * **Blast Radius / Risk:** A bug in one concern (e.g., playback state) can be masked by unrelated code in the same file. Testing a single screen requires loading the entire file.

#### 1.3 Agent Containment Guardrails
* **DO NOT:** Add new unrelated functionality to `AppViewModel` or `Screens`. Do not increase the line count of these files further.
* **INSTEAD:** Create new files for new concerns. If a new feature needs state, create a new view model or use-case class in its own file.

#### 1.4 Remediation Trigger & Paydown Plan
* **Hard Trigger Condition:** When a new feature requires adding more than ~50 lines to either file, or when a second developer or agent works on the same file concurrently.
* **Target Remediation Steps:**
  1. Extract screen composables from `Screens.kt` into per-screen files.
  2. Extract state holders from `AppViewModel` into focused classes.
  3. Verify via existing unit tests and manual emulator checks.
  4. Move `POD-TD-02` to Section 2.

---

### <a id="td-03"></a>`POD-TD-03`: No UI Tests

* **Status:** `draft`
* **Fowler Quadrant:** `deliberate-prudent`
* **Severity:** `high`
* **Origin Decision:** Not recorded
* **Affected Code Path (`resource`):** `app/src/androidTest/` (absent)

#### 1.1 Context & Why the Compromise Was Taken
The app has unit tests (`app/src/test/`) but no Compose UI tests or instrumentation tests. The evidence map confirms this gap: "there are no automated Compose or instrumentation tests." The compromise was taken to prioritize unit-testable logic (parsing, BM25, retention policy) over UI automation during the rapid build phase.

#### 1.2 Principal vs. Interest (Cost Breakdown)
* **The Principal (Effort to Fix):** Set up Compose UI testing infrastructure (e.g., `createComposeRule`, `onNodeWithText`). Write tests for critical user flows: subscribe, play, search, download.
* **The Interest (Ongoing Cost of Leaving Unfixed):**
  * **Operational / Performance Cost:** Manual emulator checks are the only UI verification. This is slow and does not scale.
  * **Developer / Agent Friction:** Regressions in the UI are caught only by manual testing. Agents cannot verify their changes end-to-end.
  * **Blast Radius / Risk:** A UI regression (e.g., a broken navigation path or a missing empty state) ships undetected.

#### 1.3 Agent Containment Guardrails
* **DO NOT:** Assume that the absence of UI tests means UI changes are safe. Do not skip manual verification of UI changes.
* **INSTEAD:** Run manual emulator checks for any UI change. Document the check in the brief or PR.

#### 1.4 Remediation Trigger & Paydown Plan
* **Hard Trigger Condition:** Before the first production release, or when the number of screens exceeds five.
* **Target Remediation Steps:**
  1. Add Compose UI testing dependencies to the build.
  2. Write UI tests for the five most critical flows.
  3. Integrate into CI.
  4. Move `POD-TD-03` to Section 2.

---

### <a id="td-04"></a>`POD-TD-04`: Cleartext HTTP Allowed App-Wide for Feeds

* **Status:** `draft`
* **Fowler Quadrant:** `deliberate-prudent`
* **Severity:** `medium`
* **Origin Decision:** Not recorded
* **Affected Code Path (`resource`):** `feed/Net.kt`, Android manifest (network security config)

#### 1.1 Context & Why the Compromise Was Taken
Podcast RSS feeds are served over both HTTP and HTTPS. Some feeds use plain HTTP. The app allows cleartext HTTP app-wide so that feed fetching does not fail for shows that have not migrated to HTTPS. The compromise was taken to maximize feed compatibility during the prototype and early build phase.

#### 1.2 Principal vs. Interest (Cost Breakdown)
* **The Principal (Effort to Fix):** Restrict cleartext to a per-feed or per-domain allowlist, or enforce HTTPS-only with a user-facing override for specific feeds.
* **The Interest (Ongoing Cost of Leaving Unfixed):**
  * **Operational / Performance Cost:** None at runtime beyond the security exposure.
  * **Developer / Agent Friction:** Agents may assume all network traffic is encrypted. Security audits will flag the app-wide cleartext allowance.
  * **Blast Radius / Risk:** A man-in-the-middle attack on a feed could inject malicious content (episodes, transcripts, URLs). The exposure is app-wide, not limited to feeds.

#### 1.3 Agent Containment Guardrails
* **DO NOT:** Add new network calls that rely on cleartext HTTP. Do not expand the cleartext allowance to new domains or endpoints.
* **INSTEAD:** Use HTTPS for all new network endpoints. If a feed requires HTTP, handle it at the feed level, not the app level.

#### 1.4 Remediation Trigger & Paydown Plan
* **Hard Trigger Condition:** Before the first production release, or when the app is listed in the Play Store.
* **Target Remediation Steps:**
  1. Replace the app-wide cleartext allowance with a network security config that restricts cleartext to specific feed domains.
  2. Verify via `DownloadAndLogsTest` and manual feed fetching.
  3. Move `POD-TD-04` to Section 2.

---

### <a id="td-05"></a>`POD-TD-05`: Keyword-Only Search (No Semantic Search)

* **Status:** `draft`
* **Fowler Quadrant:** `deliberate-prudent`
* **Severity:** `low`
* **Origin Decision:** [`POD-ADR-003`](./decision-record.okf.md#adr-003)
* **Affected Code Path (`resource`):** `ai/Transcripts.kt` (`Bm25`)

#### 1.1 Context & Why the Compromise Was Taken
The app uses BM25 keyword search over transcript chunks. This is a deliberate decision (`POD-ADR-003`) to avoid the complexity, storage cost, and on-device compute of embedding-based semantic search. BM25 is sufficient for the number of episodes kept on a phone. Semantic search is planned in PLAN.md phases 2–5 but not built.

#### 1.2 Principal vs. Interest (Cost Breakdown)
* **The Principal (Effort to Fix):** Implement embedding-based search (e.g., on-device embeddings via a small model, vector storage, similarity search). This is a significant feature, not a simple fix.
* **The Interest (Ongoing Cost of Leaving Unfixed):**
  * **Operational / Performance Cost:** None beyond what BM25 already costs.
  * **Developer / Agent Friction:** Users who expect semantic search will find results lacking. Agents may be asked to "fix search" without understanding it is a planned feature, not a bug.
  * **Blast Radius / Risk:** Low. BM25 works for keyword queries. The risk is user expectation mismatch, not failure.

#### 1.3 Agent Containment Guardrails
* **DO NOT:** Treat keyword-only search as a bug. Do not attempt to add semantic search as a side effect of another task.
* **INSTEAD:** If a task requires search improvements, check whether the task is specifically about semantic search. If not, leave `POD-TD-05` as-is.

#### 1.4 Remediation Trigger & Paydown Plan
* **Hard Trigger Condition:** When PLAN.md phase 2–5 is scheduled, or when user feedback explicitly requests semantic search.
* **Target Remediation Steps:**
  1. Implement on-device embedding generation.
  2. Store embeddings alongside chunks.
  3. Add similarity search to the query path.
  4. Move `POD-TD-05` to Section 2.

---

### <a id="td-06"></a>`POD-TD-06`: Single Gradle Module

* **Status:** `draft`
* **Fowler Quadrant:** `inadvertent-prudent`
* **Severity:** `medium`
* **Origin Decision:** Not recorded
* **Affected Code Path (`resource`):** `app/build.gradle` (or equivalent)

#### 1.1 Context & Why the Compromise Was Taken
The entire app lives in one Gradle module. This is the simplest setup for a single-developer or small-team project. The compromise was taken to avoid the overhead of module setup, dependency management, and build configuration during the rapid build phase.

#### 1.2 Principal vs. Interest (Cost Breakdown)
* **The Principal (Effort to Fix):** Split into multiple Gradle modules (e.g., `:core`, `:data`, `:ai`, `:ui`, `:app`). This requires defining module boundaries, extracting shared contracts, and updating build files.
* **The Interest (Ongoing Cost of Leaving Unfixed):**
  * **Operational / Performance Cost:** None at runtime. Build times may grow as the codebase grows.
  * **Developer / Agent Friction:** No compile-time enforcement of package boundaries. The circular import (`POD-TD-01`) is possible only because there is one module. Agents cannot rely on the build system to catch architectural violations.
  * **Blast Radius / Risk:** If the app is ever open-sourced or handed to a larger team, the lack of module boundaries makes onboarding harder.

#### 1.3 Agent Containment Guardrails
* **DO NOT:** Add new packages that deepen the circular dependency (`POD-TD-01`). Do not assume the build system will catch architectural violations.
* **INSTEAD:** Follow the containment rules for `POD-TD-01` and `POD-TD-06` together. Route shared types through `model/`.

#### 1.4 Remediation Trigger & Paydown Plan
* **Hard Trigger Condition:** When the codebase exceeds ~10,000 lines, or when a second developer joins, or when the app is open-sourced.
* **Target Remediation Steps:**
  1. Define module boundaries aligned with the package structure.
  2. Extract shared contracts into a `:core` or `:contracts` module.
  3. Update build files and verify via existing tests.
  4. Move `POD-TD-06` to Section 2.

---

## 2. Resolved / Paid-Down Debt Log

| Debt ID | Title | Resolved Date | Resolution Commit / PR | Verification Link |
| :--- | :--- | :--- | :--- | :--- |
| *(None yet)* | — | — | — | — |
