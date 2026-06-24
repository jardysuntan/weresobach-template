-- YangzihesobachMobile — Supabase Schema
-- Paste this into the Supabase SQL Editor → Run
-- https://supabase.com/dashboard → SQL Editor → New query

-- ── App metadata (singleton row) ──────────────────────────────────────────────

create table app_meta (
  id int primary key default 1 check (id = 1),
  version int not null default 1,
  "lastUpdated" text not null default '',
  "joinCode" text not null default '',
  "organizerCode" text not null default '',
  "showWeightChallenge" boolean not null default false,
  "revealedChallenges" jsonb not null default '[]'
);

-- ── Guests ────────────────────────────────────────────────────────────────────

create table guests (
  id text primary key,
  name text not null,
  nickname text,
  role text,
  avatar text,
  instagram text,
  "arrivalDate" text,
  "departureDate" text,
  "isGolfer" boolean not null default false,
  handicap double precision
);

-- ── Venues ────────────────────────────────────────────────────────────────────

create table venues (
  id text primary key,
  name text not null,
  address text,
  latitude double precision,
  longitude double precision,
  type text,
  url text,
  phone text,
  shortlisted boolean not null default false,
  selected boolean not null default false
);

-- ── Events ────────────────────────────────────────────────────────────────────

create table events (
  id text primary key,
  title text not null,
  description text,
  date text not null,
  "startTime" text,
  "endTime" text,
  "venueId" text references venues(id),
  type text,
  outfit text,
  anchor boolean not null default false,
  locked boolean not null default false,
  category text
);

-- ── Golf rounds ───────────────────────────────────────────────────────────────

create table golf_rounds (
  id text primary key,
  "venueId" text not null references venues(id),
  date text not null,
  "teeTime" text,
  "playerIds" jsonb not null default '[]',
  format text,
  notes text,
  "dressCode" text,
  "holeByHoleUrl" text,
  pairings jsonb not null default '[]',
  checklist jsonb not null default '[]',
  "courseRating" double precision,
  slope int,
  "playerTees" jsonb not null default '{}',
  "playerHandicaps" jsonb not null default '{}'
);

-- ── Housings ────────────────────────────────────────────────────────────────

create table housings (
  id text primary key,
  "venueId" text not null references venues(id),
  type text,
  "checkIn" text not null,
  "checkOut" text not null,
  "confirmationNumber" text,
  notes text,
  amenities jsonb not null default '[]',
  rooms jsonb not null default '[]'
);

-- ── RSVPs ─────────────────────────────────────────────────────────────────────

create table rsvps (
  "userId" text not null references guests(id),
  "eventId" text not null references events(id),
  status text not null default 'pending'
    check (status in ('going', 'maybe', 'not_going', 'pending')),
  primary key ("userId", "eventId")
);

-- ── Decisions ─────────────────────────────────────────────────────────────────

create table decisions (
  id text primary key,
  question text not null,
  options jsonb not null default '[]',
  deadline text,
  status text not null default 'open'
    check (status in ('open', 'shortlist', 'locked')),
  "ownerId" text references guests(id),
  notes text,
  "finalSelection" text
);

-- ── Update posts ──────────────────────────────────────────────────────────────

create table updates (
  id text primary key,
  "authorId" text not null references guests(id),
  title text not null,
  body text not null,
  "timestamp" text not null,
  pinned boolean not null default false,
  type text not null default 'text'
    check (type in ('text', 'bullet', 'poll')),
  "bulletItems" jsonb not null default '[]',
  "pollOptions" jsonb not null default '[]',
  attachments jsonb not null default '[]',
  reactions jsonb not null default '[]',
  comments jsonb not null default '[]'
);

-- ── Drink counts ────────────────────────────────────────────────────────────

create table drink_counts (
  id text primary key,
  "playerId" text not null references guests(id),
  "drinkType" text not null check ("drinkType" in ('beer', 'cocktail', 'wine', 'shot', 'soju')),
  count int not null default 0,
  unique ("playerId", "drinkType")
);

