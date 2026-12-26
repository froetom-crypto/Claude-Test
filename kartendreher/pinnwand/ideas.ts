import { createFileRoute } from "@tanstack/react-router";

import { bindings } from "../../lib/bindings.server";

const MAX_TEXT = 300;
const MAX_NAME = 30;
const MAX_NOTES = 500;
const PER_DEVICE_HOUR = 20;
const ALL_PER_DAY = 200;
const HOUR = 3_600_000;

const json = (body: unknown, status = 200) =>
  Response.json(body, { status, headers: { "cache-control": "no-store" } });

const clean = (value: unknown) =>
  typeof value === "string"
    ? value.replace(/[\s\p{Cc}\u202a-\u202e\u2066-\u2069]+/gu, " ").trim()
    : "";

/** Only the hash of the app's random id is stored, so nobody can delete with data from the table. */
async function device(request: Request): Promise<string | null> {
  const id = request.headers.get("x-device") ?? "";
  if (!/^[0-9a-f-]{36}$/.test(id)) return null;
  const hash = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(id));
  return [...new Uint8Array(hash)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

export const Route = createFileRoute("/api/ideas")({
  server: {
    handlers: {
      GET: async ({ request }) => {
        const db = bindings().DB;
        if (!db) return json({ error: "unavailable" }, 503);
        const me = await device(request);
        const { results } = await db
          .prepare("SELECT id, text, name, at, device FROM ideas ORDER BY at DESC, id LIMIT ?")
          .bind(MAX_NOTES)
          .all<{ id: string; text: string; name: string; at: number; device: string }>();
        return json({
          ideas: results.map(({ device: owner, ...idea }) => ({ ...idea, mine: owner === me })),
        });
      },
      POST: async ({ request }) => {
        const db = bindings().DB;
        if (!db) return json({ error: "unavailable" }, 503);
        const me = await device(request);
        if (!me) return json({ error: "device" }, 400);
        const raw = await request.text();
        if (raw.length > 4000) return json({ error: "too_long" }, 413);
        let body: { text?: unknown; name?: unknown } | null;
        try {
          body = JSON.parse(raw);
        } catch {
          return json({ error: "invalid" }, 400);
        }
        const text = clean(body?.text);
        const name = clean(body?.name);
        if (!text) return json({ error: "empty" }, 400);
        if (text.length > MAX_TEXT || name.length > MAX_NAME) return json({ error: "too_long" }, 413);
        const now = Date.now();
        const id = crypto.randomUUID();
        // One statement, so parallel requests cannot slip past the limits
        const done = await db
          .prepare(
            `INSERT INTO ideas (id, text, name, device, at)
             SELECT ?1, ?2, ?3, ?4, ?5
             WHERE (SELECT COUNT(*) FROM ideas) < ?6
               AND (SELECT COUNT(*) FROM ideas WHERE at > ?7) < ?8
               AND (SELECT COUNT(*) FROM ideas WHERE device = ?4 AND at > ?9) < ?10`,
          )
          .bind(id, text, name, me, now, MAX_NOTES, now - 24 * HOUR, ALL_PER_DAY, now - HOUR, PER_DEVICE_HOUR)
          .run();
        return done.meta.changes ? json({ id }, 201) : json({ error: "full" }, 429);
      },
      DELETE: async ({ request }) => {
        const db = bindings().DB;
        if (!db) return json({ error: "unavailable" }, 503);
        const me = await device(request);
        const id = new URL(request.url).searchParams.get("id") ?? "";
        if (!me || !id) return json({ error: "invalid" }, 400);
        const done = await db.prepare("DELETE FROM ideas WHERE id = ? AND device = ?").bind(id, me).run();
        return done.meta.changes ? json({ ok: true }) : json({ error: "not_found" }, 404);
      },
    },
  },
});
