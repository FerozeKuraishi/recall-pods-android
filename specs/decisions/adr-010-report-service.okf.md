---
type: decision
title: "POD-ADR-010: Reports go to a small Cloudflare Worker"
description: "Reports go to a small Cloudflare Worker."
resource: "../../report-service/"
tags:
  - decision
  - adr
aidlc:
  module_code: "POD"
  phase: "architecture"
  status: "proposed"
  decision_id: "POD-ADR-010"
  date: "2026-12-24"
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-24T20:00:00Z"
sources:
  - resource: "../product-spec.okf.md"
    description: "POD-REQ-11"
  - resource: "../interface-contract.okf.md"
    description: "POD-EP-08"
---

# <a id="adr-010"></a>`POD-ADR-010`: Reports go to a small Cloudflare Worker

* **Status:** `proposed`, until the owner approves the host and the 90 days
* **Decided:** 2026-12-24 (`POD-WU-16`)
* **Record:** Written before the code on 2026-12-24

## Context
The app can send a report about an AI response ([`POD-REQ-11`](../product-spec.okf.md#req-11)), but nothing receives it. Release builds stop without an address. The address is inside a public app and has no login, so anyone can send to it.

## Options
1. **Chosen:** one Cloudflare Worker with a D1 database. The free plan refuses requests at its limit instead of charging, and rate limits and daily jobs are built in
2. Azure Functions with Table Storage. The same work, but a flood of requests can cost money
3. A hosted form. Less code, but no control over repeats, limits or deletion
4. Email only. No server, but reports would no longer be sent from inside the app

## Decision
The service has one route, `POST /report`. It accepts only the six fields of [`POD-EP-08`](../interface-contract.okf.md#ep-08) and a UUID in `Idempotency-Key`. A repeat with the same id replaces the first copy, because the listener can edit the note before trying again. A daily job deletes reports after 90 days. Reports are read and deleted with a script that uses the owner's own Cloudflare login, so the service has no route that returns a report.

## Consequences
* `+` No password, key or read access to protect in the service
* `+` The internet address is used for the rate limit and never stored with a report
* `-` Anyone can send a false report. Limits per sender and per day keep the number small. Cloudflare's limit per sender is approximate
* `-` When the daily limit is reached, real reports are refused until the next day. The app keeps the note and offers email
* `-` Cloudflare can keep database backups for up to 30 days after a report is deleted

## <a id="const-adr-010-01"></a>Rules for changes
- **MUST:** Answer 2xx only after the report is saved.
- **MUST NOT:** Log or store report text, ids or internet addresses outside the `reports` table, or store an internet address in it.
- **MUST NOT:** Add a route that returns reports without a new decision record.
- **Checked by:** `report-service/test/`, in every pull request
