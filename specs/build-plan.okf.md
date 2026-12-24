---
type: build-plan
title: "Recall Pods — Build Plan"
description: "Work units from prototype to release, with gates and handoffs."
resource: "../app/src/main/java/app/recall/pods/"
tags:
  - build-plan
aidlc:
  module_code: "POD"
  phase: "build"
  status: "in-progress"
  active_work_unit: "POD-WU-16"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-24T18:01:00Z"
sources:
  - resource: "./product-spec.okf.md"
    description: "Requirements"
  - resource: "./solution-design.okf.md"
    description: "Architecture"
  - resource: "./evidence-map.okf.md"
    description: "Code, test and commit evidence"
  - resource: "./history/RELEASE_PLAN.md"
    description: "Original ticket definitions"
---

# Recall Pods — Build Plan

Units 1 to 10 group work that was already finished when this plan was written. Units 11 to 14 come from
[RELEASE_PLAN.md](./history/RELEASE_PLAN.md). Unit 15 is the first one specified here before its code.

## 1. Order

```mermaid
flowchart LR
    U1["01 Prototype"] --> U2["02 Redesign"] --> U3["03 R1–R5"] --> U4["04 Follow-ups"]
    U4 --> U5["05 L1, N1"] --> U6["06 N2, N3"] --> U7["07 L4, N4"] --> U8["08 L2, L3"] --> U9["09 G1, G2"] --> U10["10 G4"]
    U10 --> U15["15 One-way packages"]
    U10 --> U11["11 G3 runtime"]
    U10 --> U12["12 G5 real files"]
    U10 --> U13["13 D1 policy"] --> U16["16 Report service"] --> U14["14 V1 checks"] --> G2{"Gate 02<br/>release"}
    U15 --> G1{"Gate 01<br/>merge"}
    classDef done fill:#d3f0db,stroke:#2f7d4a,color:#12351f
    classDef open fill:#fff3cd,stroke:#a37400,color:#3d2c00
    class U1,U2,U3,U4,U5,U6,U7,U8,U9,U10,U13,U15,G1 done
    class U11,U12,U14,U16,G2 open
```

## 2. Work units

### <a id="wu-01"></a>`POD-WU-01`: Prototype
* **Status:** `completed`
* **Depends On:** `None`
* **Evidence:** `237e881`
  * [x] Feed sync, retention, playback, Ask and one on-device model

