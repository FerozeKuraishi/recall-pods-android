const KINDS = new Set(["answer", "summary"]);
const REASONS = new Set(["OFFENSIVE", "HARMFUL", "SEXUAL", "INACCURATE", "OTHER"]);
const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const FIELDS = ["kind", "reason", "note", "output", "model", "appVersion"];
const MAX_BODY = 40_000;
const REPORTS_PER_DAY = 500;
const DAYS_KEPT = 90;

const utcDay = (daysAgo = 0) => new Date(Date.now() - daysAgo * 86_400_000).toISOString().slice(0, 10);

function json(body, status, headers = {}) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json", "Cache-Control": "no-store", ...headers },
  });
}

/** Exactly the six text fields the app sends (POD-EP-08), within the lengths it cuts them to. */
function validate(obj) {
  if (obj === null || typeof obj !== "object" || Array.isArray(obj)) return false;
  if (Object.keys(obj).length !== FIELDS.length) return false;
  if (!FIELDS.every((name) => Object.hasOwn(obj, name) && typeof obj[name] === "string")) return false;
  if (!KINDS.has(obj.kind)) return false;
  if (!REASONS.has(obj.reason)) return false;
  if (obj.note.length > 1000) return false;
  if (obj.output.length === 0 || obj.output.length > 4000) return false;
  if (obj.model.length > 400) return false;
  if (obj.appVersion.length > 40) return false;
  return true;
}

/** The body as text, or null once it passes MAX_BODY. Content-Length can be missing or wrong. */
async function readBody(request) {
  const reader = request.body.getReader();
  const chunks = [];
  let size = 0;
  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    size += value.byteLength;
    if (size > MAX_BODY) {
      reader.cancel();
      return null;
    }
    chunks.push(value);
  }
  const buf = new Uint8Array(size);
  let offset = 0;
  for (const chunk of chunks) {
    buf.set(chunk, offset);
    offset += chunk.byteLength;
  }
  return new TextDecoder().decode(buf);
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname !== "/report") {
      return json({ error: "not_found" }, 404);
    }
    if (request.method !== "POST") {
      return json({ error: "method_not_allowed" }, 405, { Allow: "POST" });
    }

    // The address is only the rate limit key. It must not be stored or logged.
    const ip = request.headers.get("CF-Connecting-IP") || "unknown";
    const { success } = await env.SENDERS.limit({ key: ip });
    if (!success) {
      return json({ error: "rate_limited" }, 429);
    }

    const ct = request.headers.get("Content-Type") || "";
    if (ct.split(";")[0].trim().toLowerCase() !== "application/json") {
      return json({ error: "unsupported_media_type" }, 415);
    }

    const rawId = request.headers.get("Idempotency-Key") || "";
    if (!UUID_RE.test(rawId)) {
      return json({ error: "invalid_idempotency_key" }, 400);
    }
    const id = rawId.toLowerCase();

    let text;
    try {
      text = await readBody(request);
    } catch {
      return json({ error: "invalid_report" }, 400);
    }
    if (text === null) {
      return json({ error: "payload_too_large" }, 413);
    }

    let parsed;
    try {
      parsed = JSON.parse(text);
    } catch {
      return json({ error: "invalid_report" }, 400);
    }

    if (!validate(parsed)) {
      return json({ error: "invalid_report" }, 400);
    }

    try {
      // One statement, so reports that arrive together can't pass the daily limit. A repeat is always
      // allowed and replaces the first copy, because the listener can edit the note before a retry.
      const { meta } = await env.DB.prepare(
        "INSERT INTO reports (id, received_on, kind, reason, note, output, model, app_version) " +
        "SELECT ?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8 " +
        "WHERE EXISTS (SELECT 1 FROM reports WHERE id = ?1) " +
        "OR (SELECT COUNT(*) FROM reports WHERE received_on = ?2) < ?9 " +
        "ON CONFLICT(id) DO UPDATE SET " +
        "kind = excluded.kind, reason = excluded.reason, note = excluded.note, " +
        "output = excluded.output, model = excluded.model, app_version = excluded.app_version"
      ).bind(id, utcDay(), ...FIELDS.map((name) => parsed[name]), REPORTS_PER_DAY).run();
      if (meta.changes === 0) return json({ error: "daily_limit" }, 503);
    } catch {
      console.log("report_store_failed");
      return json({ error: "service_unavailable" }, 503);
    }

    return json({ status: "accepted" }, 202);
  },

  async scheduled(controller, env) {
    try {
      await env.DB.prepare("DELETE FROM reports WHERE received_on < ?1").bind(utcDay(DAYS_KEPT)).run();
    } catch {
      // Fails the run, so Cloudflare shows it. The database's own message is left out.
      console.log("report_cleanup_failed");
      throw new Error("report_cleanup_failed");
    }
  },
};
