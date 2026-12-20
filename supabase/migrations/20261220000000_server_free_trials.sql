-- Free trials tracked on the server, so reinstalling the app or clearing its data doesn't give another trial.
-- A trial is keyed by a hash of Android's app-specific device ID (it survives reinstalls and clearing data; only a
-- factory reset changes it), and by the account when the user is signed in. Neither is health data.

create table if not exists public.free_trials (
  id          bigint generated always as identity primary key,
  device_hash text not null,                      -- sha-256 of the app-scoped Android ID, made on the phone
  user_id     uuid references auth.users(id) on delete set null,
  device_id   uuid references public.devices(id) on delete set null,
  started_at  timestamptz not null default now(),
  ends_at     timestamptz not null
);
create unique index if not exists free_trials_device_hash_key on public.free_trials(device_hash);
create unique index if not exists free_trials_user_key on public.free_trials(user_id) where user_id is not null;

alter table public.free_trials enable row level security;
revoke all on public.free_trials from anon, authenticated;

-- Pro AI limits on the server while the install's free trial runs.
alter table public.devices add column if not exists trial_until timestamptz;

-- Test payments only work on installs the owner marks as payment testers, so leaving "Test payments" on by
-- mistake can't give anyone else Pro through the fake checkout.
alter table public.devices add column if not exists payments_tester boolean not null default false;

-- device_overview selects d.*, so it is rebuilt to show the new columns; a running free trial counts as Pro.
drop view if exists public.device_overview;
create view public.device_overview with (security_invoker = true) as
select d.*, g.name as gym_name,
       greatest(d.pro_until, d.granted_pro_until, d.trial_until) > now() as is_pro,
       (select count(*) from public.ai_usage u where u.device_id = d.id and u.created_at > now() - interval '30 days') as ai_requests_30d,
       coalesce((select sum(cost_inr) from public.ai_usage u where u.device_id = d.id), 0) as ai_cost_inr,
       coalesce((select sum(amount_inr) from public.payments p where p.device_id = d.id and p.status = 'paid'), 0) as paid_inr
from public.devices d left join public.gyms g on g.id = d.gym_id;
grant select on public.device_overview to authenticated, service_role;
revoke all on public.device_overview from anon;
