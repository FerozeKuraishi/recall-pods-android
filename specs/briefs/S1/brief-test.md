# Ticket S1, step 1 · Failing tests for the report service

Write one new file: `report-service/test/worker.test.mjs`. Don't change any other file. This is plain JavaScript
(ES modules, Node 24), not Kotlin. This step comes before the service, so every test must FAIL on the current code,
where the Worker answers 501 to everything. Don't weaken a test to make it pass.

## Tools
`node:test` (`test`, `beforeEach`, `afterEach`) and `node:assert/strict`. No other packages. Use the helper in
`report-service/test/harness.mjs` (shown below). `start()` gives a fresh service with an empty database each time:

- `s.post(body, options)`: sends `POST /report`. `body` is an object (sent as JSON) or a string (sent as it is).
  Options: `id`, `ip`, `type`, `path`, `method`. By default it uses a new UUID, a new sender address and JSON.
- `s.rows()`: all rows of the `reports` table, oldest first.
- `s.db`: the D1 database, for `await s.db.prepare(sql).bind(...).run()`.
- `s.runDaily()`: runs the daily job.
- `s.logs()`: everything the service logged, as one string.
- `s.stop()`
- `report(changes)`: a valid report object, with `changes` applied.

## The table
`reports(id TEXT PRIMARY KEY, received_on TEXT, kind, reason, note, output, model, app_version)`.
`received_on` is a UTC date such as `2026-12-24`.

## Tests, one `test()` each
1. A valid report gets 202 and is stored once with all six fields, the id and today's date.
2. Both kinds (`answer`, `summary`) and all five reasons (`OFFENSIVE`, `HARMFUL`, `SEXUAL`, `INACCURATE`, `OTHER`) are accepted.
3. The longest report the app can send is accepted and stored whole: `note` of 1000 characters, `output` of 4000, all
   of them `é`, written in the JSON as `\u00e9` (build the string by hand). An empty `note` is accepted.
4. The same id sent twice is stored once, both answers are 202, and the second note replaces the first.
5. These get 400 and store nothing: broken JSON; a JSON array; `null`; a missing field; a seventh field; a field that
   is a number; unknown `kind`; unknown `reason`; `note` of 1001 characters; `output` of 4001; empty `output`;
   `model` of 401; `appVersion` of 41.
6. A missing id and the id `not-a-uuid` get 400 and store nothing.
7. A type of `text/plain` gets 415. A body over 40,000 bytes gets 413. Both store nothing.
8. `GET /report` gets 405 with the header `Allow: POST`. `POST /` and `GET /reports` get 404.
9. The 11th report within a minute from one sender gets 429. Another sender still gets 202.
10. When 500 reports already have today's date (insert them with SQL), a new report gets 503 and isn't stored, but a
    repeat of an id that is already stored still gets 202.
11. No answer contains report text: for an accepted and a refused report, the answer body never includes the note or output.
12. The table has exactly the columns listed above (use `PRAGMA table_info(reports)`), so an internet address has no place.
13. The daily job deletes a report dated 91 days ago and keeps reports dated 90 days ago and today.
14. When the database fails (run `DROP TABLE reports` first), the answer is 503, the log has `report_store_failed`, and
    the log has none of the note, the output, the id or the sender's address.
