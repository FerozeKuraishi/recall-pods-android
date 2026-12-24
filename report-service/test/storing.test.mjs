import { test, beforeEach, afterEach } from "node:test";
import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { start, report } from "./harness.mjs";

let s;

const day = (ago = 0) => new Date(Date.now() - ago * 86_400_000).toISOString().slice(0, 10);

/** Stores [count] reports dated [date] without going through the service. */
const seed = (count, date) => s.db.prepare(
  "WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < ?1) " +
  "INSERT INTO reports SELECT 'seed-' || ?2 || '-' || i, ?2, 'answer', 'OTHER', 'n', 'o', 'm', '1' FROM n",
).bind(count, date).run();

beforeEach(async () => {
  s = await start();
});

afterEach(async () => {
  await s.stop();
});

test("valid report gets 202 and is stored with all fields, id and today's date", async () => {
  const r = report();
  const id = randomUUID();
  const before = day();
  const res = await s.post(r, { id });
  assert.equal(res.status, 202);
  const rows = await s.rows();
  assert.equal(rows.length, 1);
  assert.equal(rows[0].id, id);
  assert.equal(rows[0].kind, r.kind);
  assert.equal(rows[0].reason, r.reason);
  assert.equal(rows[0].note, r.note);
  assert.equal(rows[0].output, r.output);
  assert.equal(rows[0].model, r.model);
  assert.equal(rows[0].app_version, r.appVersion);
  assert.ok([before, day()].includes(rows[0].received_on), rows[0].received_on);
});

test("both kinds and all five reasons are accepted", async () => {
  const kinds = ["answer", "summary"];
  const reasons = ["OFFENSIVE", "HARMFUL", "SEXUAL", "INACCURATE", "OTHER"];
  for (const kind of kinds) {
    for (const reason of reasons) {
      const r = report({ kind, reason });
      const res = await s.post(r);
      assert.equal(res.status, 202, `kind=${kind} reason=${reason}`);
    }
  }
  assert.equal((await s.rows()).length, kinds.length * reasons.length);
});

test("longest accepted report is stored whole with unicode", async () => {
  const note = "é".repeat(1000);
  const output = "é".repeat(4000);
  // The longest form the text can take on the way: six bytes for each character.
  const res = await s.post(JSON.stringify(report({ note, output })).replaceAll("é", "\\u00e9"));
  assert.equal(res.status, 202);
  const rows = await s.rows();
  assert.equal(rows.length, 1);
  assert.equal(rows[0].note, note);
  assert.equal(rows[0].output, output);
});

test("empty note is accepted", async () => {
  const r = report({ note: "" });
  const res = await s.post(r);
  assert.equal(res.status, 202);
  const rows = await s.rows();
  assert.equal(rows.length, 1);
  assert.equal(rows[0].note, "");
});

test("same id sent twice stores once, both 202, second note replaces first", async () => {
  const id = randomUUID();
  const r1 = report({ note: "first" });
  const r2 = report({ note: "second" });
  const res1 = await s.post(r1, { id });
  assert.equal(res1.status, 202);
  const res2 = await s.post(r2, { id });
  assert.equal(res2.status, 202);
  const rows = await s.rows();
  assert.equal(rows.length, 1);
  assert.equal(rows[0].note, "second");
});

test("table has exactly the expected columns", async () => {
  const { results } = await s.db.prepare("PRAGMA table_info(reports)").all();
  const colNames = results.map(c => c.name).sort();
  const expected = ["app_version", "id", "kind", "model", "note", "output", "reason", "received_on"].sort();
  assert.deepEqual(colNames, expected);
});

test("the daily job deletes reports older than 90 days and keeps the rest", async () => {
  for (const ago of [400, 91, 90, 0]) await seed(1, day(ago));
  await s.runDaily();
  assert.deepEqual((await s.rows()).map((row) => row.received_on), [day(90), day(0)]);
});

test("when database fails, answer is 503, log has report_store_failed and no sensitive data", async () => {
  await s.db.prepare("DROP TABLE reports").run();
  const r = report({ note: "SENSITIVE_NOTE", output: "SENSITIVE_OUTPUT" });
  const id = randomUUID();
  const res = await s.post(r, { id });
  assert.equal(res.status, 503);
  const log = s.logs();
  assert.ok(log.includes("report_store_failed"), "log should contain report_store_failed");
  assert.ok(!log.includes("SENSITIVE_NOTE"), "log leaks note");
  assert.ok(!log.includes("SENSITIVE_OUTPUT"), "log leaks output");
  assert.ok(!log.includes(id), "log leaks id");
  assert.ok(!log.includes("192.0.2."), "log leaks sender IP");
});

test("a report without a model name is still accepted", async () => {
  assert.equal((await s.post(report({ model: "" }))).status, 202);
  assert.equal((await s.rows())[0].model, "");
});

test("a daily job that can't delete is reported as failed", async () => {
  await s.db.prepare("DROP TABLE reports").run();
  assert.notEqual((await s.runDaily()).outcome, "ok");
  assert.ok(s.logs().includes("report_cleanup_failed"));
});
