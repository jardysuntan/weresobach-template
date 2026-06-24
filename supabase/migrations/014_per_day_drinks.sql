-- ─────────────────────────────────────────────────────────────────────────────
-- WereSoBach — Migration 014: per-day drink counts
-- ─────────────────────────────────────────────────────────────────────────────
-- Drink leaderboards used to be cumulative across the trip — unfair to crew
-- who arrive on day 2 or 3. Now each row is scoped to a date (YYYY-MM-DD).
-- Aggregation (the "All days" view) still works by summing across rows.
--
-- Schema strategy:
--   • Add `dayDate TEXT` (nullable so legacy rows pre-migration roll up under
--     an "All days" view without a manual backfill).
--   • The client controls uniqueness via `id` = "${guestId}_${type}_${date}",
--     so no PK changes are needed — merge-duplicates upserts on id work
--     correctly across days.
--   • dayDate is purely additive; old clients keep working (they just write
--     to a single row per (guest, drinkType) like before).
--
-- Idempotent — safe to re-run.
-- ─────────────────────────────────────────────────────────────────────────────

ALTER TABLE drink_counts
  ADD COLUMN IF NOT EXISTS "dayDate" TEXT;

CREATE INDEX IF NOT EXISTS drink_counts_day_idx
  ON drink_counts ("tripId", "dayDate");

-- Drop the legacy (playerId, drinkType) uniqueness — that constraint
-- prevented holding more than one row per guest+type, which is exactly what
-- per-day rows need. Uniqueness now lives on `id` alone (PK), and the
-- client builds ids as "${guestId}_${type}_${dayDate}" to keep them
-- collision-free across days.
ALTER TABLE drink_counts
  DROP CONSTRAINT IF EXISTS "drink_counts_playerId_drinkType_key";

-- ── get_trip_config: no signature change; row_to_json already picks up the
-- new column. The RPC is left in place so existing clients keep loading.
-- (No CREATE OR REPLACE needed — adding a column doesn't break the SELECT.)
