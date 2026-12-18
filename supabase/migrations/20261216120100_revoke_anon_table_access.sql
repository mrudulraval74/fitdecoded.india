-- Signed-out (anon) users never need these tables or views: the app reaches them through the app-sync server function
-- (service role) and the owner console signs in first. Row-level security already blocked anon; this removes the
-- grants too (defence in depth). Undo: grant select, insert, update, delete on <name> to anon;
revoke all on table public.crash_reports, public.refund_requests, public.reward_claims, public.account_gyms,
  public.ai_reports, public.user_consents_current, public.device_overview, public.installs_by_source from anon;
