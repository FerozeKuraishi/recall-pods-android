---
type: live-ops
title: "Recall Pods (POD) — Live Operations, Telemetry & Value Realization"
description: "Co-located production specification covering release steps, user-sent diagnostics, runbooks, and what cannot be observed. The app has no servers, no metrics pipeline and no PromQL."
resource: "app/src/main/java/app/recall/pods/"
tags:
  - live-ops
  - observability
  - runbook
  - value-realization
  - phase-3
  - live
aidlc:
  module_code: "POD"
  phase: "live"
  status: "draft"
  oncall_owner: "Owner (solo developer)"
generated:
  by: "agent/qwen4-35b-a3b"
  at: "2026-12-24T18:00:00Z"
sources:
  - resource: "./evidence-map.okf.md"
    description: "Requirement, code, test and commit evidence"
  - resource: "./history/RELEASE_PLAN.md"
    description: "Release tickets L, N, G, D and V"
  - resource: "./store-listing/PLAY_CONSOLE_GUIDE.md"
    description: "Play Console publishing guide and data safety form"
  - resource: "./docs/legal/privacy-policy.md"
    description: "Privacy policy (outdated in places)"
---

# Recall Pods (POD) — Live Operations, Telemetry & Value Realization

> **CLOSED-LOOP AIDLC RULE:**
> This file connects **Live Production Behavior** back to **Phase 1 Product Value** and **Phase 2 Tech Debt**. Every observable signal referenced in Sections 1 and 2 is declared in Section 3.

---

## 1. Value Realization Telemetry (Closing the Loop to Product Value)

The app has no servers, no metrics pipeline and no PromQL. Value realization is assessed through user-sent diagnostics (Section 3) and manual Play Console review. No automated KPI dashboard exists.

| KPI ID | Business Value Metric | How It Is Measured Today | Zero-Traffic Behavior | Baseline | Target | Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `POD-KPI-01` | Operation completion percentage (sync, download, AI) | Not recorded | Not recorded | Not recorded | Not recorded | `pending-launch` |
| `POD-KPI-02` | Reconciliation error percentage | Not recorded | Not recorded | Not recorded | Not recorded | `pending-launch` |

---

## 2. Technical SLIs, SLOs & Error Budgets

No SLIs, SLOs or error budgets are defined. The app has no server-side endpoints, no Prometheus exporter and no OpenTelemetry collector.

| SLO ID | Indicator (SLI) | Traces To NFR | How It Is Measured Today | Objective (SLO) | Burn-Rate Alert Threshold |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Not recorded | Not recorded | Not recorded | Not recorded | Not recorded | Not recorded |

---

## <a id="instrumentation"></a>3. Authoritative Instrumentation Contract (Metrics, Logs & Traces)

### 3.1 Metrics Catalog

No metrics are emitted. There is no Prometheus, StatsD, OpenTelemetry or any other metrics pipeline. All telemetry is user-initiated and arrives as email or via the report service (Section 3.3).

### 3.2 Structured Logging Rules

* **On-device logs:** `diag/AppLogs.kt` records event codes, never free text (`POD-ADR-008`). Logs stay on the device.
* **Forbidden in logs:** Raw request bodies, auth tokens, or any column marked PII / Confidential.
* **User-visible error text:** `diag/ErrorText.kt` maps exceptions to short, safe strings. It never repeats an exception message.

### 3.3 User-Sent Diagnostics

| Channel | What It Carries | When It Fires | Code Path |
| :--- | :--- | :--- | :--- |
| AI report service (`RECALL_REPORT_URL`) | Report reason, listener note (≤1,000 chars), reported AI response (≤4,000 chars), model name, app version, random report id. Not the question, subscriptions or credentials. | Listener taps "Send report" after reviewing what is sent. | `ai/AiReport.kt`, `ui/ReportDialog.kt` |
| Email support (optional) | Same fields as the report service, opened as a draft in the user's email app. | Listener taps "Email support instead". | `ui/ReportDialog.kt` |
| Log review dialog | On-device event codes from `AppLogs`, shown to the user before sharing. | Listener opens the log report dialog. | `ui/LogReportDialog.kt`, `diag/AppLogs.kt` |

---

## 4. Release, Feature Flags & Rollback Protocol

### 4.1 Release Steps (Personal Developer Account Path)

Google requires Personal Play Developer accounts created after Nov 2023 to complete closed testing before Production unlocks.

