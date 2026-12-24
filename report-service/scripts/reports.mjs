/**
 * Reads and deletes reports, using the owner's own Cloudflare login. The service itself can't return one.
 *
 *   npm run reports -- list
 *   npm run reports -- delete <report id>
 *
 * Add --local to use the database on this computer.
 */
import { execFileSync } from "node:child_process";
import { fileURLToPath } from "node:url";

const USAGE = "Usage: npm run reports -- list | delete <report id> [--local]";
const REPORT_ID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
const COLUMNS = "id, received_on, kind, reason, note, output, model, app_version";

/** The SQL for a command. The id is checked, because wrangler can't bind values. */
export function query([command, value]) {
  if (command === "list") return `SELECT ${COLUMNS} FROM reports ORDER BY received_on DESC, id LIMIT 200`;
  if (command !== "delete") throw new Error(USAGE);
  const id = String(value ?? "").toLowerCase();
  if (!REPORT_ID.test(id) || id.length !== 36) throw new Error("That isn't a report id. Copy it from the list.");
  return `DELETE FROM reports WHERE id = '${id}' RETURNING id`;
}

/** Report text comes from strangers, so control and direction characters are shown as a dot. */
const clean = (text) => String(text).replace(/\r\n?/g, "\n").replace(/[^\P{C}\n]/gu, "·");

export const format = (row) => [
  `${clean(row.received_on)}  ${clean(row.kind)}  ${clean(row.reason)}  ${clean(row.id)}`,
  `Model: ${clean(row.model)}   App: ${clean(row.app_version)}`,
  ...(row.note.trim() ? [`Note: ${clean(row.note)}`] : []),
  clean(row.output),
].join("\n");

function main(args) {
  const local = args.includes("--local");
  const command = args.filter((arg) => arg !== "--local");
  const root = fileURLToPath(new URL("..", import.meta.url));
  const out = execFileSync(process.execPath, [
    "node_modules/wrangler/bin/wrangler.js", "d1", "execute", "recall-pods-reports",
    local ? "--local" : "--remote", "--json", "--command", query(command),
  ], { cwd: root, encoding: "utf8", maxBuffer: 64 * 1024 * 1024, stdio: ["ignore", "pipe", "inherit"] });
  const rows = JSON.parse(out).flatMap((part) => part.results ?? []);
  if (command[0] === "delete") console.log(rows.length ? `Deleted ${rows[0].id}.` : "No report has that id.");
  else console.log(rows.length ? rows.map(format).join("\n\n---\n\n") : "No reports.");
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  try { main(process.argv.slice(2)); } catch (error) {
    console.error(error.status ? "Cloudflare didn't accept the command." : error.message);
    process.exitCode = 1;
  }
}
