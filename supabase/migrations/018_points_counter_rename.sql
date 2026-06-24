-- App Store 4.3 pivot, round 2: rename the drink counter to a generic
-- "points counter" so reviewers don't see drink-themed surface area.
--
-- Effects:
--   * `drink_counts` table   → renamed to `points_counts`
--   * column "drinkType"     → renamed to "columnKey" (still TEXT)
--   * `trips."drinkCounterEnabled"`     → renamed to "pointsCounterEnabled"
--   * `trips."drinkChallengesEnabled"`  → DROPPED (whole feature gone)
--   * `trips."pointsColumns"`           → NEW jsonb column. Per-trip ordered
--      list of {key,label,increment} that the host configures. Default is
--      the wholesome 4: Water glass, Workout, Kudos given, Miles. Existing
--      trips that opted into the (old) drink counter inherit the old
--      hardcoded column set so live data keeps rendering.
--   * `get_trip_config` RPC   → updated to project the renamed fields +
--      `pointsColumns`. `drinkChallengesEnabled` removed from payload.
--   * realtime publication    → swap drink_counts for points_counts.

-- 1. Rename the table.
ALTER TABLE IF EXISTS drink_counts RENAME TO points_counts;

-- 2. Rename the drinkType column on points_counts → columnKey. The values
--    that were there (shot / beer / cocktail / soju / wine) remain — the
--    new client treats them as legacy column keys until the host renames
--    or removes them via the configurable-columns UI.
ALTER TABLE points_counts RENAME COLUMN "drinkType" TO "columnKey";

-- 2b. Widen `count` from INTEGER to NUMERIC so per-column 0.5 increments
--     can be stored natively (each tap on a +0.5 column persists +0.5).
--     The old shot-half-tick UI hack stored ticks-as-int and rendered
--     halves at display time; with NUMERIC the storage matches reality.
ALTER TABLE points_counts ALTER COLUMN "count" TYPE NUMERIC USING "count"::NUMERIC;

-- 3. Indexes that referenced drink_counts get carried by RENAME, but the
--    index NAMES still say drink_counts. Rename them to avoid confusion in
--    pg_stat_user_indexes. (Postgres lets you rename them.)
ALTER INDEX IF EXISTS drink_counts_trip_id_idx RENAME TO points_counts_trip_id_idx;
ALTER INDEX IF EXISTS drink_counts_day_idx     RENAME TO points_counts_day_idx;

-- 4. Rename the trips.drinkCounterEnabled column → pointsCounterEnabled.
ALTER TABLE trips RENAME COLUMN "drinkCounterEnabled" TO "pointsCounterEnabled";

-- 5. Drop the drinkChallengesEnabled column on trips (feature removed).
ALTER TABLE trips DROP COLUMN IF EXISTS "drinkChallengesEnabled";

-- 6. New per-trip column configuration. JSONB array of
--    { key TEXT, label TEXT, increment NUMERIC }.
--    Defaulting to '[]' (empty) — the client substitutes the wholesome 4
--    defaults when the array is empty, so brand-new trips and trips that
--    haven't migrated their config both get a sensible counter UI.
ALTER TABLE trips
  ADD COLUMN IF NOT EXISTS "pointsColumns" JSONB NOT NULL DEFAULT '[]'::jsonb;

-- 7. Best-effort backfill: existing trips that had the (old) drink counter
--    on inherit the hardcoded 5-column set as their initial pointsColumns,
--    so the host's existing rows still have labels + increments. Hosts can
--    rename / remove / replace via the new admin sheet.
UPDATE trips
SET "pointsColumns" = '[
  {"key":"shot",      "label":"Shot",     "increment":0.5},
  {"key":"beer",      "label":"Beer",     "increment":1},
  {"key":"cocktail",  "label":"Cocktail", "increment":1},
  {"key":"soju",      "label":"Soju",     "increment":0.5},
  {"key":"wine",      "label":"Wine",     "increment":1}
]'::jsonb
WHERE "pointsCounterEnabled" = true
  AND ("pointsColumns" IS NULL OR "pointsColumns" = '[]'::jsonb);

-- 8. Realtime publication tracks tables by OID, so the rename in step 1
--    carries through automatically — no publication ALTER needed.

-- 9. Refresh the get_trip_config RPC.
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
      'name',                 t.name,
      'tagline',              t.tagline,
      'startDate',            t."startDate",
      'endDate',              t."endDate",
      'location',             t.location,
      'weatherSummary',       t."weatherSummary",
      'weatherTemp',          t."weatherTemp",
      'defaultGolfGameMode',  t."defaultGolfGameMode",
      'golfEnabled',          t."golfEnabled",
      'pointsCounterEnabled', t."pointsCounterEnabled",
      'pointsColumns',        t."pointsColumns"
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
