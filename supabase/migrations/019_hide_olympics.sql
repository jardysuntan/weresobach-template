-- Migration 019: hide-Olympics-until-reveal toggle
--
-- Two new trip-level fields:
--   * olympicsHiddenForGuests — boolean toggle the creator flips when they
--     want to show off the app but keep the actual games list a surprise.
--   * olympicsRevealDate      — optional ISO date (YYYY-MM-DD) so the teaser
--     banner can read "until Friday May 29" instead of just "hidden."
--
-- Also refreshes get_trip_config to surface both fields in tripMeta.

ALTER TABLE trips
  ADD COLUMN IF NOT EXISTS "olympicsHiddenForGuests" BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE trips
  ADD COLUMN IF NOT EXISTS "olympicsRevealDate" TEXT NOT NULL DEFAULT '';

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
    'pointLadder',          t."pointLadder",
    'lastPlacePunishment',  t."lastPlacePunishment",
    'tripMeta', json_build_object(
      'name',                    t.name,
      'tagline',                 t.tagline,
      'startDate',               t."startDate",
      'endDate',                 t."endDate",
      'location',                t.location,
      'weatherSummary',          t."weatherSummary",
      'weatherTemp',             t."weatherTemp",
      'defaultGolfGameMode',     t."defaultGolfGameMode",
      'golfEnabled',             t."golfEnabled",
      'pointsCounterEnabled',    t."pointsCounterEnabled",
      'pointsColumns',           t."pointsColumns",
      'olympicsHiddenForGuests', t."olympicsHiddenForGuests",
      'olympicsRevealDate',      t."olympicsRevealDate"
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
    'pointsCounts',    coalesce((select json_agg(row_to_json(dc))  from points_counts dc         where dc."tripId"  = p_trip_id), '[]'::json),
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

-- Set the Yangzi trip's reveal date so the toggle has a sensible default
-- once flipped on. Friday May 29 = day the Olympics actually run.
UPDATE trips SET "olympicsRevealDate" = '2026-05-29'
  WHERE id = '832cc93f-8b9d-40f2-aced-74447b32e765';

-- Bump Pokémon Pack Battle up to sit among the Standard-tier games.
UPDATE contests SET "orderIndex" = 7
  WHERE id = 'contest_yz_pokemon_packs';
