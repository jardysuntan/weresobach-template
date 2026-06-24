-- ─────────────────────────────────────────────────────────────────────────────
-- WereSoBach — Migration 003: Add holeByHoleUrl to venues
-- ─────────────────────────────────────────────────────────────────────────────
-- The Golf Editor lets admins attach a hole-by-hole URL to a course (venue).
-- When a round is created, its `holeByHoleUrl` is seeded from the venue so the
-- existing GolfScreen reader keeps working.
--
-- Idempotent — safe to re-run.
-- ─────────────────────────────────────────────────────────────────────────────

ALTER TABLE venues
  ADD COLUMN IF NOT EXISTS "holeByHoleUrl" TEXT;
