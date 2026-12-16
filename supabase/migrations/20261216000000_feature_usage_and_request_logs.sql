-- Feature usage (opt-in) and server request logs for the owner console.
--
-- feature_usage: one row per install, day and feature with how many times its page was opened and how many one-tap
-- logs were made. Only installs whose user turned on "Share usage analytics" send it. Names and counts only, never
-- health data. Kept 12 months.
--
-- api_request_logs: one row per edge-function call (function, action, install ID, app version, status, time taken,
-- request ID, error message). Never the request body. Kept 30 days.

-- 1. The consent ledger accepts the new consent.
alter table public.user_consents drop constraint if exists user_consents_consent_type_check;
alter table public.user_consents add constraint user_consents_consent_type_check
  check (consent_type in ('privacy_policy', 'health_data', 'ai_cloud', 'barcode_lookup', 'usage_analytics'));

-- 2. Feature usage.
create table if not exists public.feature_usage (
  device_id    uuid not null references public.devices(id) on delete cascade,
  day          date not null,
  tool         text not null check (tool ~ '^[a-z0-9_]{1,40}$'),
  opens        int  not null default 0 check (opens >= 0),
  logs         int  not null default 0 check (logs >= 0),
  app_version  text,
  updated_at   timestamptz not null default now(),
  primary key (device_id, day, tool)
);
create index if not exists feature_usage_day_idx on public.feature_usage(day desc, tool);

alter table public.feature_usage enable row level security;
drop policy if exists feature_usage_admin_read on public.feature_usage;
create policy feature_usage_admin_read on public.feature_usage for select to authenticated using (public.is_admin());
revoke all on public.feature_usage from anon, authenticated;
grant select on public.feature_usage to authenticated;
grant select, insert, update, delete on public.feature_usage to service_role;

-- Adds counts (called by app-sync with the service role). Items: [{ day, tool, opens, logs }].
create or replace function public.record_feature_usage(p_device uuid, p_app_version text, p_items jsonb)
returns void language plpgsql security definer set search_path = public as $$
begin
  insert into public.feature_usage as f (device_id, day, tool, opens, logs, app_version, updated_at)
  select p_device, (i->>'day')::date, i->>'tool', greatest(coalesce((i->>'opens')::int, 0), 0), greatest(coalesce((i->>'logs')::int, 0), 0), p_app_version, now()
    from jsonb_array_elements(p_items) i
  on conflict (device_id, day, tool) do update
    set opens = f.opens + excluded.opens, logs = f.logs + excluded.logs, app_version = excluded.app_version, updated_at = now();
  -- Keep 12 months.
  delete from public.feature_usage where day < current_date - 365;
end $$;
revoke all on function public.record_feature_usage(uuid, text, jsonb) from public, anon, authenticated;
grant execute on function public.record_feature_usage(uuid, text, jsonb) to service_role;

-- Console report: for each feature over the last p_days, how many installs used it and the total opens and logs.
create or replace function public.feature_usage_report(p_days int default 7)
returns table (tool text, users bigint, opens bigint, logs bigint, sharing_installs bigint)
language sql stable security invoker set search_path = public as $$
  with recent as (
    select * from public.feature_usage where day > current_date - greatest(p_days, 1)
  ), total as (select count(distinct device_id) n from recent)
  select r.tool, count(distinct r.device_id), sum(r.opens), sum(r.logs), (select n from total)
    from recent r
   where public.is_admin()
   group by r.tool
   order by count(distinct r.device_id) desc, sum(r.opens) desc;
$$;
grant execute on function public.feature_usage_report(int) to authenticated;

-- 3. Server request logs.
create table if not exists public.api_request_logs (
  id             bigint generated always as identity primary key,
  created_at     timestamptz not null default now(),
  function_name  text not null,
  action         text,
  device_id      uuid,
  app_version    text,
  status         int not null,
  duration_ms    int not null,
  request_id     text,
  error          text
);
create index if not exists api_request_logs_created_idx on public.api_request_logs(created_at desc);
create index if not exists api_request_logs_errors_idx on public.api_request_logs(created_at desc) where status >= 400;

alter table public.api_request_logs enable row level security;
drop policy if exists api_request_logs_admin_read on public.api_request_logs;
create policy api_request_logs_admin_read on public.api_request_logs for select to authenticated using (public.is_admin());
revoke all on public.api_request_logs from anon, authenticated;
grant select on public.api_request_logs to authenticated;
grant select, insert, delete on public.api_request_logs to service_role;
grant usage, select on all sequences in schema public to service_role;
