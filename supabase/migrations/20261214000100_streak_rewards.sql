-- Free Pro days for daily-streak milestones. The app asks for a reward ("reward_claim" in app-sync); the server
-- checks the streak against the days it saw that account's phones check in (device_days) and grants the Pro days
-- on devices.granted_pro_until. Each milestone can be claimed once per account, and a yearly cap limits the total.
create table if not exists public.reward_claims (
  id            bigint generated always as identity primary key,
  user_id       uuid not null references auth.users(id) on delete cascade,
  device_id     uuid references public.devices(id) on delete set null,
  milestone     int  not null,          -- streak days, e.g. 7, 30, 100, 365
  pro_days      int  not null,
  granted_until timestamptz not null,
  created_at    timestamptz not null default now(),
  unique (user_id, milestone)
);
create index if not exists reward_claims_created_idx on public.reward_claims(created_at desc);

alter table public.reward_claims enable row level security;
drop policy if exists reward_claims_admin_all on public.reward_claims;
create policy reward_claims_admin_all on public.reward_claims for all to authenticated using (public.is_admin()) with check (public.is_admin());

grant select, insert, update, delete on public.reward_claims to authenticated, service_role;
grant usage, select on all sequences in schema public to authenticated, service_role;

insert into public.app_config(key, value, description, is_public) values
  ('rewards.enabled',           'true',                                  'Free Pro days for daily-streak milestones', true),
  ('rewards.pro_days',          '{"7":3,"30":7,"100":30,"365":60}',      'Streak days -> free Pro days (each claimable once per account)', true),
  ('rewards.max_days_per_year', '60',                                    'Most free Pro days one account can get from rewards in 365 days', false)
on conflict (key) do nothing;
