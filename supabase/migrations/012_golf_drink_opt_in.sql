-- ─────────────────────────────────────────────────────────────────────────────
-- WereSoBach — Migration 012: trip-level golf + drink-counter opt-in
-- ─────────────────────────────────────────────────────────────────────────────
-- The Create-Trip flow now asks the host two yes/no questions:
--   1. Are you golfing this trip? → if no, hide golf mode picker, golf tab,
--      and handicap setup.
--   2. Tracking drink counts?     → if no, hide the drink counter on the
--      Games tab.
--
-- DB default for both is TRUE so existing trips keep their current behaviour
-- without a manual backfill. Newly-created trips emit the chosen value
-- explicitly when it differs from TRUE.
--
-- Idempotent — safe to re-run.
-- ─────────────────────────────────────────────────────────────────────────────

ALTER TABLE trips
  ADD COLUMN IF NOT EXISTS "golfEnabled" BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE trips
  ADD COLUMN IF NOT EXISTS "drinkCounterEnabled" BOOLEAN NOT NULL DEFAULT TRUE;

-- ── get_trip_config: surface the new toggles inside tripMeta ────────────────
-- Copy of migration 008's definition; the only changes are the two new
-- fields in tripMeta.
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
      'name',                t.name,
      'tagline',             t.tagline,
      'startDate',           t."startDate",
      'endDate',             t."endDate",
      'location',            t.location,
      'weatherSummary',      t."weatherSummary",
      'weatherTemp',         t."weatherTemp",
      'defaultGolfGameMode', t."defaultGolfGameMode",
      'golfEnabled',         t."golfEnabled",
      'drinkCounterEnabled', t."drinkCounterEnabled"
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
