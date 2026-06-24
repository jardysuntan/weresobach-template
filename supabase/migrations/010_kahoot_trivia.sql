-- ─────────────────────────────────────────────────────────────────────────────
-- WereSoBach — Migration 010: Kahoot-style trivia
-- ─────────────────────────────────────────────────────────────────────────────
-- Adds the two tables that back the multi-device trivia runner. Question bank
-- (prompts, choices, correct index) lives ONLY on the host's phone in
-- PlatformPreferences — never written to Supabase — so guests can't peek.
--
-- What does go to Supabase:
--   1. trivia_sessions — one row per active game. Holds phase + current Q idx +
--      deadline. Realtime broadcasts let guest phones know when to advance.
--   2. trivia_answers  — one row per (session, question, guest). Guests INSERT
--      when they tap; host SELECTs to compute leaderboard. UNIQUE on the
--      (session, question, guest) tuple prevents double-answers.
--
-- Idempotent — safe to re-run.
-- ─────────────────────────────────────────────────────────────────────────────

CREATE TABLE IF NOT EXISTS trivia_sessions (
  id                    TEXT PRIMARY KEY,
  "tripId"              UUID NOT NULL REFERENCES trips(id)    ON DELETE CASCADE,
  "contestId"           TEXT NOT NULL REFERENCES contests(id) ON DELETE CASCADE,
  "hostGuestId"         TEXT NOT NULL,
  "currentQuestionIdx"  INT  NOT NULL DEFAULT -1,
  phase                 TEXT NOT NULL DEFAULT 'lobby',
  "phaseDeadline"       BIGINT,
  "questionStartedAt"   BIGINT,
  finalized             BOOLEAN NOT NULL DEFAULT false,
  "createdAt"           BIGINT NOT NULL DEFAULT (extract(epoch from now()) * 1000)::BIGINT,
  "updatedAt"           TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS trivia_sessions_trip_id_idx    ON trivia_sessions ("tripId");
CREATE INDEX IF NOT EXISTS trivia_sessions_contest_id_idx ON trivia_sessions ("contestId");
ALTER TABLE trivia_sessions ENABLE ROW LEVEL SECURITY;
DO $$ BEGIN
  CREATE POLICY "anon read"  ON trivia_sessions FOR SELECT USING (true);
EXCEPTION WHEN duplicate_object THEN NULL; END $$;
DO $$ BEGIN
  CREATE POLICY "anon write" ON trivia_sessions FOR ALL USING (true) WITH CHECK (true);
EXCEPTION WHEN duplicate_object THEN NULL; END $$;

CREATE TABLE IF NOT EXISTS trivia_answers (
  id            TEXT PRIMARY KEY,
  "sessionId"   TEXT NOT NULL REFERENCES trivia_sessions(id) ON DELETE CASCADE,
  "contestId"   TEXT NOT NULL REFERENCES contests(id)        ON DELETE CASCADE,
  "questionIdx" INT  NOT NULL,
  "guestId"     TEXT NOT NULL,
  "choiceIdx"   INT  NOT NULL,
  "answeredAt"  BIGINT NOT NULL,
  "isCorrect"   BOOLEAN NOT NULL,
  points        INT  NOT NULL,
  "createdAt"   TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE ("sessionId", "questionIdx", "guestId")
);
CREATE INDEX IF NOT EXISTS trivia_answers_session_idx ON trivia_answers ("sessionId");
CREATE INDEX IF NOT EXISTS trivia_answers_contest_idx ON trivia_answers ("contestId");
ALTER TABLE trivia_answers ENABLE ROW LEVEL SECURITY;
DO $$ BEGIN
  CREATE POLICY "anon read"  ON trivia_answers FOR SELECT USING (true);
EXCEPTION WHEN duplicate_object THEN NULL; END $$;
DO $$ BEGIN
  CREATE POLICY "anon write" ON trivia_answers FOR ALL USING (true) WITH CHECK (true);
EXCEPTION WHEN duplicate_object THEN NULL; END $$;

-- Realtime: enable broadcast for both tables so phones see phase changes
-- and answer counts without polling.
DO $$ BEGIN
  ALTER PUBLICATION supabase_realtime ADD TABLE trivia_sessions;
EXCEPTION WHEN duplicate_object THEN NULL;
         WHEN undefined_object THEN NULL; END $$;
DO $$ BEGIN
  ALTER PUBLICATION supabase_realtime ADD TABLE trivia_answers;
EXCEPTION WHEN duplicate_object THEN NULL;
         WHEN undefined_object THEN NULL; END $$;
