import { randomUUID } from "node:crypto";
import { fileURLToPath } from "node:url";
import { createTestHarness } from "wrangler";

const configPath = fileURLToPath(new URL("../wrangler.jsonc", import.meta.url));
let senders = 0;

export const report = (changes = {}) => ({
  kind: "answer",
  reason: "INACCURATE",
  note: "Wrong date",
  output: "The flood was in 1990 [1].",
  model: "Made-up model",
  appVersion: "0.1.3",
  ...changes,
});

/** The Worker in the real Workers runtime on this computer, with the real config and an empty database. */
export async function start() {
  const server = createTestHarness({ workers: [{ configPath }] });
  await server.listen();
  const worker = server.getWorker();
  await worker.applyD1Migrations("DB");
  const { DB: db } = await worker.getEnv();
  return {
    db,
    rows: async () => (await db.prepare("SELECT * FROM reports ORDER BY received_on, id").all()).results,
    post: (body, { id = randomUUID(), ip = `192.0.2.${++senders % 250}`, type = "application/json; charset=utf-8", path = "/report", method = "POST" } = {}) => {
      const headers = { "CF-Connecting-IP": ip };
      if (type) headers["Content-Type"] = type;
      if (id) headers["Idempotency-Key"] = id;
      const content = typeof body === "string" ? body : JSON.stringify(body);
      return worker.fetch(path, { method, headers, body: method === "GET" ? undefined : content });
    },
    runDaily: () => worker.scheduled({ cron: "17 3 * * *", scheduledTime: new Date() }),
    logs: () => JSON.stringify(server.getLogs()),
    stop: () => server.close(),
  };
}
