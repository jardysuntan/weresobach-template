// parse-trip-doc — Supabase Edge Function (Deno).
//
// Client uploads a document (markdown / plain text) plus a requested targetTables
// list. This function holds the canonical JSON schema for each table and proxies
// to the bridge's /api/v1/extract endpoint, returning parsed-but-uncommitted rows
// for the client's review-before-insert screen.
//
// Env secrets (set via `supabase secrets set ...`):
//   BRIDGE_URL      — e.g. https://your-bridge.example.com  (no trailing slash)
//   BRIDGE_TOKEN    — bridge API key (sk_live_... or legacy .api-token)
//
// Request (POST):
//   {
//     "doc_text": "raw document contents",
//     "trip_id": "<optional, for logging>",
//     "target_tables": ["trip_meta","guests","venues","events","housings"]
//       // optional; default = all
//   }
//
// Response (success):
//   {
//     "parsed": { trip_meta: {...}, guests: [...], venues: [...], ... },
//     "provider": "groq", "model": "llama-3.3-70b-versatile",
//     "warnings": []
//   }
//
// Response (error): { "error": "message" } with HTTP 4xx/5xx.
//
// Auth: caller must be a signed-in Supabase user (standard Edge Function JWT
// check via the `Authorization: Bearer <jwt>` header; Supabase validates it).

import { serve } from "https://deno.land/std@0.224.0/http/server.ts";

// ── Canonical extraction schema (mirrors WereSoBach supabase/schema.sql) ────

const TRIP_SCHEMA = {
  type: "object",
  properties: {
    trip_meta: {
      type: "object",
      description: "Single-row metadata about the trip.",
      properties: {
        name: { type: "string", description: "Trip name, e.g. 'Paris Summer 2026'" },
        startDate: { type: "string", description: "ISO 8601 date (YYYY-MM-DD)" },
        endDate: { type: "string", description: "ISO 8601 date (YYYY-MM-DD)" },
        destination: { type: "string" },
        joinCode: { type: "string", description: "short shareable join code if mentioned" },
      },
    },
    guests: {
      type: "array",
      items: {
        type: "object",
        properties: {
          id: { type: "string", description: "slug-style unique id, lowercase" },
          name: { type: "string" },
          nickname: { type: "string" },
          role: { type: "string", description: "e.g. 'organizer', 'guest'" },
          instagram: { type: "string" },
          arrivalDate: { type: "string" },
          departureDate: { type: "string" },
          isGolfer: { type: "boolean" },
          handicap: { type: "number" },
        },
        required: ["id", "name"],
      },
    },
    venues: {
      type: "array",
      items: {
        type: "object",
        properties: {
          id: { type: "string", description: "slug-style unique id" },
          name: { type: "string" },
          address: { type: "string" },
          type: { type: "string", description: "e.g. 'restaurant', 'bar', 'golf', 'hotel', 'attraction'" },
          url: { type: "string" },
          phone: { type: "string" },
        },
        required: ["id", "name"],
      },
    },
    events: {
      type: "array",
      items: {
        type: "object",
        properties: {
          id: { type: "string" },
          title: { type: "string" },
          description: { type: "string" },
          date: { type: "string", description: "ISO 8601 date" },
          startTime: { type: "string", description: "HH:MM 24h" },
          endTime: { type: "string", description: "HH:MM 24h" },
          venueId: { type: "string", description: "must match a venue.id above if known" },
          type: { type: "string", description: "e.g. 'meal', 'activity', 'transport'" },
          category: { type: "string" },
        },
        required: ["id", "title", "date"],
      },
    },
    housings: {
      type: "array",
      items: {
        type: "object",
        properties: {
          id: { type: "string" },
          venueId: { type: "string" },
          type: { type: "string", description: "e.g. 'hotel', 'airbnb', 'hostel'" },
          checkIn: { type: "string" },
          checkOut: { type: "string" },
          confirmationNumber: { type: "string" },
          notes: { type: "string" },
        },
        required: ["id", "venueId", "checkIn", "checkOut"],
      },
    },
    decisions: {
      type: "array",
      items: {
        type: "object",
        properties: {
          id: { type: "string" },
          question: { type: "string" },
          options: { type: "array", items: { type: "string" } },
          deadline: { type: "string" },
        },
        required: ["id", "question"],
      },
    },
  },
};

// Build a schema subset for the client's requested target_tables.
function narrowSchema(targets: string[]): Record<string, unknown> {
  const allKeys = Object.keys(TRIP_SCHEMA.properties);
  const keep = targets.length === 0 ? allKeys : targets.filter((t) => allKeys.includes(t));
  const properties: Record<string, unknown> = {};
  for (const k of keep) {
    // deno-lint-ignore no-explicit-any
    properties[k] = (TRIP_SCHEMA.properties as any)[k];
  }
  return { type: "object", properties };
}

