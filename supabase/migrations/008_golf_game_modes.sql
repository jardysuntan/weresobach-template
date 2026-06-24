-- ─────────────────────────────────────────────────────────────────────────────
-- WereSoBach — Migration 008: Golf game modes
-- ─────────────────────────────────────────────────────────────────────────────
-- Adds:
--   1. golf_rounds.gameMode       TEXT, default 'stroke_play'. Per-round mode.
--   2. golf_rounds.gameConfig     JSONB, default '{}'. Mode-specific tuning
--                                 (mulligans, must-use-shots, team format, …).
--   3. trips.defaultGolfGameMode  TEXT, default 'stroke_play'. Used by the
--                                 admin editor's "Add round" flow as the
--                                 starting value when a round has no mode yet.
--   4. Best-effort backfill of gameMode from the existing free-text `format`.
--   5. get_trip_config RPC redefined to surface `defaultGolfGameMode` inside
--      tripMeta. golf_rounds emits the new columns automatically via
--      row_to_json(r), so no change needed there.
--
-- Idempotent — safe to re-run.
-- ─────────────────────────────────────────────────────────────────────────────

-- ── 1+2. golf_rounds columns ────────────────────────────────────────────────
ALTER TABLE golf_rounds ADD COLUMN IF NOT EXISTS "gameMode" TEXT NOT NULL DEFAULT 'stroke_play';
ALTER TABLE golf_rounds ADD COLUMN IF NOT EXISTS "gameConfig" JSONB NOT NULL DEFAULT '{}'::jsonb;

-- ── 3. trips column ─────────────────────────────────────────────────────────
ALTER TABLE trips ADD COLUMN IF NOT EXISTS "defaultGolfGameMode" TEXT NOT NULL DEFAULT 'stroke_play';

-- ── 4. Backfill gameMode from the legacy free-text `format` column ──────────
-- Only touches rows still on the default; admin edits take priority.
UPDATE golf_rounds
   SET "gameMode" = 'scramble'
 WHERE "gameMode" = 'stroke_play'
   AND lower(coalesce("format", '')) LIKE '%scramble%';

UPDATE golf_rounds
   SET "gameMode" = 'match_play'
 WHERE "gameMode" = 'stroke_play'
   AND lower(coalesce("format", '')) LIKE '%match%';

UPDATE golf_rounds
   SET "gameMode" = 'vegas'
 WHERE "gameMode" = 'stroke_play'
   AND lower(coalesce("format", '')) LIKE '%vegas%';

-- ── 5. get_trip_config: surface defaultGolfGameMode in tripMeta ─────────────
-- Copy of 007's definition; the only change is the new field in tripMeta.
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
      'defaultGolfGameMode', t."defaultGolfGameMode"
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
