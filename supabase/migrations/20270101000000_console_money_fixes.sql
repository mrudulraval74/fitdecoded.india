-- Owner console totals that counted test money, and an out-of-date dollar rate.

-- 1. A gym's "commission paid" and an install's "paid" left out nothing, so test purchases showed as real money
--    on the Gyms and Installs pages (income, commission due and the dashboard already left them out).
create or replace view public.gym_stats with (security_invoker = true) as
select g.id, g.name, g.referral_code, g.city, g.active, g.commission_plan_id,
       (select count(*) from public.devices d where d.gym_id = g.id)                                                as installs,
       (select count(*) from public.devices d where d.gym_id = g.id and greatest(d.pro_until, d.granted_pro_until) > now()) as pro_now,
       coalesce((select sum(amount_inr) from public.payments p where p.gym_id = g.id and p.status = 'paid' and not p.is_test), 0) as revenue_inr,
       coalesce((select sum(amount_inr) from public.commissions c where c.gym_id = g.id and c.status in ('pending','approved') and not c.is_test), 0) as commission_due_inr,
       coalesce((select sum(amount_inr) from public.commissions c where c.gym_id = g.id and c.status = 'paid' and not c.is_test), 0) as commission_paid_inr
from public.gyms g;

drop view if exists public.device_overview;
create view public.device_overview with (security_invoker = true) as
select d.*, g.name as gym_name,
       greatest(d.pro_until, d.granted_pro_until, d.trial_until) > now() as is_pro,
       (select count(*) from public.ai_usage u where u.device_id = d.id and u.created_at > now() - interval '30 days') as ai_requests_30d,
       coalesce((select sum(cost_inr) from public.ai_usage u where u.device_id = d.id), 0) as ai_cost_inr,
       coalesce((select sum(amount_inr) from public.payments p where p.device_id = d.id and p.status = 'paid' and not p.is_test), 0) as paid_inr
from public.devices d left join public.gyms g on g.id = d.gym_id;
grant select on public.gym_stats, public.device_overview to authenticated, service_role;
revoke all on public.gym_stats, public.device_overview from anon;

-- 2. AI cost was converted at ₹84 a dollar; on 1 January 2027 a dollar cost ₹93.58, so every AI cost and the
--    monthly budget alerts came out about 10% too low. Only changed if the owner hasn't set a rate.
update public.app_config set value = '94' where key = 'fx.usd_inr' and value = '84'::jsonb;
