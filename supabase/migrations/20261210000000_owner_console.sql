-- FitDecoded owner console: devices, gyms & referrals, commissions, income, expenses, AI usage and remote app config.
--
-- Security model
--   * Every table has RLS on. Only rows in public.admins (the owner) can read or change anything, through is_admin().
--   * The Android app never touches these tables directly. It talks to the edge functions app-sync and ai-proxy,
--     which use the service-role key on the server.
--   * No health data is stored here: only an anonymous install ID, app/phone version and purchase/usage records.

create extension if not exists pgcrypto;

-- ---------------------------------------------------------------- admins
create table if not exists public.admins (
  user_id    uuid primary key references auth.users(id) on delete cascade,
  email      text,
  created_at timestamptz not null default now()
);
alter table public.admins enable row level security;

create or replace function public.is_admin() returns boolean
language sql stable security definer set search_path = public as $$
  select exists (select 1 from public.admins where user_id = auth.uid());
$$;
revoke all on function public.is_admin() from public;
grant execute on function public.is_admin() to authenticated;

drop policy if exists admins_admin_all on public.admins;
create policy admins_admin_all on public.admins for all to authenticated using (public.is_admin()) with check (public.is_admin());

-- The first person to call this after deploying becomes the owner. Once an admin exists it does nothing.
create or replace function public.claim_first_admin() returns boolean
language plpgsql security definer set search_path = public as $$
begin
  if auth.uid() is null then return false; end if;
  if exists (select 1 from public.admins) then return public.is_admin(); end if;
  -- Serialise concurrent first claims.
  lock table public.admins in exclusive mode;
  if exists (select 1 from public.admins) then return public.is_admin(); end if;
  insert into public.admins(user_id, email) select id, email from auth.users where id = auth.uid();
  return true;
end $$;
revoke all on function public.claim_first_admin() from public;
grant execute on function public.claim_first_admin() to authenticated;

-- ---------------------------------------------------------------- remote app config
create table if not exists public.app_config (
  key         text primary key,
  value       jsonb not null,
  description text,
  is_public   boolean not null default true,   -- public keys are sent to the app by app-sync
  updated_at  timestamptz not null default now(),
  updated_by  uuid
);
alter table public.app_config enable row level security;
drop policy if exists app_config_admin_all on public.app_config;
create policy app_config_admin_all on public.app_config for all to authenticated using (public.is_admin()) with check (public.is_admin());

insert into public.app_config(key, value, description, is_public) values
  ('ai.enabled',              'true',                         'Master switch for cloud AI in the app', true),
  ('ai.model',                '"gemini-3.5-flash"',           'Gemini model used by ai-proxy', false),
  ('ai.fallback_models',      '["gemini-flash-latest","gemini-flash-lite-latest"]', 'Tried in order when the main model is busy', false),
  ('ai.daily_limit_free',     '10',                           'AI requests per install per day (free users)', true),
  ('ai.daily_limit_pro',      '100',                          'AI requests per install per day (Pro users)', true),
  ('ai.daily_global_limit',   '5000',                         'All AI requests per day across every install (cost safety net)', false),
  ('ai.monthly_budget_inr',   '2000',                         'AI stops for everyone once this month''s AI cost reaches this (0 = no cap)', false),
  ('ai.prices_usd_per_million','{"default":{"input":0.30,"output":2.50}}', 'Gemini price per 1M tokens, used to estimate cost', false),
  ('ai.features',             '{"food_photo":true,"food_text":true,"coach":true,"recipes":true,"body_photo":true}', 'Turn single AI features on/off', true),
  ('fx.usd_inr',              '84',                           'USD to INR rate for cost reports', false),
  ('payments.mode',           '"test"',                       'test = dummy checkout, play = Google Play Billing', true),
  ('payments.store_fee_percent','15',                         'Google Play service fee % (deducted to get net income)', false),
  ('plans',                   '{"monthly":{"price_inr":79,"months":1,"enabled":true},"quarterly":{"price_inr":199,"months":3,"enabled":true},"half_yearly":{"price_inr":349,"months":6,"enabled":true},"yearly":{"price_inr":599,"months":12,"enabled":true}}', 'Pro plans shown in the app (test mode prices; Play prices live in Play Console)', true),
  ('referrals.enabled',       'true',                         'Show the gym referral code box in the app', true),
  ('announcement',            '{"enabled":false,"title":"","message":"","url":""}', 'Banner shown on the app home screen', true),
  ('app.min_version_code',    '1',                            'Installs below this version are asked to update', true),
  ('app.latest_version_code', '5',                            'Newest version (installs below it see a soft update hint)', true),
  ('app.features',            '{}',                           'Free-form feature flags read by the app', true),
  ('support.contact',         '"https://veriqon-technologies.onrender.com/"', 'Support link shown in the app', true)
