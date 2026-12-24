const KINDS = new Set(["answer", "summary"]);
const REASONS = new Set(["OFFENSIVE", "HARMFUL", "SEXUAL", "INACCURATE", "OTHER"]);
const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const MAX_BODY = 40000;

function json(body, status) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json", "Cache-Control": "no-store" },
  });
}

function validate(obj) {
  if (obj === null || typeof obj !== "object" || Array.isArray(obj)) return false;
  const keys = Object.keys(obj);
  if (keys.length !== 6) return false;
  const required = ["kind", "reason", "note", "output", "model", "appVersion"];
  for (const k of required) {
    if (!Object.prototype.hasOwnProperty.call(obj, k)) return false;
    if (typeof obj[k] !== "string") return false;
  }
  if (!KINDS.has(obj.kind)) return false;
  if (!REASONS.has(obj.reason)) return false;
  if (obj.note.length > 1000) return false;
  if (obj.output.length === 0 || obj.output.length > 4000) return false;
  if (obj.model.length === 0 || obj.model.length > 400) return false;
  if (obj.appVersion.length === 0 || obj.appVersion.length > 40) return false;
  return true;
}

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
      return new Response(JSON.stringify({ error: "method_not_allowed" }), {
        status: 405,
        headers: { "Content-Type": "application/json", "Cache-Control": "no-store", "Allow": "POST" },
      });
    }

    const ip = request.headers.get("CF-Connecting-IP") || "unknown";
    const { success } = await env.SENDERS.limit({ key: ip });
    if (!success) {
      return json({ error: "rate_limited" }, 429);
    }

    const ct = request.headers.get("Content-Type") || "";
    if (!ct.split(";")[0].trim().toLowerCase().startsWith("application/json")) {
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

    const today = new Date().toISOString().slice(0, 10);

    try {
      const existing = await env.DB.prepare(
        "SELECT 1 FROM reports WHERE id = ?1"
      ).bind(id).first();

      if (!existing) {
        const countRow = await env.DB.prepare(
          "SELECT COUNT(*) AS cnt FROM reports WHERE received_on = ?1"
        ).bind(today).first();
        if (countRow && countRow.cnt >= 500) {
          return json({ error: "service_unavailable" }, 503);
        }
      }

      await env.DB.prepare(
        "INSERT INTO reports (id, received_on, kind, reason, note, output, model, app_version) " +
        "VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8) " +
        "ON CONFLICT(id) DO UPDATE SET " +
        "kind = excluded.kind, reason = excluded.reason, note = excluded.note, " +
        "output = excluded.output, model = excluded.model, app_version = excluded.app_version"
      ).bind(
        id, today, parsed.kind, parsed.reason, parsed.note,
        parsed.output, parsed.model, parsed.appVersion
      ).run();
    } catch {
      console.log("report_store_failed");
      return json({ error: "service_unavailable" }, 503);
    }

    return json({ status: "accepted" }, 202);
  },

  async scheduled(controller, env) {
    const cutoff = new Date(Date.now() - 90 * 86_400_000).toISOString().slice(0, 10);
    try {
      await env.DB.prepare(
        "DELETE FROM reports WHERE received_on < ?1"
      ).bind(cutoff).run();
    } catch {
      console.log("report_store_failed");
    }
  },
};
