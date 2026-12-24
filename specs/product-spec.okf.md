---
type: product-spec
title: "Recall Pods — Product & Value Specification"
description: "Captures the problem statement, value proposition, beneficiary personas, operational usage flows, and testable acceptance criteria for POD-REQ-01 through POD-REQ-11."
resource: "src/app/src/main/java/app/recall/pods/"
tags:
  - product-spec
  - phase-1
  - requirements
aidlc:
  module_code: "POD"
  phase: "discovery"
  status: "draft"
  owner: "Recall Pods Owner"
generated:
  by: "agent/qwen4-35b-a3b"
  at: "2026-12-24T18:00:00Z"
sources:
  - resource: "../index.md"
    description: "Root OKF v0.2 navigation index"
  - resource: "../aidlc-workflow.okf.md"
    description: "AIDLC workflow and governance state"
---

# Recall Pods — Product & Value Specification

## 1. The "Why" & Value Statements

### 1.1 Problem Statement
- **Current Pain Point:** Listeners accumulate stale podcast episodes that fill device storage. Existing apps either hoard everything or delete without regard for what the listener has not yet heard. AI features in competing apps send episode text and user questions to cloud services the user does not control.
- **Root Cause:** Podcast apps are designed around infinite cloud libraries. The phone is treated as a cache, not as the primary store. AI features assume a server-side model with no privacy boundary the user can inspect.
- **Cost of Inaction:** Users face storage pressure, unwanted data leakage to third-party AI services, and no way to verify what leaves their device.

### 1.2 Value Statement
> **For** `privacy-conscious podcast listeners on Android`
> **Who** `want fresh episodes and on-device AI without an account or a cloud dependency`
> **The** `Recall Pods app`
> **Is a** `lightweight Android podcast client with optional on-device AI`
> **That** `keeps only the episodes the listener chooses, runs AI locally or on a server the listener controls, and sends nothing to the developer`
> **Unlike** `apps that hoard episodes in the cloud and route AI through vendor APIs`
> **Our solution** `gives the listener full control over storage, AI backend, and data flow with no account and no developer-run server`.

### 1.3 Measurable Value Outcomes (KPIs & OKRs)
<a id="kpi-01"></a>
<a id="kpi-02"></a>

| KPI ID | Outcome / Value Driver | Baseline | Target | Timeframe | Telemetry Verification Link |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `POD-KPI-01` | Storage stays bounded: retention rules delete the correct episodes | Not recorded | Unit tests pass for all retention plan scenarios | Phase 1 | [`test-spec.okf.md`](../03-build-test-live/test-spec.okf.md) |
| `POD-KPI-02` | AI privacy boundary holds: keys and episode text reach only the chosen backend | Not recorded | Unit tests pass for server policy and backend routing | Phase 1 | [`test-spec.okf.md`](../03-build-test-live/test-spec.okf.md) |

---

## 2. Who Will Benefit (Personas & Stakeholders)

### 2.1 Primary & Secondary Beneficiaries
<a id="per-01"></a>
<a id="per-02"></a>

| Persona ID | Persona / Actor | Role & Context | Current Friction | How They Benefit Once Built |
| :--- | :--- | :--- | :--- | :--- |
| `POD-PER-01` | **Listener** | Subscribes to shows, listens on phone, wants fresh episodes without managing storage | Manual deletion, cloud hoarding, AI privacy concerns | Automatic retention keeps the phone light; AI runs where the listener chooses |
| `POD-PER-02` | **Self-hosting AI operator** | Runs a local or home-network LLM server, wants to use it from the phone | No podcast app supports a custom model server endpoint | Can point the app at their own server; keys are tied to the origin they were entered for |

### 2.2 Anti-Personas (Explicitly NOT Optimizing For)
- **Cloud-library power user who wants unlimited storage:** Recall Pods is the pocket companion to the Recall desktop library; the phone starts empty and keeps only what the listener chooses.
- **User who wants an account or social features:** The app has no account system by design.

---

## 3. How the Solution Gets Used (Operational Context & Scenarios)

