-- ─────────────────────────────────────────────────────────────────────────────
-- WereSoBach — Migration 011: contest schedule + ordering
-- ─────────────────────────────────────────────────────────────────────────────
-- The Olympics Builder needs to:
--   1. Schedule a game for a specific moment ("Sat 8 PM, Beer Die tourney")
--   2. Render games in the host's chosen running order, not whatever order
--      Postgres happens to return.
--
-- Both columns are additive + nullable-with-defaults so older clients that
-- don't know about them keep working.
--
-- Idempotent — safe to re-run.
-- ─────────────────────────────────────────────────────────────────────────────

ALTER TABLE contests
  ADD COLUMN IF NOT EXISTS "scheduledAt" TIMESTAMPTZ;

ALTER TABLE contests
  ADD COLUMN IF NOT EXISTS "orderIndex" INT NOT NULL DEFAULT 0;

-- One-time backfill: stamp existing rows with sequential order indices so
-- they don't all collide at 0. Idempotent — the WHERE clause skips rows
-- that already have a non-default orderIndex.
DO $$
DECLARE
  r RECORD;
  i INT;
BEGIN
  FOR r IN
    SELECT "tripId" AS trip_id
    FROM contests
    GROUP BY "tripId"
    HAVING COUNT(*) FILTER (WHERE "orderIndex" <> 0) = 0
  LOOP
    i := 0;
    FOR r IN
      SELECT id FROM contests
      WHERE "tripId" = r.trip_id
      ORDER BY "createdAt" NULLS LAST, id
    LOOP
      UPDATE contests SET "orderIndex" = i WHERE id = r.id;
      i := i + 1;
    END LOOP;
  END LOOP;
END $$;

CREATE INDEX IF NOT EXISTS contests_trip_order_idx
  ON contests ("tripId", "orderIndex");
