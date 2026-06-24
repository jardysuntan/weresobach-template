-- Migration 021: organizer-only drinks-counter lock.
--
-- Per-trip toggle the creator flips when they want centralized control
-- of the score (e.g. avoid accidental taps during a heated round).
-- Default FALSE so existing trips are unaffected.
--
-- UI gate is enforced client-side (PointsCell.readOnly). RLS on
-- points_counts stays permissive — the server-side atomic-increment RPC
-- doesn't currently check user identity, and tightening it would require
-- threading auth through the call. For trusted-group context the client
-- gate is sufficient.

ALTER TABLE trips
  ADD COLUMN IF NOT EXISTS "drinksCounterLocked" BOOLEAN NOT NULL DEFAULT FALSE;

-- Refresh the get_trip_config RPC to surface the new field in tripMeta.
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
      'olympicsRevealDate',      t."olympicsRevealDate",
      'drinksCounterLocked',     t."drinksCounterLocked"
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
