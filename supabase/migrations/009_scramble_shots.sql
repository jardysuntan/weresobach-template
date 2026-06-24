-- ─────────────────────────────────────────────────────────────────────────────
-- WereSoBach — Migration 009: Scramble shot tracking
-- ─────────────────────────────────────────────────────────────────────────────
-- Adds:
--   1. golf_rounds.scrambleShots JSONB — per-hole ordered list of shots used,
--      where each shot is {"playerId": <id>, "label": <optional>}. Keyed by
--      hole-number-as-string ("1".."18") so JSON object semantics are clean.
--
-- Example payload (scramble round, hole 1, three shots):
--   {
--     "1": [
--       {"playerId": "abc", "label": "drive"},
--       {"playerId": "xyz", "label": "approach"},
--       {"playerId": "abc", "label": "putt"}
--     ]
--   }
--
-- No RPC redefinition needed — get_trip_config emits golf_rounds via
-- row_to_json(r), which picks up the new column automatically.
--
-- Idempotent — safe to re-run.
-- ─────────────────────────────────────────────────────────────────────────────

ALTER TABLE golf_rounds
  ADD COLUMN IF NOT EXISTS "scrambleShots" JSONB NOT NULL DEFAULT '{}'::jsonb;
