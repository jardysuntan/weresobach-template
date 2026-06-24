-- ─────────────────────────────────────────────────────────────────────────────
-- WereSoBach — Migration 003: Games admin surface
-- ─────────────────────────────────────────────────────────────────────────────
-- Shipped with the GamesEditorScreen admin UI (Agent C).
--
-- Adds:
--   1. contests.winnerId  — nullable FK to guests(id)
--   2. trips.drinkChallengesEnabled  — trip-level toggle for the weekend
--      drink-challenge pack (defaults false for non-drinking trips)
--   3. superlatives  — new table (trip-scoped voting prompts)
--   4. rps_tournaments  — new table (trip-scoped RPS brackets)
--   5. get_trip_config RPC  — updated to emit superlatives, rpsTournaments,
--      drinkChallengesEnabled alongside the existing payload
--
-- Idempotent — safe to re-run.
-- ─────────────────────────────────────────────────────────────────────────────

-- ── 1. contests.winnerId ────────────────────────────────────────────────────
ALTER TABLE contests
  ADD COLUMN IF NOT EXISTS "winnerId" TEXT REFERENCES guests(id) ON DELETE SET NULL;

-- ── 2. trips.drinkChallengesEnabled ─────────────────────────────────────────
ALTER TABLE trips
  ADD COLUMN IF NOT EXISTS "drinkChallengesEnabled" BOOLEAN NOT NULL DEFAULT false;

-- ── 3. Superlatives ─────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS superlatives (
  id           TEXT PRIMARY KEY,
  "tripId"     UUID NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
  question     TEXT NOT NULL,
  "votingOpen" BOOLEAN NOT NULL DEFAULT false,
  votes        JSONB NOT NULL DEFAULT '{}',
  "createdAt"  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS superlatives_trip_id_idx ON superlatives ("tripId");
ALTER TABLE superlatives ENABLE ROW LEVEL SECURITY;
DO $$ BEGIN
  CREATE POLICY "anon read"  ON superlatives FOR SELECT USING (true);
EXCEPTION WHEN duplicate_object THEN NULL; END $$;
DO $$ BEGIN
  CREATE POLICY "anon write" ON superlatives FOR ALL USING (true) WITH CHECK (true);
EXCEPTION WHEN duplicate_object THEN NULL; END $$;

-- ── 4. RPS tournaments ──────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS rps_tournaments (
  id             TEXT PRIMARY KEY,
  "tripId"       UUID NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
  participants   JSONB NOT NULL DEFAULT '[]',
  rounds         JSONB NOT NULL DEFAULT '[]',
  status         TEXT NOT NULL DEFAULT 'not_started',
  champion       TEXT,
  "runnerUp"     TEXT,
  "thirdPlace"   TEXT,
  "createdAt"    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS rps_tournaments_trip_id_idx ON rps_tournaments ("tripId");
ALTER TABLE rps_tournaments ENABLE ROW LEVEL SECURITY;
DO $$ BEGIN
  CREATE POLICY "anon read"  ON rps_tournaments FOR SELECT USING (true);
EXCEPTION WHEN duplicate_object THEN NULL; END $$;
DO $$ BEGIN
  CREATE POLICY "anon write" ON rps_tournaments FOR ALL USING (true) WITH CHECK (true);
EXCEPTION WHEN duplicate_object THEN NULL; END $$;

-- ── 5. Updated get_trip_config RPC ──────────────────────────────────────────
CREATE OR REPLACE FUNCTION get_trip_config(p_trip_id UUID)
RETURNS JSON
LANGUAGE SQL
SECURITY DEFINER
AS $$
  SELECT json_build_object(
    'version',              1,
    'lastUpdated',          now()::text,
    'joinCode',             t."joinCode",
    'organizerCode',        t."organizerCode",
    'showWeightChallenge',  t."showWeightChallenge",
    'revealedChallenges',   t."revealedChallenges",
    'drinkChallengesEnabled', t."drinkChallengesEnabled",
    'tripMeta', json_build_object(
      'name',            t.name,
      'tagline',         t.tagline,
      'startDate',       t."startDate",
      'endDate',         t."endDate",
      'location',        t.location,
      'weatherSummary',  t."weatherSummary",
      'weatherTemp',     t."weatherTemp"
    ),
    'guests',         coalesce((select json_agg(row_to_json(g))   from guests g                 where g."tripId"  = p_trip_id), '[]'::json),
    'events',         coalesce((select json_agg(row_to_json(e))   from events e                 where e."tripId"  = p_trip_id), '[]'::json),
    'venues',         coalesce((select json_agg(row_to_json(v))   from venues v                 where v."tripId"  = p_trip_id), '[]'::json),
    'golfRounds',     coalesce((select json_agg(row_to_json(r))   from golf_rounds r            where r."tripId"  = p_trip_id), '[]'::json),
    'housings',       coalesce((select json_agg(row_to_json(h))   from housings h               where h."tripId"  = p_trip_id), '[]'::json),
    'decisions',      coalesce((select json_agg(row_to_json(d))   from decisions d              where d."tripId"  = p_trip_id), '[]'::json),
    'updates',        coalesce((select json_agg(row_to_json(u))   from updates u                where u."tripId"  = p_trip_id), '[]'::json),
    'rsvps',          coalesce((select json_agg(row_to_json(r))   from rsvps r                  where r."tripId"  = p_trip_id), '[]'::json),
    'golfScores',     coalesce((select json_agg(row_to_json(s))   from golf_scores s            where s."tripId"  = p_trip_id), '[]'::json),
    'golfTees',       coalesce((select json_agg(row_to_json(tt))  from golf_tees tt             where tt."tripId" = p_trip_id), '[]'::json),
    'drinkCounts',    coalesce((select json_agg(row_to_json(dc))  from drink_counts dc          where dc."tripId" = p_trip_id), '[]'::json),
    'contests',       coalesce((select json_agg(row_to_json(ct))  from contests ct              where ct."tripId" = p_trip_id), '[]'::json),
    'weightEntries',  coalesce((select json_agg(row_to_json(we))  from weight_entries we        where we."tripId" = p_trip_id), '[]'::json),
    'superlatives',   coalesce((select json_agg(row_to_json(sp))  from superlatives sp          where sp."tripId" = p_trip_id), '[]'::json),
    'rpsTournaments', coalesce((select json_agg(row_to_json(rps)) from rps_tournaments rps      where rps."tripId"= p_trip_id), '[]'::json)
  )
  FROM trips t
  WHERE t.id = p_trip_id;
$$;
