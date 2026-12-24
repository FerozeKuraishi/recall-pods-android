import { test, beforeEach, afterEach } from "node:test";
import assert from "node:assert/strict";
import { start, report } from "./harness.mjs";

let s;

beforeEach(async () => {
  s = await start();
});

afterEach(async () => {
  await s.stop();
});

test("valid report gets 202 and is stored with all fields, id and today's date", async () => {
  const r = report();
  const res = await s.post(r, { id: r.id });
  assert.equal(res.status, 202);
  const rows = await s.rows();
  assert.equal(rows.length, 1);
  assert.equal(rows[0].id, r.id);
  assert.equal(rows[0].kind, r.kind);
  assert.equal(rows[0].reason, r.reason);
  assert.equal(rows[0].note, r.note);
  assert.equal(rows[0].output, r.output);
  assert.equal(rows[0].model, r.model);
  assert.equal(rows[0].app_version, r.appVersion);
  assert.match(rows[0].received_on, /^\d{4}-\d{2}-\d{2}$/);
});

test("both kinds and all five reasons are accepted", async () => {
  const kinds = ["answer", "summary"];
  const reasons = ["OFFENSIVE", "HARMFUL", "SEXUAL", "INACCURATE", "OTHER"];
  for (const kind of kinds) {
    for (const reason of reasons) {
      const r = report({ kind, reason });
      const res = await s.post(r, { id: r.id });
      assert.equal(res.status, 202, `kind=${kind} reason=${reason}`);
    }
  }
  assert.equal((await s.rows()).length, kinds.length * reasons.length);
});

test("longest accepted report is stored whole with unicode", async () => {
  const note = "é".repeat(1000);
  const output = "é".repeat(4000);
  const r = report({ note, output });
  const res = await s.post(r, { id: r.id });
  assert.equal(res.status, 202);
  const rows = await s.rows();
  assert.equal(rows.length, 1);
  assert.equal(rows[0].note, note);
  assert.equal(rows[0].output, output);
});

test("empty note is accepted", async () => {
  const r = report({ note: "" });
  const res = await s.post(r, { id: r.id });
  assert.equal(res.status, 202);
  const rows = await s.rows();
  assert.equal(rows.length, 1);
  assert.equal(rows[0].note, "");
});