on conflict (key) do nothing;

-- ---------------------------------------------------------------- commission plans & gyms
create table if not exists public.commission_plans (
  id          uuid primary key default gen_random_uuid(),
  name        text not null,
  kind        text not null check (kind in ('percent','flat')),
  value       numeric(12,2) not null check (value >= 0),         -- % of net (percent) or ₹ per payment (flat)
  applies_to  text not null default 'all_payments' check (applies_to in ('first_payment','all_payments','first_months')),
  months      int check (months is null or months > 0),          -- for first_months
  on_net      boolean not null default true,                     -- percent of net (after store fee) or of gross
  active      boolean not null default true,
  notes       text,
  created_at  timestamptz not null default now()
);

create table if not exists public.gyms (
  id                 uuid primary key default gen_random_uuid(),
  name               text not null,
  contact_name       text,
  phone              text,
  email              text,
  city               text,
  referral_code      text not null unique check (referral_code ~ '^[A-Z0-9]{4,16}$'),
  commission_plan_id uuid references public.commission_plans(id) on delete set null,
  upi_id             text,
  active             boolean not null default true,
  notes              text,
  created_at         timestamptz not null default now()
);

-- ---------------------------------------------------------------- installs
create table if not exists public.devices (
  id                uuid primary key,                       -- random install ID made by the app
  user_id           uuid references auth.users(id) on delete set null,
  email             text,
  app_version       text,
  version_code      int,
  android_sdk       int,
  device_model      text,
  locale            text,
  gym_id            uuid references public.gyms(id) on delete set null,
  referred_at       timestamptz,
  plan              text,                                   -- last plan reported by the app
  pro_until         timestamptz,                            -- from purchases
  granted_pro_until timestamptz,                            -- given by the owner from the console
  blocked           boolean not null default false,
  ai_limit_override int,                                    -- per-install daily AI limit (null = use config)
  notes             text,
  first_seen        timestamptz not null default now(),
  last_seen         timestamptz not null default now()
);
create index if not exists devices_last_seen_idx on public.devices(last_seen desc);
create index if not exists devices_gym_idx on public.devices(gym_id);
create index if not exists devices_user_idx on public.devices(user_id);

create table if not exists public.device_days (
  device_id uuid not null references public.devices(id) on delete cascade,
  day       date not null,
  primary key (device_id, day)
);
create index if not exists device_days_day_idx on public.device_days(day);

-- ---------------------------------------------------------------- payments (income)
create table if not exists public.payments (
  id             uuid primary key default gen_random_uuid(),
  device_id      uuid references public.devices(id) on delete set null,
  user_id        uuid,
  gym_id         uuid references public.gyms(id) on delete set null,
  provider       text not null check (provider in ('test','google_play','manual')),
  plan           text,
  amount_inr     numeric(12,2) not null default 0,             -- what the customer paid
  store_fee_inr  numeric(12,2) not null default 0,             -- Google's cut
  net_inr        numeric(12,2) generated always as (amount_inr - store_fee_inr) stored,
  order_id       text unique,
  purchase_token text,
  status         text not null default 'paid' check (status in ('paid','refunded','cancelled','failed','pending')),
  verified       boolean not null default false,               -- checked with Google Play (later)
  is_test        boolean not null default false,
  period_end     timestamptz,
  notes          text,
  paid_at        timestamptz not null default now()
);
create index if not exists payments_paid_at_idx on public.payments(paid_at desc);
create index if not exists payments_gym_idx on public.payments(gym_id);
create index if not exists payments_device_idx on public.payments(device_id);

-- ---------------------------------------------------------------- gym payouts & commissions
create table if not exists public.payouts (
  id         uuid primary key default gen_random_uuid(),
  gym_id     uuid not null references public.gyms(id) on delete restrict,
  amount_inr numeric(12,2) not null,
  method     text,              -- UPI, bank, cash
  reference  text,              -- UTR / transaction id
  paid_on    date not null default current_date,
  notes      text,
  created_at timestamptz not null default now()
);

