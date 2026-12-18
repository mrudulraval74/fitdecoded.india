-- AI fair use: full AI for every subscriber, with cost protection on the server.
--   * ai_usage also records the signed-in account, cached answers and the economical-model switch.
--   * ai_cache keeps answers to requests that are the same for everyone (e.g. "2 roti, 100g paneer"), never
--     answers built from someone's health data, so a repeat costs nothing.
--   * ai_inflight stops a double tap from paying for the same request twice.
--   * owner_alerts tells the owner when 70% / 90% / 100% of the monthly AI budget is used (once per level per month).
-- Reaching the budget no longer pauses AI unless the owner turns on "Hard stop at budget".

alter table public.ai_usage add column if not exists user_id uuid references auth.users(id) on delete set null;
alter table public.ai_usage add column if not exists cached boolean not null default false;
alter table public.ai_usage add column if not exists economy boolean not null default false;
create index if not exists ai_usage_user_idx on public.ai_usage(user_id, created_at desc);

-- ---------------------------------------------------------------- shared answer cache
create table if not exists public.ai_cache (
  key        text primary key,                 -- sha256 of feature + model + system + prompt (no images)
  feature    text not null,
  model      text not null,
  answer     text not null,
  hits       int not null default 0,
  created_at timestamptz not null default now()
);
create index if not exists ai_cache_created_idx on public.ai_cache(created_at);
alter table public.ai_cache enable row level security;
drop policy if exists ai_cache_admin_read on public.ai_cache;
create policy ai_cache_admin_read on public.ai_cache for select to authenticated using (public.is_admin());
revoke all on public.ai_cache from anon, authenticated;
grant select on public.ai_cache to authenticated;
grant select, insert, update, delete on public.ai_cache to service_role;

-- ---------------------------------------------------------------- duplicate-request guard
create table if not exists public.ai_inflight (
  device_id   uuid not null,
  request_key text not null,
  started_at  timestamptz not null default now(),
  primary key (device_id, request_key)
);
alter table public.ai_inflight enable row level security;
revoke all on public.ai_inflight from anon, authenticated;
grant select, insert, update, delete on public.ai_inflight to service_role;

-- Claims a request. False when the same install already started the same request in the last 2 minutes.
create or replace function public.ai_claim_request(p_device uuid, p_key text) returns boolean
language plpgsql security definer set search_path = public as $$
declare v_rows int;
begin
  insert into public.ai_inflight(device_id, request_key, started_at) values (p_device, p_key, now())
  on conflict (device_id, request_key) do update set started_at = now()
    where public.ai_inflight.started_at < now() - interval '2 minutes';
  get diagnostics v_rows = row_count;
  return v_rows > 0;
end $$;
revoke all on function public.ai_claim_request(uuid, text) from public, anon, authenticated;
grant execute on function public.ai_claim_request(uuid, text) to service_role;

-- ---------------------------------------------------------------- owner alerts
create table if not exists public.owner_alerts (
  id         bigint generated always as identity primary key,
  kind       text not null,                    -- ai_budget
  level      int not null,                     -- 70 / 90 / 100
  period     text not null,                    -- 2026-12
  message    text not null,
  emailed    boolean not null default false,
  read_at    timestamptz,
  created_at timestamptz not null default now(),
  unique (kind, period, level)
);
alter table public.owner_alerts enable row level security;
drop policy if exists owner_alerts_admin_all on public.owner_alerts;
create policy owner_alerts_admin_all on public.owner_alerts for all to authenticated using (public.is_admin()) with check (public.is_admin());
revoke all on public.owner_alerts from anon;
grant select, update on public.owner_alerts to authenticated;
grant select, insert, update on public.owner_alerts to service_role;
grant usage, select on all sequences in schema public to authenticated, service_role;

-- ---------------------------------------------------------------- settings (all editable in the console)
insert into public.app_config(key, value, is_public) values
  ('ai.budget_alert_levels',     '[70, 90, 100]', false),
  ('ai.hard_stop_at_budget',     'false', false),
  ('ai.economy_model',           '"gemini-3.5-flash-lite"', false),
  ('ai.economy_features',        '["food_text", "scale_read", "summary", "coach"]', false),
  ('ai.over_budget_economy',     'true', false),
  ('ai.max_output_tokens',       '{"default": 2048, "workout_plan": 8192, "recipes": 4096, "coach": 1500, "food_text": 1024, "scale_read": 512}', false),
  ('ai.cache_features',          '["food_text"]', false),
  ('ai.cache_ttl_hours',         '720', false),
  ('ai.burst_per_minute',        '6', false),
  ('ai.burst_per_hour',          '40', false),
  ('ai.alert_email',             '""', false)
on conflict (key) do nothing;

-- Initial planning budget: ₹1,000 a month for about 50 users.
update public.app_config set value = '1000'::jsonb where key = 'ai.monthly_budget_inr';
