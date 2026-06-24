-- ─────────────────────────────────────────────────────────────────────────────
-- WereSoBach — Migration 005: Olympics scoring + team contests
-- ─────────────────────────────────────────────────────────────────────────────
-- Adds:
--   1. trips.pointLadder         — JSONB Mario-Kart-style ladder (24 places)
--   2. trips.lastPlacePunishment — optional free-text trip default
--   3. contests.gameType         — built-in chip enum (smash_bros / beer_die /
--      beer_ball / beer_pong / flip_cup / yangzi_jeopardy / popsicle_relay /
--      golf_scramble / golf_wolf / golf_skins / olympics_event / custom)
--   4. contests.rules            — TEXT (free-form rules description)
--   5. contests.topNAwarded      — INT, default 3
--   6. contests.punishLast       — BOOL, default false
--   7. contests.pointLadder      — JSONB, nullable (overrides trip default)
--   8. contests.prizes           — JSONB, e.g. {"1":"...", "2":"...", "last":"..."}
--   9. contests.isTeamGame       — BOOL, default false
--  10. contest_teams             — new table, only used when isTeamGame=true
--  11. contest_results           — new table, one row per (contestId, playerId)
--      with place + computed points. Replaces single contests.winnerId for
--      Olympics scoring; the old winnerId stays around for back-compat reads.
--  12. get_trip_config RPC       — emits trips.pointLadder + lastPlacePunishment
--      + contestTeams[] + contestResults[]
--
-- Idempotent — safe to re-run.
-- ─────────────────────────────────────────────────────────────────────────────

-- ── 1+2. trips.pointLadder + lastPlacePunishment ────────────────────────────
ALTER TABLE trips
  ADD COLUMN IF NOT EXISTS "pointLadder" JSONB NOT NULL DEFAULT
    '{"places":[15,12,10,9,9,8,8,7,7,6,6,6,5,5,5,4,4,4,3,3,3,2,2,1],"beyond":1,"last":-2}'::jsonb;

ALTER TABLE trips
  ADD COLUMN IF NOT EXISTS "lastPlacePunishment" TEXT;

-- ── 3-9. contests fields ────────────────────────────────────────────────────
ALTER TABLE contests
  ADD COLUMN IF NOT EXISTS "gameType"      TEXT NOT NULL DEFAULT 'custom';
ALTER TABLE contests
  ADD COLUMN IF NOT EXISTS rules           TEXT;
ALTER TABLE contests
  ADD COLUMN IF NOT EXISTS "topNAwarded"   INT  NOT NULL DEFAULT 3;
ALTER TABLE contests
  ADD COLUMN IF NOT EXISTS "punishLast"    BOOLEAN NOT NULL DEFAULT false;
ALTER TABLE contests
  ADD COLUMN IF NOT EXISTS "pointLadder"   JSONB;
ALTER TABLE contests
  ADD COLUMN IF NOT EXISTS prizes          JSONB NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE contests
  ADD COLUMN IF NOT EXISTS "isTeamGame"    BOOLEAN NOT NULL DEFAULT false;

