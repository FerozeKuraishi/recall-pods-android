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

test("11th report from one sender in a minute gets 429, another sender still gets 202", async () => {
  const ip = "10.0.0.1";
  for (let i = 0; i < 10; i++) {
    const r = report();
    const res = await s.post(r, { ip });
    assert.equal(res.status, 202, `request ${i + 1} should be 202`);
  }
  const r11 = report();
  const res11 = await s.post(r11, { ip });
  assert.equal(res11.status, 429);
  const rOther = report();
  const resOther = await s.post(rOther, { ip: "10.0.0.2" });
  assert.equal(resOther.status, 202);
});

test("when 500 reports exist for today, a new report gets 503 but a repeat still gets 202", async () => {
  const known = randomUUID();
  const refused = randomUUID();
  assert.equal((await s.post(report(), { id: known })).status, 202);
  await seed(499, day());
  assert.equal((await s.post(report(), { id: refused })).status, 503);
  assert.equal((await s.post(report({ note: "updated" }), { id: known })).status, 202);
  const rows = await s.rows();
  assert.equal(rows.length, 500);
  assert.ok(!rows.some((row) => row.id === refused));
  assert.equal(rows.find((row) => row.id === known).note, "updated");
});

test("yesterday's reports don't count toward today's limit", async () => {
  await seed(500, day(1));
  assert.equal((await s.post(report())).status, 202);
});

test("reports that arrive together can't pass the daily limit", async () => {
  await seed(495, day());
  const answers = await Promise.all(Array.from({ length: 20 }, () => s.post(report())));
  assert.equal(answers.filter((res) => res.status === 202).length, 5);
  assert.equal((await s.rows()).length, 500);
});