test("same id sent twice stores once, both 202, second note replaces first", async () => {
  const id = crypto.randomUUID();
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

test("invalid payloads get 400 and store nothing", async () => {
  const cases = [
    ["broken JSON", "not json at all"],
    ["JSON array", JSON.stringify([1, 2, 3])],
    ["null", "null"],
    ["missing field", JSON.stringify({ kind: "answer", reason: "OTHER", note: "x", output: "y", model: "m" })],
    ["seventh field", JSON.stringify(report({ extra: "field" }))],
    ["field is number", JSON.stringify(report({ note: 42 }))],
    ["unknown kind", JSON.stringify(report({ kind: "unknown" }))],
    ["unknown reason", JSON.stringify(report({ reason: "UNKNOWN" }))],
    ["note 1001 chars", JSON.stringify(report({ note: "a".repeat(1001) }))],
    ["output 4001 chars", JSON.stringify(report({ output: "a".repeat(4001) }))],
    ["empty output", JSON.stringify(report({ output: "" }))],
    ["model 401 chars", JSON.stringify(report({ model: "a".repeat(401) }))],
    ["appVersion 41 chars", JSON.stringify(report({ appVersion: "a".repeat(41) }))],
  ];
  for (const [label, body] of cases) {
    const res = await s.post(body);
    assert.equal(res.status, 400, `expected 400 for ${label}, got ${res.status}`);
  }
  assert.equal((await s.rows()).length, 0);
});

test("missing id and non-uuid id get 400 and store nothing", async () => {
  const r = report();
  const res1 = await s.post(r, { id: "" });
  assert.equal(res1.status, 400);
  const res2 = await s.post(r, { id: "not-a-uuid" });
  assert.equal(res2.status, 400);
  assert.equal((await s.rows()).length, 0);
});

test("wrong content type gets 415, oversized body gets 413, both store nothing", async () => {
  const r = report();
  const res1 = await s.post(r, { id: r.id, type: "text/plain" });
  assert.equal(res1.status, 415);
  const bigBody = JSON.stringify(report({ note: "a".repeat(50000) }));
  const res2 = await s.post(bigBody);
  assert.equal(res2.status, 413);
  assert.equal((await s.rows()).length, 0);
});

test("GET /report gets 405 with Allow: POST, POST / and GET /reports get 404", async () => {
  const res1 = await s.post(null, { method: "GET", path: "/report" });
  assert.equal(res1.status, 405);
  assert.equal(res1.headers.get("Allow"), "POST");
  const res2 = await s.post(report(), { path: "/" });
  assert.equal(res2.status, 404);
  const res3 = await s.post(null, { method: "GET", path: "/reports" });
  assert.equal(res3.status, 404);
});

test("11th report from one sender in a minute gets 429, another sender still gets 202", async () => {
  const ip = "10.0.0.1";
  for (let i = 0; i < 10; i++) {
    const r = report();
    const res = await s.post(r, { id: r.id, ip });
    assert.equal(res.status, 202, `request ${i + 1} should be 202`);
  }
  const r11 = report();
  const res11 = await s.post(r11, { id: r11.id, ip });
  assert.equal(res11.status, 429);
  const rOther = report();
  const resOther = await s.post(rOther, { id: rOther.id, ip: "10.0.0.2" });
  assert.equal(resOther.status, 202);
});

test("when 500 reports exist for today, new report gets 503 but repeat of existing id gets 202", async () => {
  const today = new Date().toISOString().slice(0, 10);
  const stmt = s.db.prepare(
    "INSERT INTO reports (id, received_on, kind, reason, note, output, model, app_version) VALUES (?1, ?2, 'answer', 'OTHER', 'n', 'o', 'm', '1')"
  );
  for (let i = 0; i < 500; i++) {
    await stmt.bind(`seed-${i}`, today).run();
  }
  const r = report();
  const res = await s.post(r, { id: r.id });
  assert.equal(res.status, 503);
  const rows = await s.rows();
  assert.equal(rows.filter(row => row.id === r.id).length, 0);
  const res2 = await s.post(report({ note: "updated" }), { id: "seed-0" });
  assert.equal(res2.status, 202);
});

test("no answer contains report text for accepted or refused reports", async () => {
  const r = report({ note: "SECRET_NOTE_XYZ", output: "SECRET_OUTPUT_XYZ" });
  const resOk = await s.post(r, { id: r.id });
  const bodyOk = await resOk.text();
  assert.ok(!bodyOk.includes("SECRET_NOTE_XYZ"), "accepted response leaks note");
  assert.ok(!bodyOk.includes("SECRET_OUTPUT_XYZ"), "accepted response leaks output");
  const bad = report({ note: "BAD_SECRET_NOTE", output: "BAD_SECRET_OUTPUT" });
  const resBad = await s.post(JSON.stringify(bad), { id: bad.id });
  const bodyBad = await resBad.text();
  assert.ok(!bodyBad.includes("BAD_SECRET_NOTE"), "rejected response leaks note");
  assert.ok(!bodyBad.includes("BAD_SECRET_OUTPUT"), "rejected response leaks output");
});

test("table has exactly the expected columns", async () => {
  const { results } = await s.db.prepare("PRAGMA table_info(reports)").all();
  const colNames = results.map(c => c.name).sort();
  const expected = ["app_version", "id", "kind", "model", "note", "output", "reason", "received_on"].sort();
  assert.deepEqual(colNames, expected);
});

test("daily job deletes report dated 91 days ago, keeps 90 days ago and today", async () => {
  const now = new Date();
  const today = now.toISOString().slice(0, 10);
  const d90 = new Date(now.getTime() - 90 * 86400000).toISOString().slice(0, 10);
  const d91 = new Date(now.getTime() - 91 * 86400000).toISOString().slice(0, 10);
  const stmt = s.db.prepare(
    "INSERT INTO reports (id, received_on, kind, reason, note, output, model, app_version) VALUES (?1, ?2, 'answer', 'OTHER', 'n', 'o', 'm', '1')"
  );
  await stmt.bind("old", d91).run();
  await stmt.bind("mid", d90).run();
  await stmt.bind("new", today).run();
  await s.runDaily();
  const rows = await s.rows();
  const ids = rows.map(r => r.id);
  assert.ok(!ids.includes("old"), "91-day-old report should be deleted");
  assert.ok(ids.includes("mid"), "90-day-old report should be kept");
  assert.ok(ids.includes("new"), "today's report should be kept");
});

test("when database fails, answer is 503, log has report_store_failed and no sensitive data", async () => {
  await s.db.prepare("DROP TABLE reports").run();
  const r = report({ note: "SENSITIVE_NOTE", output: "SENSITIVE_OUTPUT" });
  const res = await s.post(r, { id: r.id });
  assert.equal(res.status, 503);
  const log = s.logs();
  assert.ok(log.includes("report_store_failed"), "log should contain report_store_failed");
  assert.ok(!log.includes("SENSITIVE_NOTE"), "log leaks note");
  assert.ok(!log.includes("SENSITIVE_OUTPUT"), "log leaks output");
  assert.ok(!log.includes(r.id), "log leaks id");
  assert.ok(!log.includes("192.0.2."), "log leaks sender IP");
});
