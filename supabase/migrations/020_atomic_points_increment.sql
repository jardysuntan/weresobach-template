-- Migration 020: atomic points-counter increment.
--
-- Why this exists: the previous client path read the current count, added
-- the increment locally, and PATCHed back the full value (POST with
-- resolution=merge-duplicates). With 14 people tapping concurrently this
-- is a classic lost-update race — two phones both reading count=0 and
-- writing count=0.5 land at 0.5, not 1.0. Replace with a server-side
-- atomic increment that takes a row-level lock during UPSERT.
--
-- Belt and suspenders:
--   1. The RPC does the increment in a single INSERT ... ON CONFLICT
--      DO UPDATE so Postgres serializes concurrent writes per row.
--   2. GREATEST clamp prevents negatives even when a stale client
--      decrement races with a server reset.
--   3. A CHECK constraint on the table catches any caller that bypasses
--      the RPC and tries to write a negative value directly.

-- ── 1. Floor the count column at 0 (defensive table-level guard) ─────────
ALTER TABLE points_counts
  DROP CONSTRAINT IF EXISTS points_counts_count_non_negative;
ALTER TABLE points_counts
  ADD CONSTRAINT points_counts_count_non_negative CHECK (count >= 0);

-- ── 2. Atomic increment RPC ──────────────────────────────────────────────
-- Returns the resulting count so the client can optionally surface it
-- immediately instead of waiting on the realtime echo.
CREATE OR REPLACE FUNCTION increment_points_count(
  p_trip_id    UUID,
  p_player_id  TEXT,
  p_column_key TEXT,
  p_day_date   TEXT,
  p_delta      NUMERIC
) RETURNS NUMERIC
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
  v_id        TEXT;
  v_new_count NUMERIC;
BEGIN
  -- Match the existing client id convention so this RPC and the legacy
  -- upsert path target the same row during the cutover window.
  v_id := p_player_id || '_' || p_column_key || '_' || p_day_date;

  INSERT INTO points_counts (id, "tripId", "playerId", "columnKey", count, "dayDate")
  VALUES (
    v_id,
    p_trip_id,
    p_player_id,
    p_column_key,
    GREATEST(p_delta, 0::numeric),  -- first write: clamp at 0
    p_day_date
  )
  ON CONFLICT (id) DO UPDATE
    SET count = GREATEST(points_counts.count + p_delta, 0::numeric)
  RETURNING count INTO v_new_count;

  RETURN v_new_count;
END;
$$;

GRANT EXECUTE ON FUNCTION increment_points_count(uuid, text, text, text, numeric)
  TO anon, authenticated;