-- ── Contests ────────────────────────────────────────────────────────────────

create table contests (
  id text primary key,
  title text not null,
  description text,
  type text not null default 'solo' check (type in ('solo', 'team')),
  status text not null default 'active' check (status in ('active', 'completed')),
  "createdBy" text references guests(id),
  points jsonb not null default '{}',
  "createdAt" text not null default '',
  -- Persisted single-elimination bracket state for the bracket runner. Null
  -- until an organizer seeds + starts a bracket. Watched by SupabaseRealtime
  -- (contests is in the broadcast list) so non-organizers see live updates.
  "bracketState" jsonb
);

-- ── Weight entries (Yangtze Weight Challenge) ─────────────────────────────
create table weight_entries (
  id text primary key,
  "playerId" text not null references guests(id),
  item text not null,
  "weightOz" double precision not null,
  unique ("playerId")
);

-- ── Golf tees ───────────────────────────────────────────────────────────────

create table golf_tees (
  id text primary key,
  "venueId" text not null references venues(id),
  color text not null,
  "courseRating" double precision,
  slope int,
  par1 int not null default 4, par2 int not null default 4, par3 int not null default 4,
  par4 int not null default 4, par5 int not null default 4, par6 int not null default 4,
  par7 int not null default 4, par8 int not null default 4, par9 int not null default 4,
  par10 int not null default 4, par11 int not null default 4, par12 int not null default 4,
  par13 int not null default 4, par14 int not null default 4, par15 int not null default 4,
  par16 int not null default 4, par17 int not null default 4, par18 int not null default 4,
  si1 int, si2 int, si3 int, si4 int, si5 int, si6 int,
  si7 int, si8 int, si9 int, si10 int, si11 int, si12 int,
  si13 int, si14 int, si15 int, si16 int, si17 int, si18 int,
  unique ("venueId", color)
);

-- ── Golf scores ─────────────────────────────────────────────────────────────

create table golf_scores (
  id text primary key,
  "roundId" text not null references golf_rounds(id),
  "playerId" text not null references guests(id),
  hole int not null check (hole between 1 and 18),
  par int not null default 4 check (par between 2 and 6),
  score int check (score between 1 and 15),
  "holeIndex" int check ("holeIndex" between 1 and 18),
  unique ("roundId", "playerId", hole)
);

-- ── RPC: return full AppConfig as one JSON blob ───────────────────────────────
-- The app calls POST /rest/v1/rpc/get_app_config and gets the same
-- JSON shape as the old config URL — zero changes to Kotlin models.

create or replace function get_app_config()
returns json
language sql
security definer
as $$
  select json_build_object(
    'version',       m.version,
    'lastUpdated',   m."lastUpdated",
    'joinCode',      m."joinCode",
    'organizerCode', m."organizerCode",
    'showWeightChallenge', m."showWeightChallenge",
    'revealedChallenges', m."revealedChallenges",
    'guests',        coalesce((select json_agg(row_to_json(g)) from guests g), '[]'::json),
    'events',        coalesce((select json_agg(row_to_json(e)) from events e), '[]'::json),
    'venues',        coalesce((select json_agg(row_to_json(v)) from venues v), '[]'::json),
    'golfRounds',    coalesce((select json_agg(row_to_json(r)) from golf_rounds r), '[]'::json),
    'housings',      coalesce((select json_agg(row_to_json(h)) from housings h), '[]'::json),
    'decisions',     coalesce((select json_agg(row_to_json(d)) from decisions d), '[]'::json),
    'updates',       coalesce((select json_agg(row_to_json(u)) from updates u), '[]'::json),
    'rsvps',         coalesce((select json_agg(row_to_json(r)) from rsvps r), '[]'::json),
    'golfScores',    coalesce((select json_agg(row_to_json(s)) from golf_scores s), '[]'::json),
    'golfTees',      coalesce((select json_agg(row_to_json(t)) from golf_tees t), '[]'::json),
    'drinkCounts',   coalesce((select json_agg(row_to_json(dc)) from drink_counts dc), '[]'::json),
    'contests',      coalesce((select json_agg(row_to_json(ct)) from contests ct), '[]'::json),
    'weightEntries', coalesce((select json_agg(row_to_json(we)) from weight_entries we), '[]'::json)
  )
  from app_meta m
  limit 1;