create table if not exists public.commissions (
  id         uuid primary key default gen_random_uuid(),
  payment_id uuid not null unique references public.payments(id) on delete cascade,
  gym_id     uuid not null references public.gyms(id) on delete cascade,
  plan_id    uuid references public.commission_plans(id) on delete set null,
  amount_inr numeric(12,2) not null,
  status     text not null default 'pending' check (status in ('pending','approved','paid','void')),
  is_test    boolean not null default false,
  payout_id  uuid references public.payouts(id) on delete set null,
  created_at timestamptz not null default now()
);
create index if not exists commissions_gym_idx on public.commissions(gym_id, status);

-- ---------------------------------------------------------------- expenses
create table if not exists public.expenses (
  id          uuid primary key default gen_random_uuid(),
  category    text not null,          -- hosting, ai, marketing, play_console, salary, gym_payout, other
  description text,
  vendor      text,
  amount_inr  numeric(12,2) not null check (amount_inr >= 0),
  spent_on    date not null default current_date,
  recurring   text not null default 'none' check (recurring in ('none','monthly','yearly')),
  created_at  timestamptz not null default now()
);
create index if not exists expenses_spent_on_idx on public.expenses(spent_on desc);

-- ---------------------------------------------------------------- AI usage
create table if not exists public.ai_usage (
  id            bigint generated always as identity primary key,
  device_id     uuid references public.devices(id) on delete set null,
  feature       text,
  model         text,
  input_tokens  int not null default 0,
  output_tokens int not null default 0,
  cost_usd      numeric(12,6) not null default 0,
  cost_inr      numeric(12,4) not null default 0,
  ok            boolean not null default true,
  error         text,
  latency_ms    int,
  has_image     boolean not null default false,
  created_at    timestamptz not null default now()
);
create index if not exists ai_usage_created_idx on public.ai_usage(created_at desc);
create index if not exists ai_usage_device_day_idx on public.ai_usage(device_id, created_at desc);

-- ---------------------------------------------------------------- audit log of console changes
create table if not exists public.admin_audit (
  id         bigint generated always as identity primary key,
  actor      uuid,
  action     text not null,
  table_name text,
  row_id     text,
  detail     jsonb,
  created_at timestamptz not null default now()
);

-- ---------------------------------------------------------------- RLS: owner only, everywhere
do $$
declare t text;
begin
  foreach t in array array['commission_plans','gyms','devices','device_days','payments','payouts','commissions','expenses','ai_usage','admin_audit'] loop
    execute format('alter table public.%I enable row level security', t);
    execute format('drop policy if exists %I on public.%I', t || '_admin_all', t);
    execute format('create policy %I on public.%I for all to authenticated using (public.is_admin()) with check (public.is_admin())', t || '_admin_all', t);
  end loop;
end $$;

-- ---------------------------------------------------------------- triggers
create or replace function public.config_touch() returns trigger language plpgsql as $$
begin new.updated_at := now(); new.updated_by := auth.uid(); return new; end $$;
drop trigger if exists app_config_touch on public.app_config;
create trigger app_config_touch before insert or update on public.app_config for each row execute function public.config_touch();

-- Payments pick up the installing gym automatically and create the gym's commission.
create or replace function public.payment_before() returns trigger language plpgsql security definer set search_path = public as $$
begin
  if new.gym_id is null and new.device_id is not null then
    select gym_id into new.gym_id from public.devices where id = new.device_id;
  end if;
  return new;
end $$;
drop trigger if exists payments_before on public.payments;
create trigger payments_before before insert on public.payments for each row execute function public.payment_before();

create or replace function public.payment_commission() returns trigger language plpgsql security definer set search_path = public as $$
declare
  p public.commission_plans%rowtype;
  g public.gyms%rowtype;
  d public.devices%rowtype;
  base numeric; amt numeric; prior int;
begin
  -- Refunds / cancellations void an unpaid commission.
  if tg_op = 'UPDATE' and new.status <> 'paid' then
    update public.commissions set status = 'void' where payment_id = new.id and status in ('pending','approved');
    return new;
  end if;
  if new.status <> 'paid' or new.gym_id is null then return new; end if;
  if exists (select 1 from public.commissions where payment_id = new.id) then return new; end if;
  select * into g from public.gyms where id = new.gym_id;
  if g.commission_plan_id is null then return new; end if;
  select * into p from public.commission_plans where id = g.commission_plan_id and active;
  if not found then return new; end if;

  if p.applies_to = 'first_payment' then
    select count(*) into prior from public.payments
      where device_id = new.device_id and status = 'paid' and id <> new.id and paid_at <= new.paid_at;
    if prior > 0 then return new; end if;
  elsif p.applies_to = 'first_months' then
    select * into d from public.devices where id = new.device_id;
    if d.referred_at is null or new.paid_at > d.referred_at + make_interval(months => coalesce(p.months, 12)) then return new; end if;
  end if;

  base := case when p.on_net then new.amount_inr - new.store_fee_inr else new.amount_inr end;
  amt := case when p.kind = 'percent' then round(base * p.value / 100.0, 2) else p.value end;
  if amt <= 0 then return new; end if;
  insert into public.commissions(payment_id, gym_id, plan_id, amount_inr, is_test)
    values (new.id, new.gym_id, p.id, amt, new.is_test);
  return new;
