-- ─────────────────────────────────────────────────────────────────────────────
-- WereSoBach — Migration 001: Multi-tenant support
-- ─────────────────────────────────────────────────────────────────────────────
-- This migration converts the single-trip schema into a multi-trip schema.
--
-- What it does:
--   1. Creates `trips` table (trip metadata)
--   2. Creates `trip_members` table (who belongs to which trip)
--   3. Adds `trip_id` column to all existing data tables
--   4. Backfills the existing Yangzi trip's data with a trip_id
--   5. Creates new `get_trip_config(trip_id)` RPC
--   6. Keeps old `get_app_config()` RPC as a wrapper for backward compat
--
-- SAFETY:
--   - All ALTER TABLE operations use IF NOT EXISTS
--   - UPDATE statements only affect rows WHERE trip_id IS NULL
--   - Idempotent — safe to re-run
--
-- HOW TO APPLY:
--   Paste this into Supabase SQL Editor → Run
-- ─────────────────────────────────────────────────────────────────────────────


-- ── 1. Trips table ──────────────────────────────────────────────────────────

CREATE TABLE IF NOT EXISTS trips (
  id                     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  name                   TEXT NOT NULL,
  tagline                TEXT NOT NULL DEFAULT '',
  "startDate"            TEXT NOT NULL,               -- ISO "2026-05-27"
  "endDate"              TEXT NOT NULL,               -- ISO "2026-06-01"
  location               TEXT NOT NULL DEFAULT '',
  "weatherSummary"       TEXT NOT NULL DEFAULT '',
  "weatherTemp"          TEXT NOT NULL DEFAULT '',
  "joinCode"             TEXT UNIQUE,
  "organizerCode"        TEXT,
  "showWeightChallenge"  BOOLEAN NOT NULL DEFAULT false,
  "revealedChallenges"   JSONB NOT NULL DEFAULT '[]',
  "challengeConfig"      JSONB NOT NULL DEFAULT '{}',
  "createdAt"            TIMESTAMPTZ NOT NULL DEFAULT now(),
  "createdBy"            TEXT                          -- user_id of creator (nullable until auth)
);

CREATE INDEX IF NOT EXISTS trips_join_code_idx ON trips ("joinCode");


-- ── 2. Trip members ─────────────────────────────────────────────────────────