### 3.1 Operational Usage Model
- **Trigger / Entrypoint:** User opens the app, taps a tab, or a background WorkManager job fires (~6 hours on Wi-Fi).
- **Frequency & Scale:** Single-user, single-device. Background jobs run on the device's WorkManager schedule.
- **Human-in-the-Loop vs. Automated:** Retention cleanup, feed refresh, and model download run automatically. Playback, AI queries, log sharing, and report submission require user action.

### 3.2 Core Usage Scenarios

#### <a id="scn-01"></a>Scenario 1 (`POD-SCN-01`): Follow a show and keep the latest episodes
1. **Precondition:** User has the app installed and is on the Add tab.
2. **Trigger:** `POD-PER-01` searches for a show or pastes an RSS link.
3. **System Behavior:** App fetches the feed, parses episodes, stores show and episode records with non-reused IDs, applies the retention plan (download newest N unplayed episodes).
4. **Postcondition / Realized Value:** Episodes appear on the Latest tab; storage stays bounded by the retention rule.

#### <a id="scn-02"></a>Scenario 2 (`POD-SCN-02`): Clean up storage without touching protected episodes
1. **Trigger:** Background cleanup job fires or user taps "Check now".
2. **Graceful Recovery:** Retention plan identifies episodes to delete. Pinned episodes, episodes currently loaded in playback, and episodes in the protected set are excluded. User sees the result.

#### <a id="scn-03"></a>Scenario 3 (`POD-SCN-03`): Ask a question from episodes on the phone
1. **Precondition:** User has downloaded episodes with transcripts or show notes, and has a model available (on-device or server).
2. **Trigger:** `POD-PER-01` types a question on the Ask tab.
3. **System Behavior:** BM25 keyword search retrieves relevant chunks. The chosen LLM backend generates a cited answer. The answer and its sources are displayed.
4. **Postcondition / Realized Value:** User receives an answer with sources to verify.

---

## 4. Visual Flows & Diagrams

### <a id="user-journey-map"></a>4.1 User Journey Map

```mermaid
flowchart LR
    subgraph Stage1["1. Trigger & Entry"]
        J1["User opens app"] --> J2["Selects tab or background job fires"]
    end
    subgraph Stage2["2. Core Interaction"]
        J2 --> J3["Follow show / play / ask / manage storage"]
        J3 --> J4["System applies policy and AI backend choice"]
    end
    subgraph Stage3["3. Value Realization"]
        J4 --> J5["Episodes kept light, answer delivered, storage bounded"]
    end
```

### <a id="business-process-flow"></a>4.2 Business Process Flow

```mermaid
flowchart TD
    Start(["User action or background job"]) --> Policy{"Meets retention or network policy?"}
    Policy -- "No" --> Block["Block or defer action"]
    Policy -- "Yes" --> Execute["Execute core operation"]
    Execute --> Persist["Persist state and log event code"]
    Persist --> Done(["Value realized"])
```

---

## 5. Functional Requirements & Testable Acceptance Criteria

> **Traceability Rule:** Every requirement (`POD-REQ-XX`) and acceptance criterion (`POD-AC-XX.Y`) below is the authoritative definition referenced by [`solution-design.okf.md`](../02-architecture/solution-design.okf.md), [`build-plan.okf.md`](../03-build-test-live/build-plan.okf.md), and [`test-spec.okf.md`](../03-build-test-live/test-spec.okf.md).

