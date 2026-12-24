# Ticket S1, step 2 · The report service

Replace `report-service/src/worker.js` and nothing else. Plain JavaScript (an ES module Cloudflare Worker), not Kotlin.
No packages. All tests in `report-service/test/worker.test.mjs` must pass unchanged. Don't edit them.

The default export has `fetch(request, env)` and `scheduled(controller, env)`.
- `env.DB` is a D1 database. `env.SENDERS.limit({ key })` returns `{ success }`: 10 a minute for each key.

## fetch, in this order
1. Path isn't `/report`: 404. Method isn't POST: 405 with `Allow: POST`.
2. Rate limit with the `CF-Connecting-IP` header as the key (or `unknown`). Not `success`: 429. Do nothing else with it.
3. `Content-Type` isn't `application/json` (parameters such as `; charset=utf-8` are fine): 415.
4. `Idempotency-Key` isn't a UUID: 400. Store it in lower case.
5. Read the body as a stream and stop as soon as it passes 40,000 bytes: 413. Don't trust `Content-Length`.
6. Parse and check it: exactly the six text fields `kind`, `reason`, `note`, `output`, `model`, `appVersion`, with
   the allowed values and the lengths in the tests. Otherwise 400.
7. If this id isn't stored and today (UTC) already has 500 reports: 503.
8. Save with `INSERT ... ON CONFLICT(id) DO UPDATE`, keeping the first `received_on`. Then 202.
9. If the database fails: 503. Log one fixed event code, `report_store_failed`, never the error or any report text.

Answers are short JSON, such as `{"status":"accepted"}` or `{"error":"invalid_report"}`, with `Cache-Control: no-store`.
Never repeat what was sent.

## scheduled
Delete reports with `received_on` earlier than 90 days before today (UTC).