CREATE TABLE IF NOT EXISTS trip_members (
  id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  "tripId"   UUID NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
  "userId"   UUID,                                     -- nullable until auth lands
  "guestId"  TEXT,                                     -- matches guests.id
  role       TEXT NOT NULL DEFAULT 'attendee',         -- 'attendee' | 'organizer'
  "joinedAt" TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS trip_members_trip_id_idx ON trip_members ("tripId");
CREATE INDEX IF NOT EXISTS trip_members_user_id_idx ON trip_members ("userId");


-- ── 3. Add trip_id to all existing data tables ─────────────────────────────

ALTER TABLE guests         ADD COLUMN IF NOT EXISTS "tripId" UUID REFERENCES trips(id) ON DELETE CASCADE;
ALTER TABLE venues         ADD COLUMN IF NOT EXISTS "tripId" UUID REFERENCES trips(id) ON DELETE CASCADE;
ALTER TABLE events         ADD COLUMN IF NOT EXISTS "tripId" UUID REFERENCES trips(id) ON DELETE CASCADE;
ALTER TABLE golf_rounds    ADD COLUMN IF NOT EXISTS "tripId" UUID REFERENCES trips(id) ON DELETE CASCADE;
ALTER TABLE housings       ADD COLUMN IF NOT EXISTS "tripId" UUID REFERENCES trips(id) ON DELETE CASCADE;
ALTER TABLE rsvps          ADD COLUMN IF NOT EXISTS "tripId" UUID REFERENCES trips(id) ON DELETE CASCADE;
ALTER TABLE decisions      ADD COLUMN IF NOT EXISTS "tripId" UUID REFERENCES trips(id) ON DELETE CASCADE;
ALTER TABLE updates        ADD COLUMN IF NOT EXISTS "tripId" UUID REFERENCES trips(id) ON DELETE CASCADE;
ALTER TABLE golf_tees      ADD COLUMN IF NOT EXISTS "tripId" UUID REFERENCES trips(id) ON DELETE CASCADE;
ALTER TABLE golf_scores    ADD COLUMN IF NOT EXISTS "tripId" UUID REFERENCES trips(id) ON DELETE CASCADE;
ALTER TABLE drink_counts   ADD COLUMN IF NOT EXISTS "tripId" UUID REFERENCES trips(id) ON DELETE CASCADE;
ALTER TABLE weight_entries ADD COLUMN IF NOT EXISTS "tripId" UUID REFERENCES trips(id) ON DELETE CASCADE;
ALTER TABLE contests       ADD COLUMN IF NOT EXISTS "tripId" UUID REFERENCES trips(id) ON DELETE CASCADE;

-- Indexes for trip_id lookups
CREATE INDEX IF NOT EXISTS guests_trip_id_idx         ON guests ("tripId");
CREATE INDEX IF NOT EXISTS venues_trip_id_idx         ON venues ("tripId");
CREATE INDEX IF NOT EXISTS events_trip_id_idx         ON events ("tripId");
CREATE INDEX IF NOT EXISTS golf_rounds_trip_id_idx    ON golf_rounds ("tripId");
CREATE INDEX IF NOT EXISTS housings_trip_id_idx       ON housings ("tripId");
CREATE INDEX IF NOT EXISTS rsvps_trip_id_idx          ON rsvps ("tripId");
CREATE INDEX IF NOT EXISTS decisions_trip_id_idx      ON decisions ("tripId");
CREATE INDEX IF NOT EXISTS updates_trip_id_idx        ON updates ("tripId");
CREATE INDEX IF NOT EXISTS golf_tees_trip_id_idx      ON golf_tees ("tripId");
CREATE INDEX IF NOT EXISTS golf_scores_trip_id_idx    ON golf_scores ("tripId");
CREATE INDEX IF NOT EXISTS drink_counts_trip_id_idx   ON drink_counts ("tripId");
CREATE INDEX IF NOT EXISTS weight_entries_trip_id_idx ON weight_entries ("tripId");
CREATE INDEX IF NOT EXISTS contests_trip_id_idx       ON contests ("tripId");


-- ── 4. Backfill: create the Yangzi trip and assign existing rows to it ─────

DO $$
DECLARE
  yangzi_trip_id UUID;
BEGIN
  -- Only run if there are rows without a tripId (idempotent)
  IF EXISTS (SELECT 1 FROM guests WHERE "tripId" IS NULL) THEN

    -- Create the Yangzi trip from existing app_meta
    INSERT INTO trips (
      name, tagline, "startDate", "endDate", location,
      "weatherSummary", "weatherTemp",
      "joinCode", "organizerCode", "showWeightChallenge", "revealedChallenges"
    )
    SELECT
      'Yangzi He''s so Bach',
      'Golf-first. Party weekend.',
      '2026-05-27',
      '2026-06-01',
      'Las Vegas, late May',
      'Dry and sunny. Pack sunscreen.',
      '90-95 F',
      m."joinCode",
      m."organizerCode",
      m."showWeightChallenge",
      m."revealedChallenges"
    FROM app_meta m
    LIMIT 1
    RETURNING id INTO yangzi_trip_id;

    -- Backfill all tables with the new trip_id
    UPDATE guests         SET "tripId" = yangzi_trip_id WHERE "tripId" IS NULL;
    UPDATE venues         SET "tripId" = yangzi_trip_id WHERE "tripId" IS NULL;
    UPDATE events         SET "tripId" = yangzi_trip_id WHERE "tripId" IS NULL;
    UPDATE golf_rounds    SET "tripId" = yangzi_trip_id WHERE "tripId" IS NULL;
    UPDATE housings       SET "tripId" = yangzi_trip_id WHERE "tripId" IS NULL;
    UPDATE rsvps          SET "tripId" = yangzi_trip_id WHERE "tripId" IS NULL;
    UPDATE decisions      SET "tripId" = yangzi_trip_id WHERE "tripId" IS NULL;
    UPDATE updates        SET "tripId" = yangzi_trip_id WHERE "tripId" IS NULL;
    UPDATE golf_tees      SET "tripId" = yangzi_trip_id WHERE "tripId" IS NULL;
    UPDATE golf_scores    SET "tripId" = yangzi_trip_id WHERE "tripId" IS NULL;
    UPDATE drink_counts   SET "tripId" = yangzi_trip_id WHERE "tripId" IS NULL;
    UPDATE weight_entries SET "tripId" = yangzi_trip_id WHERE "tripId" IS NULL;
    UPDATE contests       SET "tripId" = yangzi_trip_id WHERE "tripId" IS NULL;

    -- Add existing guests as trip members
    INSERT INTO trip_members ("tripId", "guestId", role)
    SELECT yangzi_trip_id, id, CASE WHEN role = 'organizer' THEN 'organizer' ELSE 'attendee' END
    FROM guests
    ON CONFLICT DO NOTHING;

    RAISE NOTICE 'Backfilled existing data to Yangzi trip: %', yangzi_trip_id;
  ELSE
    RAISE NOTICE 'Skipping backfill: trip_id already populated';
  END IF;
END $$;


-- ── 5. Now make trip_id NOT NULL on all tables (data is backfilled) ─────────

ALTER TABLE guests         ALTER COLUMN "tripId" SET NOT NULL;
ALTER TABLE venues         ALTER COLUMN "tripId" SET NOT NULL;
ALTER TABLE events         ALTER COLUMN "tripId" SET NOT NULL;
ALTER TABLE golf_rounds    ALTER COLUMN "tripId" SET NOT NULL;
ALTER TABLE housings       ALTER COLUMN "tripId" SET NOT NULL;
ALTER TABLE rsvps          ALTER COLUMN "tripId" SET NOT NULL;
ALTER TABLE decisions      ALTER COLUMN "tripId" SET NOT NULL;
ALTER TABLE updates        ALTER COLUMN "tripId" SET NOT NULL;
ALTER TABLE golf_tees      ALTER COLUMN "tripId" SET NOT NULL;
ALTER TABLE golf_scores    ALTER COLUMN "tripId" SET NOT NULL;
ALTER TABLE drink_counts   ALTER COLUMN "tripId" SET NOT NULL;
ALTER TABLE weight_entries ALTER COLUMN "tripId" SET NOT NULL;
ALTER TABLE contests       ALTER COLUMN "tripId" SET NOT NULL;


-- ── 6. New trip-scoped RPC ──────────────────────────────────────────────────

CREATE OR REPLACE FUNCTION get_trip_config(p_trip_id UUID)
RETURNS JSON
LANGUAGE SQL
SECURITY DEFINER
AS $$
  SELECT json_build_object(
    'version',       1,
    'lastUpdated',   now()::text,
    'joinCode',      t."joinCode",
    'organizerCode', t."organizerCode",
    'showWeightChallenge', t."showWeightChallenge",
    'revealedChallenges',  t."revealedChallenges",
    'tripMeta', json_build_object(
      'name',            t.name,
      'tagline',         t.tagline,
      'startDate',       t."startDate",
      'endDate',         t."endDate",
      'location',        t.location,
      'weatherSummary',  t."weatherSummary",
      'weatherTemp',     t."weatherTemp"
    ),
    'guests',        coalesce((select json_agg(row_to_json(g)) from guests g         where g."tripId" = p_trip_id), '[]'::json),
    'events',        coalesce((select json_agg(row_to_json(e)) from events e         where e."tripId" = p_trip_id), '[]'::json),
    'venues',        coalesce((select json_agg(row_to_json(v)) from venues v         where v."tripId" = p_trip_id), '[]'::json),
    'golfRounds',    coalesce((select json_agg(row_to_json(r)) from golf_rounds r    where r."tripId" = p_trip_id), '[]'::json),
    'housings',      coalesce((select json_agg(row_to_json(h)) from housings h       where h."tripId" = p_trip_id), '[]'::json),
    'decisions',     coalesce((select json_agg(row_to_json(d)) from decisions d      where d."tripId" = p_trip_id), '[]'::json),
    'updates',       coalesce((select json_agg(row_to_json(u)) from updates u        where u."tripId" = p_trip_id), '[]'::json),
    'rsvps',         coalesce((select json_agg(row_to_json(r)) from rsvps r          where r."tripId" = p_trip_id), '[]'::json),
    'golfScores',    coalesce((select json_agg(row_to_json(s)) from golf_scores s    where s."tripId" = p_trip_id), '[]'::json),
    'golfTees',      coalesce((select json_agg(row_to_json(tt)) from golf_tees tt    where tt."tripId" = p_trip_id), '[]'::json),
    'drinkCounts',   coalesce((select json_agg(row_to_json(dc)) from drink_counts dc where dc."tripId" = p_trip_id), '[]'::json),
    'contests',      coalesce((select json_agg(row_to_json(ct)) from contests ct    where ct."tripId" = p_trip_id), '[]'::json),
    'weightEntries', coalesce((select json_agg(row_to_json(we)) from weight_entries we where we."tripId" = p_trip_id), '[]'::json)
  )
  FROM trips t
  WHERE t.id = p_trip_id;
$$;


-- ── 7. Helper: look up trip by join code ───────────────────────────────────

CREATE OR REPLACE FUNCTION get_trip_by_join_code(p_join_code TEXT)
RETURNS JSON
LANGUAGE SQL
SECURITY DEFINER
AS $$
  SELECT row_to_json(t.*)
  FROM trips t
  WHERE t."joinCode" = p_join_code
  LIMIT 1;
$$;


-- ── 8. Helper: list trips for a user ───────────────────────────────────────

CREATE OR REPLACE FUNCTION get_my_trips(p_user_id UUID DEFAULT NULL, p_guest_id TEXT DEFAULT NULL)
RETURNS JSON
LANGUAGE SQL
SECURITY DEFINER
AS $$
  SELECT coalesce(json_agg(row_to_json(t.*)), '[]'::json)
  FROM trips t
  WHERE t.id IN (
    SELECT "tripId" FROM trip_members
    WHERE (p_user_id IS NOT NULL AND "userId" = p_user_id)
       OR (p_guest_id IS NOT NULL AND "guestId" = p_guest_id)
  );
$$;


-- ── 9. Keep old get_app_config() working (defaults to first trip) ──────────
-- This preserves backward compat for yangzihesobachmobile and any client
-- that hasn't migrated yet. Remove this wrapper after all clients are updated.

CREATE OR REPLACE FUNCTION get_app_config()
RETURNS JSON
LANGUAGE SQL
SECURITY DEFINER
AS $$
  SELECT get_trip_config(
    (SELECT id FROM trips ORDER BY "createdAt" ASC LIMIT 1)
  );
$$;


-- ── 10. RLS policies for new tables ────────────────────────────────────────

ALTER TABLE trips        ENABLE ROW LEVEL SECURITY;
ALTER TABLE trip_members ENABLE ROW LEVEL SECURITY;

-- Permissive read/write with anon key (same as existing tables).
-- Tighten with auth.uid()-based policies in Phase 5.
DO $$ BEGIN
  CREATE POLICY "anon read"  ON trips        FOR SELECT USING (true);
EXCEPTION WHEN duplicate_object THEN NULL; END $$;
DO $$ BEGIN
  CREATE POLICY "anon write" ON trips        FOR ALL    USING (true) WITH CHECK (true);
EXCEPTION WHEN duplicate_object THEN NULL; END $$;
DO $$ BEGIN
  CREATE POLICY "anon read"  ON trip_members FOR SELECT USING (true);
EXCEPTION WHEN duplicate_object THEN NULL; END $$;
DO $$ BEGIN
  CREATE POLICY "anon write" ON trip_members FOR ALL    USING (true) WITH CHECK (true);
EXCEPTION WHEN duplicate_object THEN NULL; END $$;