end $$;
drop trigger if exists payments_commission on public.payments;
create trigger payments_commission after insert or update of status on public.payments for each row execute function public.payment_commission();

-- Recording a payout marks the gym's approved (or pending) commissions as paid, oldest first, up to the amount.
create or replace function public.record_payout(p_gym uuid, p_amount numeric, p_method text, p_reference text, p_paid_on date, p_notes text)
returns uuid language plpgsql security definer set search_path = public as $$
declare pid uuid; left_amt numeric := p_amount; c record;
begin
  if not public.is_admin() then raise exception 'not allowed'; end if;
  insert into public.payouts(gym_id, amount_inr, method, reference, paid_on, notes)
    values (p_gym, p_amount, p_method, p_reference, coalesce(p_paid_on, current_date), p_notes) returning id into pid;
  for c in select id, amount_inr from public.commissions
           where gym_id = p_gym and status in ('approved','pending') and not is_test order by created_at loop
    exit when left_amt < c.amount_inr;
    update public.commissions set status = 'paid', payout_id = pid where id = c.id;
    left_amt := left_amt - c.amount_inr;
  end loop;
  insert into public.admin_audit(actor, action, table_name, row_id, detail)
    values (auth.uid(), 'payout', 'payouts', pid::text, jsonb_build_object('gym', p_gym, 'amount', p_amount));
  return pid;
end $$;
revoke all on function public.record_payout(uuid, numeric, text, text, date, text) from public;
grant execute on function public.record_payout(uuid, numeric, text, text, date, text) to authenticated;

-- ---------------------------------------------------------------- reporting views (owner only through RLS)
create or replace view public.gym_stats with (security_invoker = true) as
select g.id, g.name, g.referral_code, g.city, g.active, g.commission_plan_id,
       (select count(*) from public.devices d where d.gym_id = g.id)                                                as installs,
       (select count(*) from public.devices d where d.gym_id = g.id and greatest(d.pro_until, d.granted_pro_until) > now()) as pro_now,
       coalesce((select sum(amount_inr) from public.payments p where p.gym_id = g.id and p.status = 'paid' and not p.is_test), 0) as revenue_inr,
       coalesce((select sum(amount_inr) from public.commissions c where c.gym_id = g.id and c.status in ('pending','approved') and not c.is_test), 0) as commission_due_inr,
       coalesce((select sum(amount_inr) from public.commissions c where c.gym_id = g.id and c.status = 'paid'), 0) as commission_paid_inr
from public.gyms g;

create or replace view public.device_overview with (security_invoker = true) as
select d.*, g.name as gym_name,
       greatest(d.pro_until, d.granted_pro_until) > now() as is_pro,
       (select count(*) from public.ai_usage u where u.device_id = d.id and u.created_at > now() - interval '30 days') as ai_requests_30d,
       coalesce((select sum(cost_inr) from public.ai_usage u where u.device_id = d.id), 0) as ai_cost_inr,
       coalesce((select sum(amount_inr) from public.payments p where p.device_id = d.id and p.status = 'paid'), 0) as paid_inr
from public.devices d left join public.gyms g on g.id = d.gym_id;

