-- Gym portal: a gym owner signs in to the console with the email the owner saved on the gym and sees only
-- their own gym's summary. They never get table access: everything comes through gym_portal(), which
-- returns counts, money and anonymous member rows (no emails, install IDs or health data).
alter table public.gyms add column if not exists portal_email text;
create unique index if not exists gyms_portal_email_idx on public.gyms (lower(portal_email)) where portal_email is not null;

create or replace function public.gym_portal() returns jsonb
language plpgsql stable security definer set search_path = public as $$
declare g public.gyms; em text; r jsonb;
begin
  if auth.uid() is null then return null; end if;
  -- Only a confirmed email counts, so nobody can claim a gym by signing up with its address unverified.
  select lower(email) into em from auth.users where id = auth.uid() and email_confirmed_at is not null;
  if em is null then return null; end if;
  select * into g from public.gyms where lower(portal_email) = em and active limit 1;
  if g.id is null then return null; end if;

  with
  mem as (select referred_at, greatest(pro_until, granted_pro_until) > now() as is_pro from public.devices where gym_id = g.id),
  pay as (select amount_inr, paid_at from public.payments where gym_id = g.id and status = 'paid' and not is_test),
  com as (select amount_inr, status, created_at from public.commissions where gym_id = g.id and status <> 'void' and not is_test),
  months as (select to_char(date_trunc('month', now()) - (i || ' months')::interval, 'YYYY-MM') as m from generate_series(0, 11) i)
  select jsonb_build_object(
    'gym', jsonb_build_object('name', g.name, 'code', g.referral_code, 'city', g.city),
    'plan', (select jsonb_build_object('kind', p.kind, 'value', p.value, 'applies_to', p.applies_to, 'months', p.months)
             from public.commission_plans p where p.id = g.commission_plan_id),
    'members', (select count(*) from mem),
    'pro_now', (select count(*) from mem where is_pro),
    'revenue', coalesce((select sum(amount_inr) from pay), 0),
    'earned', coalesce((select sum(amount_inr) from com), 0),
    'paid', coalesce((select sum(amount_inr) from com where status = 'paid'), 0),
    'due', coalesce((select sum(amount_inr) from com where status in ('pending','approved')), 0),
    'monthly', (select jsonb_agg(jsonb_build_object(
        'month', mo.m,
        'members', (select count(*) from mem where to_char(referred_at, 'YYYY-MM') = mo.m),
        'payments', (select count(*) from pay where to_char(paid_at, 'YYYY-MM') = mo.m),
        'earned', coalesce((select sum(amount_inr) from com where to_char(created_at, 'YYYY-MM') = mo.m), 0),
        'paid', coalesce((select sum(amount_inr) from com where to_char(created_at, 'YYYY-MM') = mo.m and status = 'paid'), 0)
      ) order by mo.m desc) from months mo),
    'recent_members', (select coalesce(jsonb_agg(jsonb_build_object('joined', referred_at, 'is_pro', is_pro) order by referred_at desc), '[]'::jsonb)
                       from (select * from mem order by referred_at desc nulls last limit 200) x),
    'payouts', (select coalesce(jsonb_agg(jsonb_build_object('paid_on', paid_on, 'amount', amount_inr, 'method', method, 'reference', reference) order by paid_on desc), '[]'::jsonb)
                from (select * from public.payouts where gym_id = g.id order by paid_on desc limit 100) y)
  ) into r;
  return r;
end $$;
revoke all on function public.gym_portal() from public;
grant execute on function public.gym_portal() to authenticated;
