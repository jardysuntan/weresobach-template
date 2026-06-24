-- ─────────────────────────────────────────────────────────────────────────────
-- WereSoBach — Migration 004: Account deletion RPC
-- ─────────────────────────────────────────────────────────────────────────────
-- Required by Apple App Store Review Guideline 5.1.1(v): apps that let users
-- create an account must let users delete it in-app.
--
-- Idempotent — safe to re-run (CREATE OR REPLACE).
-- ─────────────────────────────────────────────────────────────────────────────

CREATE OR REPLACE FUNCTION public.delete_my_account()
RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
BEGIN
  IF auth.uid() IS NULL THEN
    RAISE EXCEPTION 'not authenticated';
  END IF;

  -- Drop trip memberships so the user doesn't keep appearing in trip rosters.
  -- Leaves content rows they created (guests, rounds, contests) intact so
  -- other trip members don't lose data.
  DELETE FROM public.trip_members WHERE "userId" = auth.uid();

  -- Delete the auth row. Cascade on auth.users drops sessions + refresh tokens.
  DELETE FROM auth.users WHERE id = auth.uid();
END;
$$;

GRANT EXECUTE ON FUNCTION public.delete_my_account() TO authenticated;
