-- Gym referral codes, stronger:
--  * the gym is also saved on the member's account (account_gyms), so a reinstall or a new phone stays linked when
--    they sign in again;
--  * a code can only be added within "referrals.window_days" days of the member's first install (default 30), so
--    nobody adds a code just before buying Pro to redirect a commission;
--  * devices.gym_source says how the gym was linked: 'code' (entered in the app), 'account' (carried over from the
--    member's account on another install) or 'owner' (set in the console);
--  * installs_by_source counts installs per gym and those without a code (ads / organic) for the console.

create table if not exists public.account_gyms (
  user_id    uuid primary key references auth.users(id) on delete cascade,
  gym_id     uuid not null references public.gyms(id) on delete cascade,
  device_id  uuid references public.devices(id) on delete set null,   -- the install where the code was entered
  linked_at  timestamptz not null default now()
);
create index if not exists account_gyms_gym_idx on public.account_gyms(gym_id);

alter table public.account_gyms enable row level security;
drop policy if exists account_gyms_admin_all on public.account_gyms;
create policy account_gyms_admin_all on public.account_gyms for all to authenticated using (public.is_admin()) with check (public.is_admin());
grant select, insert, update, delete on public.account_gyms to authenticated, service_role;

alter table public.devices add column if not exists gym_source text check (gym_source in ('code', 'account', 'owner'));
update public.devices set gym_source = 'code' where gym_id is not null and gym_source is null;

-- Existing signed-in members who already entered a code: save it on their account (earliest link wins).
insert into public.account_gyms (user_id, gym_id, device_id, linked_at)
select distinct on (d.user_id) d.user_id, d.gym_id, d.id, coalesce(d.referred_at, d.first_seen)
  from public.devices d
 where d.user_id is not null and d.gym_id is not null
 order by d.user_id, coalesce(d.referred_at, d.first_seen)
on conflict (user_id) do nothing;

insert into public.app_config(key, value, description, is_public) values
  ('referrals.window_days', '30', 'Days after first install in which a member can still enter a gym code', true)
on conflict (key) do nothing;

-- device_overview selects d.*, so it is rebuilt to show the new column.
drop view if exists public.device_overview;
create view public.device_overview with (security_invoker = true) as
select d.*, g.name as gym_name,
       greatest(d.pro_until, d.granted_pro_until) > now() as is_pro,
       (select count(*) from public.ai_usage u where u.device_id = d.id and u.created_at > now() - interval '30 days') as ai_requests_30d,
       coalesce((select sum(cost_inr) from public.ai_usage u where u.device_id = d.id), 0) as ai_cost_inr,
       coalesce((select sum(amount_inr) from public.payments p where p.device_id = d.id and p.status = 'paid'), 0) as paid_inr
from public.devices d left join public.gyms g on g.id = d.gym_id;
grant select on public.device_overview to authenticated, service_role;

-- Installs per source: one row per gym (including gyms with no installs yet) and one for installs with no code.
create or replace view public.installs_by_source with (security_invoker = true) as
select g.id as gym_id, g.name as source, g.referral_code,
       count(d.id) as installs,
       count(d.id) filter (where d.first_seen > now() - interval '30 days') as installs_30d,
       count(d.id) filter (where greatest(d.pro_until, d.granted_pro_until) > now()) as pro_now
  from public.gyms g left join public.devices d on d.gym_id = g.id
 group by g.id, g.name, g.referral_code
union all
select null, 'No code (ads / organic)', null,
       count(*),
       count(*) filter (where first_seen > now() - interval '30 days'),
       count(*) filter (where greatest(pro_until, granted_pro_until) > now())
  from public.devices where gym_id is null;
grant select on public.installs_by_source to authenticated, service_role;
