# parse-trip-doc

Edge Function that turns a user-uploaded trip document into structured rows
ready for the review-before-insert screen.

## Deploy

```bash
cd /Users/jaredtanpersonal/Projects/discord-claude-bot-apps/WereSoBach
supabase functions deploy parse-trip-doc

# One-time secrets (replace with your actual values):
supabase secrets set BRIDGE_URL="https://your-bridge.example.com"
supabase secrets set BRIDGE_TOKEN="sk_live_..."
```

## Local test

```bash
supabase functions serve parse-trip-doc --env-file ./supabase/.env.local

# then POST to it:
curl -X POST http://localhost:54321/functions/v1/parse-trip-doc \
  -H "Authorization: Bearer <supabase-user-jwt>" \
  -H "Content-Type: application/json" \
  -d '{"doc_text": "Paris trip June 10-15. Alice, Bob visiting Louvre day 1."}'
```

`./supabase/.env.local` should contain:

```
BRIDGE_URL=http://host.docker.internal:8100   # if bridge runs on your host
BRIDGE_TOKEN=sk_live_...
```

## Response shape

```json
{
  "parsed": {
    "trip_meta": { "name": "...", "startDate": "...", "endDate": "..." },
    "guests":    [{ "id": "alice", "name": "Alice", ... }],
    "venues":    [{ "id": "louvre", "name": "Louvre", ... }],
    "events":    [{ "id": "e1", "title": "Louvre visit", "date": "...", "venueId": "louvre" }],
    "housings":  [],
    "decisions": []
  },
  "provider": "groq",
  "model": "llama-3.3-70b-versatile",
  "warnings": ["event \"..\" references unknown venueId \"..\""]
}
```

The client **must** show each table for review before writing to Supabase —
the function never writes to the DB itself.

## Phase 2: BYO user keys

Current v1 uses the bridge's admin LLM credential for every user. To support
per-user BYO keys later:

1. Add `user_llm_secrets` table in Supabase (encrypted, RLS-scoped to auth.uid()).
2. Fetch the caller's key here via a service-role `supabase.createClient()`.
3. Port the key-prefix provider detection from `llm_providers.py` into Deno and
   call the provider directly — skip the bridge entirely for BYO users.
