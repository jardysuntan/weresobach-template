-- ─────────────────────────────────────────────────────────────────────────────
-- WereSoBach — Migration 006: per-guest activity flags
-- ─────────────────────────────────────────────────────────────────────────────
-- Yangzi displays a row of activity chips per crew member (golf / dayclub /
-- dinner / club). Only `isGolfer` existed on guests; this migration adds the
-- other three so the expanded Crew editor in WereSoBach can persist them.
--
-- Idempotent — safe to re-run.
-- ─────────────────────────────────────────────────────────────────────────────

ALTER TABLE guests ADD COLUMN IF NOT EXISTS "isDayclub" BOOLEAN NOT NULL DEFAULT true;
ALTER TABLE guests ADD COLUMN IF NOT EXISTS "isDinner"  BOOLEAN NOT NULL DEFAULT true;
ALTER TABLE guests ADD COLUMN IF NOT EXISTS "isClub"    BOOLEAN NOT NULL DEFAULT true;