1. **Internal Testing (Day 1):**
   * Upload `app/build/outputs/bundle/release/app-release.aab` to **Testing → Internal testing**.
   * Add the owner's Google account to the tester list. Open the opt-in link on the test device to verify Play Store delivery.
2. **Closed Testing (14-day gate):**
   * Promote the same release to **Testing → Closed testing (Alpha)** and submit for Google review (typically 1–3 days).
   * Invite at least 12 testers via the Closed Test opt-in link.
   * Once 12 testers stay opted in for 14 consecutive days, the **Apply for Production** button unlocks.
3. **Production:**
   * Click **Apply for Production**, answer the three short questions about how the app was tested, and promote the release to **Production**.

### 4.2 Feature Flags

Not recorded. The app has no remote feature flag service.

### 4.3 Rollback

* The app is a draft in Play Console; production is inactive (owner's console, 2026-12-24).
* Rollback would use Play Console's "Halt release" or "Roll back to previous version" if a production release existed.
* No database migrations exist (the app uses on-device storage only).

---

## 5. Incident Triage Runbooks

### <a id="runbook-01"></a>`POD-RUNBOOK-01`: Crash Guard Sentinel Detected

1. **Symptom:** The app writes a crash sentinel (`ai/CrashGuard.kt`) when a native crash occurs while a model starts (`POD-ADR-002`). The user sees a recovery prompt on next launch.
2. **Diagnostic Checks:**
   * Check on-device logs (`diag/AppLogs.kt`) for the crash event code.
   * Ask the user to share logs via the log review dialog.
   * Check `ai/ModelCatalog.kt` for the model revision and SHA-256 status.
3. **Mitigation Steps:**
   * If the crash is reproducible, file an issue with the model name, app version and device model.
   * If the model file is damaged, the user can re-download (SHA-256 check in `ai/ModelCatalog.kt` will reject a bad file).

### <a id="runbook-02"></a>`POD-RUNBOOK-02`: Download Fails Repeatedly

1. **Symptom:** The user reports that model or episode downloads fail.
2. **Diagnostic Checks:**
   * Check `diag/ErrorText.kt` output for the HTTP status or network error class.
   * Check `policy/DownloadPolicy.kt` and `policy/DownloadGate.kt` for the network setting (Wi-Fi only vs. mobile data).
   * Check `feed/Net.kt` for redirect and host behavior.
3. **Mitigation Steps:**
   * If the error is 401/403, the user's Hugging Face token may be invalid or expired.
   * If the error is 404/410, the model file may have moved; check `ai/ModelCatalog.kt` for the current revision.
   * If the error is a network failure, ask the user to check connectivity and the download network setting.

### <a id="runbook-03"></a>`POD-RUNBOOK-03`: AI Report Service Unreachable

1. **Symptom:** The user taps "Send report" and it fails.
2. **Diagnostic Checks:**
   * Check `ai/AiReport.kt` for the `RECALL_REPORT_URL` value. Release builds fail without a valid HTTPS address.
   * Check network connectivity.
3. **Mitigation Steps:**
   * Offer the email support fallback (`ui/ReportDialog.kt`).
   * If the report service is down, the owner must fix the receiver or update the URL in a new build.

---

## 6. What Cannot Be Observed

The following have no evidence today. No spec should describe them as done.

| Gap | Description | Source |
| :--- | :--- | :--- |
| Release status | The app is a draft in Play Console; production is inactive. | Evidence map §5 |
| On-device answer quality | No recorded check of answer or summary quality from Gemma 4, Granite or Gemini Nano. | Evidence map §5 |
| Granite 1B full run | Granite 1B is import-only; no Granite file has been downloaded and run in full. | Evidence map §5 |
| Privacy policy accuracy | The policy still says logs include "recent error messages" and that a Hugging Face token is sent with a download. Since L1 and G4 neither is true for the built-in models. | Evidence map §5 |
| Full release checks for 0.1.3 | The full release checks (V1) haven't been recorded. | Evidence map §5 |
| Report service operations | The receiver's operator, retention and deletion process are undecided. | Evidence map §5, Play Console guide §3.B |
| Speech-to-text, semantic search, GGUF models, OPML | Planned in PLAN.md phases 2–5 and not built. | Evidence map §5 |
| UI tests | There are no automated Compose or instrumentation tests. | Evidence map §5 |

---

## 7. Production Feedback & Drift Log

| Date | Observation / Incident / Drift | Impacted Spec | Action Taken |
| :--- | :--- | :--- | :--- |
| *(No production entries yet)* | — | — | — |
