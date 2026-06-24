-- Allow authenticated users to read/write data tables. The original Yangzi
-- schema only granted these to the `anon` role. When the app presents a
-- user JWT, PostgREST switches to the `authenticated` role and the
-- requests silently fail (RLS with no matching policy → rejected).
--
-- Run once in the Supabase SQL editor.

DO $$
DECLARE
  tbl TEXT;
  tables TEXT[] := ARRAY[
    'guests', 'events', 'venues', 'golf_rounds', 'golf_scores', 'golf_tees',
    'housings', 'decisions', 'updates', 'rsvps', 'drink_counts', 'contests',
    'superlatives', 'confessions', 'expenses', 'photos', 'rps_tournaments',
    'weight_entries', 'app_meta'
  ];
BEGIN
  FOREACH tbl IN ARRAY tables LOOP
    BEGIN
      EXECUTE format('CREATE POLICY "auth read"  ON %I FOR SELECT TO authenticated USING (true)', tbl);
    EXCEPTION WHEN duplicate_object THEN NULL; END;
    BEGIN
      EXECUTE format('CREATE POLICY "auth write" ON %I FOR ALL    TO authenticated USING (true) WITH CHECK (true)', tbl);
    EXCEPTION WHEN duplicate_object THEN NULL; END;
  END LOOP;
END $$;