### <a id="wu-02"></a>`POD-WU-02`: Redesign, storage cleanup and AI choices
* **Status:** `completed`
* **Depends On:** [`POD-WU-01`](#wu-01)
* **Evidence:** `a3dd558` / #1, [UX_PLAN.md](./history/UX_PLAN.md)
  * [x] UX01–UX14
  * [x] 59 unit tests passed at merge

### <a id="wu-03"></a>`POD-WU-03`: Release fixes R1–R5
* **Status:** `completed`
* **Depends On:** [`POD-WU-02`](#wu-02)
* **Evidence:** `8ee2d36`, `b08d534`, `312ff04`, `87f5f33`, `c0ab7cc` / #3
  * [x] Server keys, stable ids, safe summaries, in-app reports, disclosures
  * [x] 83 unit tests passed at merge

### <a id="wu-04"></a>`POD-WU-04`: Follow-ups and Gemini Nano setup
* **Status:** `completed`
* **Depends On:** [`POD-WU-03`](#wu-03)
* **Evidence:** #4, #5, #6, #7
  * [x] Large-library search, feed changes, Nano as the starting model, clear errors for bad model files

### <a id="wu-05"></a>`POD-WU-05`: L1 and N1: private logs, one network decision
* **Status:** `completed`
* **Depends On:** [`POD-WU-04`](#wu-04)
* **Evidence:** `c089f4f`, `030614d` / #8, briefs [L1](./briefs/L1/brief.md) and [N1](./briefs/N1/brief.md)
  * [x] 127 unit tests passed at merge

### <a id="wu-06"></a>`POD-WU-06`: N2 and N3: enforce the setting, show honest states
* **Status:** `completed`
* **Depends On:** [`POD-WU-05`](#wu-05)
* **Evidence:** `003f246`, `1d905ff` / #9, briefs [N2](./briefs/N2/brief.md) and [N3](./briefs/N3/brief-a.md)
  * [x] 147 unit tests passed at merge

### <a id="wu-07"></a>`POD-WU-07`: L4 and N4: recovery and one download job
* **Status:** `completed`
* **Depends On:** [`POD-WU-06`](#wu-06)
* **Evidence:** `df590ef`, `25bbfd3` / #10, briefs [L4](./briefs/L4/brief.md) and [N4](./briefs/N4/brief.md)
  * [x] 166 unit tests passed at merge

### <a id="wu-08"></a>`POD-WU-08`: L2 and L3: safe events and log review
* **Status:** `completed`
* **Depends On:** [`POD-WU-07`](#wu-07)
* **Evidence:** `8c9be83`, `01a5523` / #11, briefs [L2](./briefs/L2/brief.md) and [L3](./briefs/L3/brief.md)
  * [x] 196 unit tests passed at merge

### <a id="wu-09"></a>`POD-WU-09`: G1 and G2: small-model prompts, Granite 350M
* **Status:** `completed`
* **Depends On:** [`POD-WU-08`](#wu-08)
* **Evidence:** `798e9ff`, `2803db1` / #12, briefs [G1](./briefs/G1/brief.md) and [G2](./briefs/G2/brief.md)
  * [x] 223 unit tests passed at merge

### <a id="wu-10"></a>`POD-WU-10`: G4 for Granite 350M: keep the working model
* **Status:** `completed`
* **Depends On:** [`POD-WU-09`](#wu-09)
* **Evidence:** `26ca6d8` / #13, brief [G4](./briefs/G4/brief.md)
  * [x] 234 unit tests passed at merge

### <a id="wu-11"></a>`POD-WU-11`: G3: runtime that can open Granite 1B
* **Status:** `pending`
* **Depends On:** [`POD-WU-10`](#wu-10)
* **Evidence:** None yet
  * [ ] A physical phone opens the pinned 1B file, answers and summarizes on CPU
  * [ ] Gemma still works after the runtime update

### <a id="wu-12"></a>`POD-WU-12`: G5: real model files, end to end
* **Status:** `pending`
* **Depends On:** [`POD-WU-10`](#wu-10)
* **Evidence:** None yet
  * [ ] Download, interrupt, resume and check each enabled file
  * [ ] Ask and summarize offline, and record device, speed and failures

### <a id="wu-13"></a>`POD-WU-13`: D1: match the privacy policy to the app
* **Status:** `completed`
* **Depends On:** [`POD-WU-10`](#wu-10)
* **Evidence:** `0342403`, `12709df`, [`PrivacyPolicyTest`](../app/src/test/java/app/recall/pods/PrivacyPolicyTest.kt)
  * [x] Update the log and Hugging Face token wording
  * [x] The owner approved the published policy (#16)

### <a id="wu-14"></a>`POD-WU-14`: V1: release checks for 0.1.3
* **Status:** `pending`
* **Depends On:** [`POD-WU-13`](#wu-13), [`POD-WU-16`](#wu-16)
* **Evidence:** None yet
  * [ ] Signed bundle, lint, 16 KB pages, upgrade and playback checks
  * [ ] [`POD-GATE-02`](#gate-02) approved

### <a id="wu-15"></a>`POD-WU-15`: One-way package dependencies
* **Status:** `completed`
* **Depends On:** [`POD-WU-10`](#wu-10)
* **Evidence:** [`POD-ADR-009`](./decisions/adr-009-one-way-packages.okf.md), brief [A1](./briefs/A1/brief.md)
  * [x] `ArchitectureTest` failed with four wrong imports in `2a24b64` and passes in `359952b`
  * [x] No package loops remain, and the moved code is unchanged
  * [x] All 239 unit tests, lint and the debug build pass

### <a id="wu-16"></a>`POD-WU-16`: S1: a service that receives AI reports
* **Status:** `in-progress`
* **Depends On:** [`POD-WU-13`](#wu-13)
* **Evidence:** [`POD-ADR-010`](./decisions/adr-010-report-service.okf.md), briefs [S1](./briefs/S1/brief-test.md)
  * [x] Failing service tests in `99a7b90` and `1ce30de`, then the service in `1842d8a` and `acd2730`
  * [x] The app's own sending code delivers a report to the service on this computer
  * [x] The privacy policy names the host, the 90 days and backups (failing test in `4e007a0`)
  * [ ] [`POD-GATE-03`](#gate-03) approved
  * [ ] The service is online, a made-up report arrives, and it is deleted again
  * [ ] `RECALL_REPORT_URL` is set outside the repository

## 3. Gates

| ID | Decision | Who | Status |
| :--- | :--- | :--- | :--- |
| <a id="gate-01"></a>`POD-GATE-01` | Merge the specs and `POD-WU-15` | Owner | `approved` |
| <a id="gate-02"></a>`POD-GATE-02` | Send a build to closed testing | Owner | `pending` |
| <a id="gate-03"></a>`POD-GATE-03` | Put the report service online with Cloudflare, and keep reports for 90 days | Owner | `pending` |

## 4. Handoff log

| Date | Who | Unit | Done | Next |
| :--- | :--- | :--- | :--- | :--- |
| 2026-12-23 | `qwen4:35b-a3b`, Claude Opus 5.5 | 05–10 | Code, tests and emulator checks; six PRs merged | 11–14 |
| 2026-12-24 | `qwen4:35b-a3b`, Claude Opus 5.6 | — | Specs reconstructed and checked against `9fc78b0` | 15 |
| 2026-12-24 | `qwen4:35b-a3b`, Claude Opus 5.6 | 15 | Failing test, then the refactor | 11–14 |
| 2026-12-24 | Claude Opus 5.6 | 13 | Failing tests, then the policy text | Owner approves the wording |
| 2026-12-24 | `qwen4:35b-a3b`, Claude Opus 5.6 | 16 | Service built and tested on one computer | Owner approves gate 03, then put it online |