// ── CORS (mobile/web clients will CORS-preflight) ──────────────────────────

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

// ── Handler ────────────────────────────────────────────────────────────────

serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: CORS_HEADERS });
  }
  if (req.method !== "POST") {
    return json({ error: "POST only" }, 405);
  }

  // Supabase automatically validates the JWT when `verify_jwt=true` is set in
  // the function's config (default). So if we're here, the caller is a real
  // signed-in user. We still read the header in case we want the user id later.
  const authHeader = req.headers.get("authorization") || "";
  if (!authHeader.startsWith("Bearer ")) {
    return json({ error: "Missing Bearer token" }, 401);
  }

  const bridgeUrl = Deno.env.get("BRIDGE_URL");
  const bridgeToken = Deno.env.get("BRIDGE_TOKEN");
  if (!bridgeUrl || !bridgeToken) {
    return json({ error: "Server misconfigured: BRIDGE_URL/BRIDGE_TOKEN not set" }, 500);
  }

  let body: { doc_text?: string; trip_id?: string; target_tables?: string[] };
  try {
    body = await req.json();
  } catch {
    return json({ error: "Invalid JSON body" }, 400);
  }

  const docText = (body.doc_text || "").trim();
  if (!docText) return json({ error: "doc_text is required" }, 400);
  if (docText.length > 200_000) {
    return json({ error: "doc_text too large (>200k chars). Chunk it client-side." }, 413);
  }

  const targets = Array.isArray(body.target_tables) ? body.target_tables : [];
  const schema = narrowSchema(targets);

  // Call the bridge
  const bridgeResp = await fetch(`${bridgeUrl}/api/v1/extract`, {
    method: "POST",
    headers: {
      "Authorization": `Bearer ${bridgeToken}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      text: docText,
      json_schema: schema,
      temperature: 0.1,
      system_prompt: [
        "You are extracting trip-planning data from a user-provided document.",
        "Output ONLY a JSON object matching the schema. No prose, no markdown fences.",
        "Rules:",
        "- Generate stable slug-style ids (lowercase, hyphens, no spaces) when not provided.",
        "- Use consistent ids so event.venueId matches an actual venue.id you emitted.",
        "- Dates must be ISO 8601 (YYYY-MM-DD). Times HH:MM 24h.",
        "- If a field is not present in the document, omit it (do NOT invent data).",
      ].join("\n"),
    }),
  });

  if (!bridgeResp.ok) {
    const errText = await bridgeResp.text();
    return json({ error: `Bridge HTTP ${bridgeResp.status}: ${errText.slice(0, 500)}` }, 502);
  }

  const bridgeJson = await bridgeResp.json();
  if (bridgeJson.error) {
    return json({ error: `Extraction failed: ${bridgeJson.error_message}`, provider: bridgeJson.provider }, 502);
  }

  const parsed = bridgeJson.data || {};
  const warnings = validateReferentialIntegrity(parsed);

  return json({
    parsed,
    provider: bridgeJson.provider,
    model: bridgeJson.model,
    warnings,
  });
});

// ── Helpers ────────────────────────────────────────────────────────────────

function json(obj: unknown, status = 200): Response {
  return new Response(JSON.stringify(obj, null, 2), {
    status,
    headers: { "Content-Type": "application/json", ...CORS_HEADERS },
  });
}

// Soft-validate: flag event.venueId and housings.venueId that don't resolve,
// so the review UI can highlight them. Does NOT block the response.
// deno-lint-ignore no-explicit-any
function validateReferentialIntegrity(parsed: any): string[] {
  const warnings: string[] = [];
  const venueIds = new Set<string>((parsed.venues || []).map((v: any) => v.id).filter(Boolean));
  const guestIds = new Set<string>((parsed.guests || []).map((g: any) => g.id).filter(Boolean));

  for (const e of parsed.events || []) {
    if (e.venueId && !venueIds.has(e.venueId)) {
      warnings.push(`event "${e.title ?? e.id}" references unknown venueId "${e.venueId}"`);
    }
  }
  for (const h of parsed.housings || []) {
    if (h.venueId && !venueIds.has(h.venueId)) {
      warnings.push(`housing "${h.id}" references unknown venueId "${h.venueId}"`);
    }
  }
  // Flag duplicate ids per table.
  for (const tbl of ["guests", "venues", "events", "housings"]) {
    const seen = new Set<string>();
    for (const row of parsed[tbl] || []) {
      if (row.id && seen.has(row.id)) warnings.push(`duplicate id in ${tbl}: ${row.id}`);
      if (row.id) seen.add(row.id);
    }
  }
  // Pointless reference to guestIds just to not lint-warn; future: RSVP validation.
  void guestIds;
  return warnings;
}