$$;

-- ── Row Level Security ────────────────────────────────────────────────────────
-- Permissive for now — anyone with the anon key can read/write.
-- Tighten these when you add user authentication.

alter table app_meta enable row level security;
alter table guests enable row level security;
alter table venues enable row level security;
alter table events enable row level security;
alter table golf_rounds enable row level security;
alter table housings enable row level security;
alter table rsvps enable row level security;
alter table decisions enable row level security;
alter table updates enable row level security;
alter table golf_tees enable row level security;
alter table golf_scores enable row level security;
alter table drink_counts enable row level security;
alter table weight_entries enable row level security;
alter table contests enable row level security;

-- Read
create policy "anon read" on app_meta for select using (true);
create policy "anon read" on guests for select using (true);
create policy "anon read" on venues for select using (true);
create policy "anon read" on events for select using (true);
create policy "anon read" on golf_rounds for select using (true);
create policy "anon read" on housings for select using (true);
create policy "anon read" on rsvps for select using (true);
create policy "anon read" on decisions for select using (true);
create policy "anon read" on updates for select using (true);
create policy "anon read" on golf_tees for select using (true);
create policy "anon read" on golf_scores for select using (true);
create policy "anon read" on drink_counts for select using (true);
create policy "anon read" on weight_entries for select using (true);
create policy "anon read" on contests for select using (true);

-- Write (insert + update + delete)
create policy "anon write" on app_meta for all using (true) with check (true);
create policy "anon write" on guests for all using (true) with check (true);
create policy "anon write" on venues for all using (true) with check (true);
create policy "anon write" on events for all using (true) with check (true);
create policy "anon write" on golf_rounds for all using (true) with check (true);
create policy "anon write" on housings for all using (true) with check (true);
create policy "anon write" on rsvps for all using (true) with check (true);
create policy "anon write" on decisions for all using (true) with check (true);
create policy "anon write" on updates for all using (true) with check (true);
create policy "anon write" on golf_tees for all using (true) with check (true);
create policy "anon write" on golf_scores for all using (true) with check (true);
create policy "anon write" on drink_counts for all using (true) with check (true);
create policy "anon write" on weight_entries for all using (true) with check (true);
create policy "anon write" on contests for all using (true) with check (true);

-- ── Migrations ──────────────────────────────────────────────────────────────

-- Add instagram column (safe to re-run)
ALTER TABLE guests ADD COLUMN IF NOT EXISTS instagram text;

-- Populate instagram handles
UPDATE guests SET instagram = 'theyangziriver' WHERE id = 'yangzi';
UPDATE guests SET instagram = 'jaredsuntan' WHERE id = 'jared';
UPDATE guests SET instagram = 'heisdaniel' WHERE id = 'daniel';
UPDATE guests SET instagram = 'albertweng13' WHERE id = 'albert';
UPDATE guests SET instagram = 'stevenchen313' WHERE id = 'steven';

-- Add course rating and slope to golf_rounds
ALTER TABLE golf_rounds ADD COLUMN IF NOT EXISTS "courseRating" double precision;
ALTER TABLE golf_rounds ADD COLUMN IF NOT EXISTS slope int;

-- Add hole index to golf_scores
ALTER TABLE golf_scores ADD COLUMN IF NOT EXISTS "holeIndex" int check ("holeIndex" between 1 and 18);

