import { test } from "node:test";
import assert from "node:assert/strict";
import { format, query } from "../scripts/reports.mjs";

const id = "2f6c1f0e-8a54-4c57-9d0b-0a4f6f6f1c11";
const row = {
  id, received_on: "2026-12-24", kind: "answer", reason: "OTHER",
  note: "a\u001b[2Jb\u0007", output: "one\r\ntwo\u009b31m\u202Ethree", model: "m", app_version: "0.1.3",
};

test("report text can't send control codes to the terminal", () => {
  const text = format(row);
  assert.ok(text.includes("one") && text.includes("two") && text.includes(id));
  assert.doesNotMatch(text, /[\u0000-\u0009\u000b-\u001f\u007f-\u009f\u202a-\u202e\u2066-\u2069]/);
});

test("list reads the newest reports", () => {
  assert.match(query(["list"]), /^SELECT .* FROM reports ORDER BY received_on DESC/);
});

test("delete removes one report by its id", () => {
  assert.equal(query(["delete", id.toUpperCase()]), `DELETE FROM reports WHERE id = '${id}' RETURNING id`);
});

test("anything that isn't a report id is refused", () => {
  for (const bad of [undefined, "", "%", "x' OR '1'='1", `${id}' OR 1=1 --`, `${id}\n`]) {
    assert.throws(() => query(["delete", bad]), /report id/);
  }
  assert.throws(() => query(["drop"]), /Usage/);
  assert.throws(() => query([]), /Usage/);
});
