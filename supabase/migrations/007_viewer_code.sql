-- ─────────────────────────────────────────────────────────────────────────────
-- WereSoBach — Migration 007: Viewer role
-- ─────────────────────────────────────────────────────────────────────────────
-- Adds:
--   1. trips.viewerCode  — TEXT, separate read-only invite code (parallel to
--      joinCode/organizerCode). Non-UNIQUE: matched only against the loaded
--      trip's codes in JoinCodeScreen, never used as a primary lookup.
--   2. get_trip_config RPC redefinition (emits viewerCode alongside the other
--      codes)
--   3. get_trip_by_join_code RPC redefinition (matches viewerCode AND
--      organizerCode, in addition to joinCode, so a viewer's first-time
--      trip discovery on a fresh device works)
--
-- get_my_trips intentionally not redefined — it uses row_to_json(t.*) which
-- automatically includes the new column.
--
-- Idempotent — safe to re-run.
-- ─────────────────────────────────────────────────────────────────────────────

-- ── 1. trips.viewerCode column ──────────────────────────────────────────────
ALTER TABLE trips ADD COLUMN IF NOT EXISTS "viewerCode" TEXT;
CREATE INDEX IF NOT EXISTS trips_viewer_code_idx ON trips ("viewerCode");


-- ── 2. get_trip_config: include viewerCode in the JSON payload ─────────────
-- Copy of 005's definition with 'viewerCode' field added.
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
    'viewerCode',           t."viewerCode",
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


-- ── 3. get_trip_by_join_code: match any of the three codes ─────────────────
-- A user's first-time trip discovery on a fresh device hits this RPC. To
-- support viewer-code-only joiners (who never have a trip_members row),
-- the RPC must also match viewerCode. Matching organizerCode here too is a
-- correctness fix — it should have always done that.
CREATE OR REPLACE FUNCTION get_trip_by_join_code(p_join_code TEXT)
RETURNS JSON
LANGUAGE SQL
SECURITY DEFINER
AS $$
  SELECT row_to_json(t.*)
  FROM trips t
  WHERE t."joinCode"      = p_join_code
     OR t."organizerCode" = p_join_code
     OR t."viewerCode"    = p_join_code
  LIMIT 1;
$$;