-- Add golf_tees table
CREATE TABLE IF NOT EXISTS golf_tees (
  id text primary key,
  "venueId" text not null references venues(id),
  color text not null,
  "courseRating" double precision,
  slope int,
  par1 int not null default 4, par2 int not null default 4, par3 int not null default 4,
  par4 int not null default 4, par5 int not null default 4, par6 int not null default 4,
  par7 int not null default 4, par8 int not null default 4, par9 int not null default 4,
  par10 int not null default 4, par11 int not null default 4, par12 int not null default 4,
  par13 int not null default 4, par14 int not null default 4, par15 int not null default 4,
  par16 int not null default 4, par17 int not null default 4, par18 int not null default 4,
  si1 int, si2 int, si3 int, si4 int, si5 int, si6 int,
  si7 int, si8 int, si9 int, si10 int, si11 int, si12 int,
  si13 int, si14 int, si15 int, si16 int, si17 int, si18 int,
  unique ("venueId", color)
);
ALTER TABLE golf_tees ENABLE ROW LEVEL SECURITY;
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='golf_tees' AND policyname='anon read') THEN
    CREATE POLICY "anon read" ON golf_tees FOR SELECT USING (true);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='golf_tees' AND policyname='anon write') THEN
    CREATE POLICY "anon write" ON golf_tees FOR ALL USING (true) WITH CHECK (true);
  END IF;
END $$;

-- Add playerTees column to golf_rounds
ALTER TABLE golf_rounds ADD COLUMN IF NOT EXISTS "playerTees" jsonb NOT NULL DEFAULT '{}';

-- Add drink_counts table
CREATE TABLE IF NOT EXISTS drink_counts (
  id text primary key,
  "playerId" text not null references guests(id),
  "drinkType" text not null check ("drinkType" in ('beer', 'cocktail', 'wine', 'shot', 'soju')),
  count int not null default 0,
  unique ("playerId", "drinkType")
);
ALTER TABLE drink_counts ENABLE ROW LEVEL SECURITY;
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='drink_counts' AND policyname='anon read') THEN
    CREATE POLICY "anon read" ON drink_counts FOR SELECT USING (true);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='drink_counts' AND policyname='anon write') THEN
    CREATE POLICY "anon write" ON drink_counts FOR ALL USING (true) WITH CHECK (true);
  END IF;
END $$;

-- Add contests table
CREATE TABLE IF NOT EXISTS contests (
  id text primary key,
  title text not null,
  description text,
  type text not null default 'solo' check (type in ('solo', 'team')),
  status text not null default 'active' check (status in ('active', 'completed')),
  "createdBy" text references guests(id),
  points jsonb not null default '{}',
  "createdAt" text not null default ''
);
ALTER TABLE contests ENABLE ROW LEVEL SECURITY;
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='contests' AND policyname='anon read') THEN
    CREATE POLICY "anon read" ON contests FOR SELECT USING (true);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='contests' AND policyname='anon write') THEN
    CREATE POLICY "anon write" ON contests FOR ALL USING (true) WITH CHECK (true);
  END IF;
END $$;

-- Add playerHandicaps column to golf_rounds
ALTER TABLE golf_rounds ADD COLUMN IF NOT EXISTS "playerHandicaps" jsonb NOT NULL DEFAULT '{}';

-- Add handicap column to guests
ALTER TABLE guests ADD COLUMN IF NOT EXISTS handicap double precision;

-- Add showWeightChallenge flag to app_meta
ALTER TABLE app_meta ADD COLUMN IF NOT EXISTS "showWeightChallenge" boolean NOT NULL DEFAULT false;

-- Add revealedChallenges to app_meta
ALTER TABLE app_meta ADD COLUMN IF NOT EXISTS "revealedChallenges" jsonb NOT NULL DEFAULT '[]';

-- Add weight_entries table
CREATE TABLE IF NOT EXISTS weight_entries (
  id text primary key,
  "playerId" text not null references guests(id),
  item text not null,
  "weightOz" double precision not null,
  unique ("playerId")
);
ALTER TABLE weight_entries ENABLE ROW LEVEL SECURITY;
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='weight_entries' AND policyname='anon read') THEN
    CREATE POLICY "anon read" ON weight_entries FOR SELECT USING (true);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='weight_entries' AND policyname='anon write') THEN
    CREATE POLICY "anon write" ON weight_entries FOR ALL USING (true) WITH CHECK (true);
  END IF;
