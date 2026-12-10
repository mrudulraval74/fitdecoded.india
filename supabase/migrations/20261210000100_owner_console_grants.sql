-- This project revokes Postgres' default table privileges, so grant them explicitly.
-- authenticated: row-level security still limits every row to the owner (is_admin()).
-- service_role: used only inside the edge functions.
grant usage on schema public to authenticated, service_role;
grant select, insert, update, delete on
  public.admins, public.app_config, public.commission_plans, public.gyms, public.devices, public.device_days,
  public.payments, public.payouts, public.commissions, public.expenses, public.ai_usage, public.admin_audit
  to authenticated, service_role;
grant select on public.gym_stats, public.device_overview to authenticated, service_role;
grant usage, select on all sequences in schema public to authenticated, service_role;

-- The owner functions are for signed-in owners only, never anonymous callers.
revoke execute on function public.is_admin(), public.claim_first_admin(), public.record_payout(uuid, numeric, text, text, date, text),
  public.admin_dashboard(date, date, boolean), public.admin_ai_summary(date, date) from anon;

-- Anonymous callers never need these tables (RLS already hides every row; this removes the privilege too).
revoke all on
  public.admins, public.app_config, public.commission_plans, public.gyms, public.devices, public.device_days,
  public.payments, public.payouts, public.commissions, public.expenses, public.ai_usage, public.admin_audit,
  public.gym_stats, public.device_overview
  from anon;
