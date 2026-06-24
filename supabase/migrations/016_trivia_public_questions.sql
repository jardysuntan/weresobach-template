-- ─────────────────────────────────────────────────────────────────────────────
-- WereSoBach — Migration 016: broadcast trivia questions to every player
-- ─────────────────────────────────────────────────────────────────────────────
-- The original Kahoot-style design assumed the host's phone is a shared
-- screen (host reads the prompt out loud, players just see colored tiles).
-- WSB lives around a table where everyone has their own phone — there is no
-- shared screen — so every player needs the prompt + choice text in front
-- of them.
--
-- Schema strategy:
--   • `questionsPublic` JSONB on `trivia_sessions`. Holds an ordered list of
--     `{idx, prompt, choices: [a, b, c, d], doublePoints}`. CorrectIdx is
--     deliberately NOT included so a network-snooping player can't pre-read
--     the answer key.
--   • Host writes the snapshot on lobby-open and on every save from the
--     editor, so live edits propagate to players before the next question
--     phase.
--   • Players already poll `trivia_sessions` every 600ms; reading the new
--     column is a no-op extra cost.
--
-- Idempotent — safe to re-run.
-- ─────────────────────────────────────────────────────────────────────────────

ALTER TABLE trivia_sessions
  ADD COLUMN IF NOT EXISTS "questionsPublic" JSONB NOT NULL DEFAULT '[]'::jsonb;