### <a id="req-01"></a>`POD-REQ-01`: Follow shows and keep the latest episodes on the phone
- **Priority:** `P0`
- **Beneficiary:** [`POD-PER-01`](#per-01)
- **Value Link:** [`POD-KPI-01`](#kpi-01)
- **Description:** When a user follows a show, the app fetches the feed, stores the show and its episodes, and downloads the newest N unplayed episodes according to the retention rule. Episode and show IDs are never reused.
- **Acceptance Criteria (Given / When / Then):**
  - <a id="ac-01-1"></a>**`POD-AC-01.1` (Happy Path — follow with keepLatest = N):**
    - **GIVEN** the user is on the Add tab and has a valid RSS feed URL
    - **WHEN** the user follows the show with keepLatest set to a positive integer N
    - **THEN** the show and its episodes are stored with unique, non-reused IDs; the newest N unplayed episodes are queued for download; already played or removed episodes are skipped; the show appears on the Shows tab
  - <a id="ac-01-2"></a>**`POD-AC-01.2` (Boundary — keepLatest = ALL_EPISODES):**
    - **GIVEN** the user sets keepLatest to ALL_EPISODES (-1)
    - **WHEN** the retention plan runs
    - **THEN** all episodes from the feed are included in the latest set; no latest-episode cutoff is applied; played/age cleanup rules still apply unless automatic cleanup is turned off for the show
  - <a id="ac-01-3"></a>**`POD-AC-01.3` (Negative — invalid feed):**
    - **GIVEN** the user pastes a URL that does not resolve to a valid podcast feed
    - **WHEN** the app attempts to fetch and parse the feed
    - **THEN** the app shows an error message and does not store a partial or empty show record

### <a id="req-02"></a>`POD-REQ-02`: Clean up storage without touching protected or loaded episodes
- **Priority:** `P0`
- **Beneficiary:** [`POD-PER-01`](#per-01)
- **Value Link:** [`POD-KPI-01`](#kpi-01)
- **Description:** A background job (or on-demand "Check now") applies retention rules to delete episodes that are played past the grace period, outside the newest N, or older than a downloaded-before threshold. Pinned episodes and episodes in the protected set are never deleted.
- **Acceptance Criteria (Given / When / Then):**
  - <a id="ac-02-1"></a>**`POD-AC-02.1` (Happy Path — played episode deleted after grace):**
    - **GIVEN** an episode is downloaded, played, and autoDelete is on for its show
    - **WHEN** the cleanup job runs and `now - playedAt >= graceMs`
    - **THEN** the episode is deleted from storage; the episode record is removed or marked deleted
  - <a id="ac-02-2"></a>**`POD-AC-02.2` (Boundary — pinned episode is never deleted):**
    - **GIVEN** an episode is pinned (kept = true) and also played past the grace period
    - **WHEN** the cleanup job runs
    - **THEN** the episode is not deleted; it appears in the delete list as excluded
  - <a id="ac-02-3"></a>**`POD-AC-02.3` (Boundary — episode in protectedIds is never deleted):**
    - **GIVEN** an episode's ID is in the protectedIds set passed to the retention plan
    - **WHEN** the cleanup job runs
    - **THEN** the episode is not deleted regardless of its played or age state

### <a id="req-03"></a>`POD-REQ-03`: Play in the background and resume in the right place
- **Priority:** `P0`
- **Beneficiary:** [`POD-PER-01`](#per-01)
- **Value Link:** [`POD-KPI-01`](#kpi-01)
- **Description:** The app plays episode audio through a foreground service, supports background playback, and resumes from the saved position when the user returns.
- **Acceptance Criteria (Given / When / Then):**
  - <a id="ac-03-1"></a>**`POD-AC-03.1` (Happy Path — background playback):**
    - **GIVEN** the user starts playing an episode
    - **WHEN** the user leaves the app (home button or screen off)
    - **THEN** playback continues; a notification shows playback controls; the listening position is persisted
  - <a id="ac-03-2"></a>**`POD-AC-03.2` (Happy Path — resume from saved position):**
    - **GIVEN** the user previously played an episode and stopped at position P
    - **WHEN** the user opens the episode again
    - **THEN** playback starts at or near position P
  - <a id="ac-03-3"></a>**`POD-AC-03.3` (Negative — missing audio file):**
    - **GIVEN** the episode's audio file has been deleted or is unavailable
    - **WHEN** the user taps play
    - **THEN** the app shows an error or prompts to re-download; it does not crash

### <a id="req-04"></a>`POD-REQ-04`: Summarize an episode without losing the saved summary
- **Priority:** `P1`
- **Beneficiary:** [`POD-PER-01`](#per-01)
- **Value Link:** [`POD-KPI-02`](#kpi-02)
- **Description:** The user can request a summary of an episode. The summary is generated from the transcript if available, otherwise from show notes. Once generated, the summary is persisted and not lost on app restart.
- **Acceptance Criteria (Given / When / Then):**
  - <a id="ac-04-1"></a>**`POD-AC-04.1` (Happy Path — summarize with transcript):**
    - **GIVEN** an episode has a transcript (podcast:transcript) and a model is available
    - **WHEN** the user requests a summary
    - **THEN** the model generates a summary from the transcript; the summary is persisted; the episode screen indicates the summary source is the transcript
  - <a id="ac-04-2"></a>**`POD-AC-04.2` (Happy Path — summarize with show notes only):**
    - **GIVEN** an episode has no transcript but has show notes
    - **WHEN** the user requests a summary
    - **THEN** the model generates a summary from the show notes; the summary is persisted; the episode screen indicates the summary source is the show notes
  - <a id="ac-04-3"></a>**`POD-AC-04.3` (Boundary — prompt budget exceeded):**
    - **GIVEN** the episode text exceeds the prompt budget
    - **WHEN** the user requests a summary
    - **THEN** the text is truncated or chunked to fit the budget; the summary is still generated; no crash occurs

### <a id="req-05"></a>`POD-REQ-05`: Answer questions from episodes on the phone, with sources
- **Priority:** `P1`
- **Beneficiary:** [`POD-PER-01`](#per-01)
- **Value Link:** [`POD-KPI-02`](#kpi-02)
- **Description:** The user can ask a question on the Ask tab. BM25 keyword search retrieves relevant chunks from downloaded episodes. The chosen LLM backend generates a short cited answer. Sources are shown so the user can verify.
- **Acceptance Criteria (Given / When / Then):**
  - <a id="ac-05-1"></a>**`POD-AC-05.1` (Happy Path — ask with available model):**
    - **GIVEN** the user has downloaded episodes with searchable text and has a model available
    - **WHEN** the user types a question and submits
    - **THEN** BM25 retrieves relevant chunks; the model generates an answer; the answer includes source references (show name, episode)
  - <a id="ac-05-2"></a>**`POD-AC-05.2` (Boundary — no searchable text):**
    - **GIVEN** no downloaded episodes have transcripts or show notes
    - **WHEN** the user asks a question
    - **THEN** the app indicates that no searchable text is available; it does not crash or return an empty answer without explanation
  - <a id="ac-05-3"></a>**`POD-AC-05.3` (Boundary — follow-up question):**
    - **GIVEN** the user has asked a question and received an answer
    - **WHEN** the user asks a follow-up question
    - **THEN** the follow-up is processed; context from the previous exchange is considered if the backend supports it

### <a id="req-06"></a>`POD-REQ-06`: Let the listener choose where AI runs
- **Priority:** `P0`
- **Beneficiary:** [`POD-PER-01`](#per-01), [`POD-PER-02`](#per-02)
- **Value Link:** [`POD-KPI-02`](#kpi-02)
- **Description:** The user can choose from available AI backends: on-device model (Gemma 4 via LiteRT-LM), Android built-in AI (Gemini Nano), or a user-configured model server. The choice is persisted and applied to all AI features.
- **Acceptance Criteria (Given / When / Then):**
  - <a id="ac-06-1"></a>**`POD-AC-06.1` (Happy Path — select on-device model):**
    - **GIVEN** the user has downloaded a compatible on-device model
    - **WHEN** the user selects the on-device backend in settings
    - **THEN** all AI features (summarize, ask, search reword) use the on-device model; no network request is made for AI inference
  - <a id="ac-06-2"></a>**`POD-AC-06.2` (Happy Path — select custom server):**
    - **GIVEN** the user has entered a model server URL and optionally an API key
    - **WHEN** the user selects the server backend
    - **THEN** AI requests are sent to the configured server; the API key is sent only to the origin it was entered for
  - <a id="ac-06-3"></a>**`POD-AC-06.3` (Negative — no model available):**
    - **GIVEN** no on-device model is downloaded and no server is configured
    - **WHEN** the user opens an AI feature
    - **THEN** the app indicates that no AI backend is available and offers to help set one up; it does not crash

### <a id="req-07"></a>`POD-REQ-07`: Download models that resume and are checked before use
- **Priority:** `P1`
- **Beneficiary:** [`POD-PER-01`](#per-01)
- **Value Link:** [`POD-KPI-02`](#kpi-02)
- **Description:** Model downloads support resuming from where they left off. Downloaded models are verified (SHA-256) before they are made available for inference. Models are pinned to a specific revision.
- **Acceptance Criteria (Given / When / Then):**
  - <a id="ac-07-1"></a>**`POD-AC-07.1` (Happy Path — download and verify model):**
    - **GIVEN** the user initiates a model download from Hugging Face
    - **WHEN** the download completes
    - **THEN** the file's SHA-256 hash is checked against the expected value from the catalog; if it matches, the model is available for use; if it does not match, the model is rejected and the user is informed
  - <a id="ac-07-2"></a>**`POD-AC-07.2` (Happy Path — resume interrupted download):**
    - **GIVEN** a model download was interrupted (network loss, app killed)
    - **WHEN** the user retries the download
    - **THEN** the download resumes from the last completed chunk; previously downloaded bytes are not re-fetched
  - <a id="ac-07-3"></a>**`POD-AC-07.3` (Negative — corrupted model file):**
    - **GIVEN** a model file on disk has been corrupted or tampered with
    - **WHEN** the app attempts to load the model for inference
    - **THEN** the SHA-256 check fails; the model is not loaded; the user is informed the file is invalid

### <a id="req-08"></a>`POD-REQ-08`: Honor the download network setting for the whole transfer
- **Priority:** `P1`
- **Beneficiary:** [`POD-PER-01`](#per-01)
- **Value Link:** [`POD-KPI-01`](#kpi-01)
- **Description:** The user can set a download network policy (e.g., Wi-Fi only). The policy is checked at the start of each transfer and rechecked during the transfer. If the network changes to a disallowed type, the transfer is paused.
- **Acceptance Criteria (Given / When / Then):**
  - <a id="ac-08-1"></a>**`POD-AC-08.1` (Happy Path — Wi-Fi only, on Wi-Fi):**
    - **GIVEN** the download policy is set to Wi-Fi only
    - **WHEN** a download starts and the device is on Wi-Fi
    - **THEN** the download proceeds; the gate rechecks the network type during the transfer
  - <a id="ac-08-2"></a>**`POD-AC-08.2` (Boundary — Wi-Fi only, switches to mobile):**
    - **GIVEN** the download policy is set to Wi-Fi only and a download is in progress
    - **WHEN** the device switches from Wi-Fi to mobile data
    - **THEN** the download is paused; no mobile data is used for the transfer; the download resumes when Wi-Fi is available
  - <a id="ac-08-3"></a>**`POD-AC-08.3` (Negative — policy disallows current network):**
    - **GIVEN** the download policy disallows the current network type
    - **WHEN** a download is initiated
    - **THEN** the download does not start; the user is informed why

### <a id="req-09"></a>`POD-REQ-09`: Send keys and episode text only to the server the listener chose
- **Priority:** `P0`
- **Beneficiary:** [`POD-PER-02`](#per-02)
- **Value Link:** [`POD-KPI-02`](#kpi-02)
- **Description:** API keys are tied to the origin (server address) they were entered for. Keys are never sent to a different origin. Episode text and user questions are sent only to the backend the user selected. Each AI job stays on one backend for its duration.
- **Acceptance Criteria (Given / When / Then):**
  - <a id="ac-09-1"></a>**`POD-AC-09.1` (Happy Path — key sent only to correct origin):**
    - **GIVEN** the user has entered an API key for server address A
    - **WHEN** an AI request is made to server A
    - **THEN** the API key is included in the request; the key is never included in a request to a different address
  - <a id="ac-09-2"></a>**`POD-AC-09.2` (Boundary — key not sent over unencrypted connection to non-local server):**
    - **GIVEN** the user has entered an API key for a server with an https address
    - **WHEN** the app makes a request to that server
    - **THEN** the key is sent only over the encrypted connection; if the connection is not encrypted and the server is not on the local network, the key is withheld
  - <a id="ac-09-3"></a>**`POD-AC-09.3` (Negative — server changes mid-session):**
    - **GIVEN** the user changes the server address setting while an AI job is in progress
    - **WHEN** the in-progress job completes
    - **THEN** the job finishes on the original backend; the new address applies to the next job

### <a id="req-10"></a>`POD-REQ-10`: Keep private data out of logs; share them only after review
- **Priority:** `P0`
- **Beneficiary:** [`POD-PER-01`](#per-01)
- **Value Link:** [`POD-KPI-02`](#kpi-02)
- **Description:** The app keeps a local log of event codes, never free text. Logs do not contain subscriptions, questions, transcripts, or keys. When the user chooses to share logs, the app opens an email draft for the user to review and send. Logs are never sent automatically.
- **Acceptance Criteria (Given / When / Then):**
  - <a id="ac-10-1"></a>**`POD-AC-10.1` (Happy Path — log contains only event codes):**
    - **GIVEN** the app has recorded events during normal use
    - **WHEN** the user views or exports the log
    - **THEN** the log contains event codes and structured fields (device, app version, model name, error codes); it does not contain free-text user input, episode text, API keys, or subscription names
  - <a id="ac-10-2"></a>**`POD-AC-10.2` (Happy Path — user reviews before sharing):**
    - **GIVEN** the user chooses to share diagnostic logs
    - **WHEN** the user taps the share action
    - **THEN** the app opens the email app with a draft; nothing is sent until the user explicitly sends the email from their email app
  - <a id="ac-10-3"></a>**`POD-AC-10.3` (Negative — no automatic log transmission):**
    - **GIVEN** the app has recorded errors or crashes
    - **WHEN** no user action is taken
    - **THEN** no log data is transmitted to any server; logs remain on the device only

### <a id="req-11"></a>`POD-REQ-11`: Report an AI response from inside the app
- **Priority:** `P1`
- **Beneficiary:** [`POD-PER-01`](#per-01)
- **Value Link:** [`POD-KPI-02`](#kpi-02)
- **Description:** The user can report an AI response from inside the app. The report contains the reason, optional note, the AI response text, model name, app version, and a random report number. Before sending, the app shows exactly what will be sent. The user's question, subscriptions, and settings are not included.
- **Acceptance Criteria (Given / When / Then):**
  - <a id="ac-11-1"></a>**`POD-AC-11.1` (Happy Path — submit report):**
    - **GIVEN** the user has received an AI response and wants to report it
    - **WHEN** the user opens the report dialog, selects a reason, optionally adds a note, and confirms
    - **THEN** the app shows a preview of exactly what will be sent; after confirmation, the report is sent to the developer's report service over an encrypted connection
  - <a id="ac-11-2"></a>**`POD-AC-11.2` (Boundary — email instead of service):**
    - **GIVEN** the user chooses to email a report instead
    - **WHEN** the user taps the email option
    - **THEN** the app opens the email app with a draft to the contact address; nothing is sent unless the user sends the email
  - <a id="ac-11-3"></a>**`POD-AC-11.3` (Negative — report does not include private data):**
    - **GIVEN** the user is composing a report
    - **WHEN** the report preview is shown
    - **THEN** the report contains only: reason, optional note, AI response text, model name, app version, and random report number; it does not contain the user's question, subscriptions, or settings

---

## 6. Guardrails, Non-Goals & Business Invariants

- **Explicit Non-Goals (Out of Scope):**
  - `POD-NON-01`: Do NOT build speech-to-text transcription in this iteration.
  - `POD-NON-02`: Do NOT build semantic search or embeddings; search is BM25 keyword only.
  - `POD-NON-03`: Do NOT build GGUF model support in this iteration.
  - `POD-NON-04`: Do NOT build OPML import in this iteration.
  - `POD-NON-05`: Do NOT build automated Compose or instrumentation UI tests in this iteration.
  - `POD-NON-06`: Do NOT build an account system.
- **Business Invariants (Must Never Be Violated):**
  - <a id="inv-biz-01"></a>`POD-INV-BIZ-01`: Show and episode IDs are never reused. Once assigned, an ID is permanent.
  - <a id="inv-biz-02"></a>`POD-INV-BIZ-02`: A pinned episode is never deleted by any retention rule.
  - <a id="inv-biz-03"></a>`POD-INV-BIZ-03`: An API key is sent only to the origin it was entered for, and never over an unencrypted connection unless the server runs on the local network.
  - <a id="inv-biz-04"></a>`POD-INV-BIZ-04`: Logs contain event codes, never free-text user input, episode text, or keys.
  - <a id="inv-biz-05"></a>`POD-INV-BIZ-05`: Each AI job stays on one backend for its duration; the backend does not change mid-job.