-- ── 10. contest_teams ───────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS contest_teams (
  id           TEXT PRIMARY KEY,
  "tripId"     UUID NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
  "contestId"  TEXT NOT NULL REFERENCES contests(id) ON DELETE CASCADE,
  name         TEXT NOT NULL,
  color        TEXT,
  "memberIds"  JSONB NOT NULL DEFAULT '[]',
  "createdAt"  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS contest_teams_trip_id_idx    ON contest_teams ("tripId");
CREATE INDEX IF NOT EXISTS contest_teams_contest_id_idx ON contest_teams ("contestId");
ALTER TABLE contest_teams ENABLE ROW LEVEL SECURITY;
DO $$ BEGIN
  CREATE POLICY "anon read"  ON contest_teams FOR SELECT USING (true);
EXCEPTION WHEN duplicate_object THEN NULL; END $$;
DO $$ BEGIN
  CREATE POLICY "anon write" ON contest_teams FOR ALL USING (true) WITH CHECK (true);
EXCEPTION WHEN duplicate_object THEN NULL; END $$;

-- ── 11. contest_results ─────────────────────────────────────────────────────
-- One row per (contestId, playerId). For team contests, every player on a
-- team gets the same `place` + the corresponding ladder points; teamId tags
-- which team. For solo contests, teamId is null.
--
-- `place`: 1, 2, 3, … for podium ladder positions.
--          -1 = last-place punishment (incurs `last` from the ladder, e.g. -2).
CREATE TABLE IF NOT EXISTS contest_results (
  id           TEXT PRIMARY KEY,
  "tripId"     UUID NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
  "contestId"  TEXT NOT NULL REFERENCES contests(id) ON DELETE CASCADE,
  "playerId"   TEXT NOT NULL REFERENCES guests(id)   ON DELETE CASCADE,
  "teamId"     TEXT REFERENCES contest_teams(id)     ON DELETE SET NULL,
  place        INT  NOT NULL,
  points       INT  NOT NULL,
  "createdAt"  TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE ("contestId", "playerId")
);
CREATE INDEX IF NOT EXISTS contest_results_trip_id_idx    ON contest_results ("tripId");
CREATE INDEX IF NOT EXISTS contest_results_contest_id_idx ON contest_results ("contestId");
CREATE INDEX IF NOT EXISTS contest_results_player_id_idx  ON contest_results ("playerId");
ALTER TABLE contest_results ENABLE ROW LEVEL SECURITY;
DO $$ BEGIN
  CREATE POLICY "anon read"  ON contest_results FOR SELECT USING (true);
EXCEPTION WHEN duplicate_object THEN NULL; END $$;
DO $$ BEGIN
  CREATE POLICY "anon write" ON contest_results FOR ALL USING (true) WITH CHECK (true);
EXCEPTION WHEN duplicate_object THEN NULL; END $$;

-- ── 12. Updated get_trip_config RPC ─────────────────────────────────────────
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
    'pointLadder',          t."pointLadder",
    'lastPlacePunishment',  t."lastPlacePunishment",
    'tripMeta', json_build_object(
      'name',            t.name,
      'tagline',         t.tagline,
      'startDate',       t."startDate",
      'endDate',         t."endDate",
      'location',        t.location,
      'weatherSummary',  t."weatherSummary",
      'weatherTemp',     t."weatherTemp"
    ),
    'guests',          coalesce((select json_agg(row_to_json(g))   from guests g                 where g."tripId"   = p_trip_id), '[]'::json),
    'events',          coalesce((select json_agg(row_to_json(e))   from events e                 where e."tripId"   = p_trip_id), '[]'::json),
    'venues',          coalesce((select json_agg(row_to_json(v))   from venues v                 where v."tripId"   = p_trip_id), '[]'::json),
    'golfRounds',      coalesce((select json_agg(row_to_json(r))   from golf_rounds r            where r."tripId"   = p_trip_id), '[]'::json),
    'housings',        coalesce((select json_agg(row_to_json(h))   from housings h               where h."tripId"   = p_trip_id), '[]'::json),
    'decisions',       coalesce((select json_agg(row_to_json(d))   from decisions d              where d."tripId"   = p_trip_id), '[]'::json),
    'updates',         coalesce((select json_agg(row_to_json(u))   from updates u                where u."tripId"   = p_trip_id), '[]'::json),
    'rsvps',           coalesce((select json_agg(row_to_json(r))   from rsvps r                  where r."tripId"   = p_trip_id), '[]'::json),
    'golfScores',      coalesce((select json_agg(row_to_json(s))   from golf_scores s            where s."tripId"   = p_trip_id), '[]'::json),
    'golfTees',        coalesce((select json_agg(row_to_json(tt))  from golf_tees tt             where tt."tripId"  = p_trip_id), '[]'::json),
    'drinkCounts',     coalesce((select json_agg(row_to_json(dc))  from drink_counts dc          where dc."tripId"  = p_trip_id), '[]'::json),
    'contests',        coalesce((select json_agg(row_to_json(ct))  from contests ct              where ct."tripId"  = p_trip_id), '[]'::json),
    'weightEntries',   coalesce((select json_agg(row_to_json(we))  from weight_entries we        where we."tripId"  = p_trip_id), '[]'::json),
    'superlatives',    coalesce((select json_agg(row_to_json(sp))  from superlatives sp          where sp."tripId"  = p_trip_id), '[]'::json),
    'rpsTournaments',  coalesce((select json_agg(row_to_json(rps)) from rps_tournaments rps      where rps."tripId" = p_trip_id), '[]'::json),
    'contestTeams',    coalesce((select json_agg(row_to_json(tm))  from contest_teams tm         where tm."tripId"  = p_trip_id), '[]'::json),
    'contestResults',  coalesce((select json_agg(row_to_json(cr))  from contest_results cr       where cr."tripId"  = p_trip_id), '[]'::json)
  )
  FROM trips t
  WHERE t.id = p_trip_id;
$$;