-- One call for the dashboard. p_from/p_to are inclusive dates.
create or replace function public.admin_dashboard(p_from date, p_to date, p_include_test boolean default false)
returns jsonb language plpgsql stable security definer set search_path = public as $$
declare r jsonb; fee numeric;
begin
  if not public.is_admin() then raise exception 'not allowed'; end if;
  with
  pay as (select * from public.payments where status = 'paid' and (p_include_test or not is_test)
            and paid_at::date between p_from and p_to),
  exp as (select * from public.expenses where spent_on between p_from and p_to),
  ai as  (select * from public.ai_usage where created_at::date between p_from and p_to),
  com as (select c.* from public.commissions c join public.payments p on p.id = c.payment_id
            where c.status <> 'void' and (p_include_test or not c.is_test) and p.paid_at::date between p_from and p_to),
  days as (select generate_series(p_from, p_to, interval '1 day')::date as day)
  select jsonb_build_object(
    'installs_total',   (select count(*) from public.devices),
    'installs_new',     (select count(*) from public.devices where first_seen::date between p_from and p_to),
    'active_1d',        (select count(*) from public.devices where last_seen > now() - interval '1 day'),
    'active_7d',        (select count(*) from public.devices where last_seen > now() - interval '7 days'),
    'active_30d',       (select count(*) from public.devices where last_seen > now() - interval '30 days'),
    'signed_in',        (select count(*) from public.devices where user_id is not null),
    'pro_now',          (select count(*) from public.devices where greatest(pro_until, granted_pro_until) > now()),
    'referred',         (select count(*) from public.devices where gym_id is not null),
    'gyms_active',      (select count(*) from public.gyms where active),
    'revenue_gross',    (select coalesce(sum(amount_inr),0) from pay),
    'store_fees',       (select coalesce(sum(store_fee_inr),0) from pay),
    'revenue_net',      (select coalesce(sum(net_inr),0) from pay),
    'payments_count',   (select count(*) from pay),
    'expenses',         (select coalesce(sum(amount_inr),0) from exp),
    'ai_cost',          (select coalesce(sum(cost_inr),0) from ai),
    'ai_requests',      (select count(*) from ai),
    'ai_errors',        (select count(*) from ai where not ok),
    'commissions',      (select coalesce(sum(amount_inr),0) from com),
    'commission_due',   (select coalesce(sum(amount_inr),0) from public.commissions where status in ('pending','approved') and (p_include_test or not is_test)),
    'by_plan',          (select coalesce(jsonb_object_agg(coalesce(plan,'?'), n), '{}'::jsonb) from (select plan, count(*) n from pay group by plan) x),
    'expenses_by_category', (select coalesce(jsonb_object_agg(category, s), '{}'::jsonb) from (select category, sum(amount_inr) s from exp group by category) x),
    'daily', (select jsonb_agg(jsonb_build_object(
                'day', d.day,
                'revenue', (select coalesce(sum(net_inr),0) from pay where paid_at::date = d.day),
                'expenses', (select coalesce(sum(amount_inr),0) from exp where spent_on = d.day),
                'ai_cost', (select coalesce(sum(cost_inr),0) from ai where created_at::date = d.day),
                'ai_requests', (select count(*) from ai where created_at::date = d.day),
                'new_installs', (select count(*) from public.devices where first_seen::date = d.day),
                'active', (select count(*) from public.device_days dd where dd.day = d.day)
              ) order by d.day) from days d)
  ) into r;
  return r;
end $$;
revoke all on function public.admin_dashboard(date, date, boolean) from public;
grant execute on function public.admin_dashboard(date, date, boolean) to authenticated;

-- AI usage summary per day/feature/model for the AI page.
create or replace function public.admin_ai_summary(p_from date, p_to date)
returns jsonb language plpgsql stable security definer set search_path = public as $$
begin
  if not public.is_admin() then raise exception 'not allowed'; end if;
  return jsonb_build_object(
    'by_feature', (select coalesce(jsonb_agg(x), '[]'::jsonb) from (
        select feature, count(*) requests, sum(input_tokens) input_tokens, sum(output_tokens) output_tokens,
               round(sum(cost_inr),2) cost_inr, count(*) filter (where not ok) errors, round(avg(latency_ms)) avg_ms
        from public.ai_usage where created_at::date between p_from and p_to group by feature order by 2 desc) x),
    'by_model', (select coalesce(jsonb_agg(x), '[]'::jsonb) from (
        select model, count(*) requests, round(sum(cost_inr),2) cost_inr
        from public.ai_usage where created_at::date between p_from and p_to group by model order by 2 desc) x),
    'top_devices', (select coalesce(jsonb_agg(x), '[]'::jsonb) from (
        select device_id, count(*) requests, round(sum(cost_inr),2) cost_inr
        from public.ai_usage where created_at::date between p_from and p_to group by device_id order by 2 desc limit 20) x),
    'today_total', (select count(*) from public.ai_usage where created_at::date = current_date),
    'month_cost_inr', (select coalesce(round(sum(cost_inr),2),0) from public.ai_usage where created_at >= date_trunc('month', now()))
  );
end $$;
revoke all on function public.admin_ai_summary(date, date) from public;
grant execute on function public.admin_ai_summary(date, date) to authenticated;
