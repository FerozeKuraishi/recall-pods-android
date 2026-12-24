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
  const res1 = await s.post(r, { type: "text/plain" });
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

test("no answer contains report text for accepted or refused reports", async () => {
  const r = report({ note: "SECRET_NOTE_XYZ", output: "SECRET_OUTPUT_XYZ" });
  const resOk = await s.post(r);
  assert.equal(resOk.status, 202);
  const bodyOk = await resOk.text();
  assert.ok(!bodyOk.includes("SECRET_NOTE_XYZ"), "accepted response leaks note");
  assert.ok(!bodyOk.includes("SECRET_OUTPUT_XYZ"), "accepted response leaks output");
  const resBad = await s.post(report({ kind: "BAD_SECRET_KIND", note: "BAD_SECRET_NOTE", output: "BAD_SECRET_OUTPUT" }));
  assert.equal(resBad.status, 400);
  const bodyBad = await resBad.text();
  assert.ok(!bodyBad.includes("BAD_SECRET_KIND"), "rejected response leaks kind");
  assert.ok(!bodyBad.includes("BAD_SECRET_NOTE"), "rejected response leaks note");
  assert.ok(!bodyBad.includes("BAD_SECRET_OUTPUT"), "rejected response leaks output");
});

test("a type that only starts like JSON gets 415", async () => {
  assert.equal((await s.post(report(), { type: "application/json-seq" })).status, 415);
  assert.equal((await s.rows()).length, 0);
});
