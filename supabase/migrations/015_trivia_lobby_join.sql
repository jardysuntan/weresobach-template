-- ─────────────────────────────────────────────────────────────────────────────
-- WereSoBach — Migration 015: trivia lobby join-tracking
-- ─────────────────────────────────────────────────────────────────────────────
-- Adds a `joinedPlayerIds` JSONB array to `trivia_sessions`. When a guest
-- opens TriviaPlayerScreen they additively append their guestId via a
-- PATCH; the host's lobby panel reads back the array to render checkmarks
-- next to invited players ("3 of 5 ready").
--
-- Why JSONB on the session row vs a separate join table:
--   * 5-10 guests per trip → tiny payload, no scaling concern.
--   * Already realtime-streamed (trivia_sessions is in the publication),
--     so the host's lobby live-updates without a second subscription.
--   * No FK cascade gymnastics on trip delete.
--
-- Idempotent — safe to re-run.
-- ─────────────────────────────────────────────────────────────────────────────

ALTER TABLE trivia_sessions
  ADD COLUMN IF NOT EXISTS "joinedPlayerIds" JSONB NOT NULL DEFAULT '[]'::jsonb;