END $$;

-- Update RPC to include new fields
CREATE OR REPLACE FUNCTION get_app_config()
RETURNS json
LANGUAGE sql
SECURITY DEFINER
AS $$
  select json_build_object(
    'version',       m.version,
    'lastUpdated',   m."lastUpdated",
    'joinCode',      m."joinCode",
    'organizerCode', m."organizerCode",
    'showWeightChallenge', m."showWeightChallenge",
    'revealedChallenges', m."revealedChallenges",
    'guests',        coalesce((select json_agg(row_to_json(g)) from guests g), '[]'::json),
    'events',        coalesce((select json_agg(row_to_json(e)) from events e), '[]'::json),
    'venues',        coalesce((select json_agg(row_to_json(v)) from venues v), '[]'::json),
    'golfRounds',    coalesce((select json_agg(row_to_json(r)) from golf_rounds r), '[]'::json),
    'housings',      coalesce((select json_agg(row_to_json(h)) from housings h), '[]'::json),
    'decisions',     coalesce((select json_agg(row_to_json(d)) from decisions d), '[]'::json),
    'updates',       coalesce((select json_agg(row_to_json(u)) from updates u), '[]'::json),
    'rsvps',         coalesce((select json_agg(row_to_json(r)) from rsvps r), '[]'::json),
    'golfScores',    coalesce((select json_agg(row_to_json(s)) from golf_scores s), '[]'::json),
    'golfTees',      coalesce((select json_agg(row_to_json(t)) from golf_tees t), '[]'::json),
    'drinkCounts',   coalesce((select json_agg(row_to_json(dc)) from drink_counts dc), '[]'::json),
    'contests',      coalesce((select json_agg(row_to_json(ct)) from contests ct), '[]'::json),
    'weightEntries', coalesce((select json_agg(row_to_json(we)) from weight_entries we), '[]'::json)
  )
  from app_meta m
  limit 1;
$$;

-- ── Organizer invites (email-based allowlist) ─────────────────────────────
-- The trip creator adds emails to this allowlist; when a user signs in and
-- their auth.users.email matches a row here for the trip they're on, the
-- client auto-PATCHes their trip_members.role to 'organizer' (see
-- OrganizerInvitesRepository.applyInviteIfMatching). Email is stored
-- lowercase so case differences between sign-up and invite don't matter.
CREATE TABLE IF NOT EXISTS trip_organizer_invites (
  id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  "tripId"    UUID NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
  email       TEXT NOT NULL,
  "invitedAt" TIMESTAMPTZ NOT NULL DEFAULT now(),
  "invitedBy" UUID,
  UNIQUE ("tripId", email)
);
CREATE INDEX IF NOT EXISTS trip_organizer_invites_trip_id_idx
  ON trip_organizer_invites ("tripId");

ALTER TABLE trip_organizer_invites ENABLE ROW LEVEL SECURITY;
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='trip_organizer_invites' AND policyname='anon read') THEN
    CREATE POLICY "anon read"  ON trip_organizer_invites FOR SELECT USING (true);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_policies WHERE tablename='trip_organizer_invites' AND policyname='anon write') THEN
    CREATE POLICY "anon write" ON trip_organizer_invites FOR ALL    USING (true) WITH CHECK (true);
  END IF;
END $$;

-- ── Realtime ──────────────────────────────────────────────────────────────
-- Enable Supabase Realtime for live WebSocket updates
-- (wrapped in DO block to handle already-added tables gracefully)
DO $$ BEGIN
  ALTER PUBLICATION supabase_realtime ADD TABLE
    drink_counts, contests, golf_scores, golf_tees,
    events, venues, guests, rsvps, updates,
    decisions, housings, golf_rounds, app_meta, weight_entries,
    trips;
EXCEPTION WHEN duplicate_object THEN NULL;
END $$;
