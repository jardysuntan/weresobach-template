-- ─────────────────────────────────────────────────────────────────────────────
-- WereSoBach — Migration 017: flip drinkCounterEnabled default to FALSE
-- ─────────────────────────────────────────────────────────────────────────────
-- App Store review (submission 1779068831 / May 19 2026) flagged the app as
-- a "drinking game" under guideline 4.3(b) because the drink counter was the
-- most prominent surface on the Games tab. The client now defaults the
-- toggle to OFF and requires an in-app confirmation to enable it; this
-- migration aligns the DB default so the two layers can't drift.
--
-- Existing rows are NOT changed — only the column DEFAULT is flipped. Any
-- trips that previously stored TRUE keep their value. To flip an existing
-- trip (for example the App Store reviewer demo trip), run an explicit
-- UPDATE separately.
--
-- Idempotent — safe to re-run.
-- ─────────────────────────────────────────────────────────────────────────────

ALTER TABLE trips
  ALTER COLUMN "drinkCounterEnabled" SET DEFAULT FALSE;
