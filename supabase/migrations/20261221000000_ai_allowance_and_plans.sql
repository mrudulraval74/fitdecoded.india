-- AI allowance in rupees per account, a Weekly plan, and cheaper default models.
-- Needs 20261218000200_ai_guard_totals.sql (ai_cost_since, ai_ip_installs) applied as well.

-- 1. Accounts: installs on one phone share an allowance (and the trial) through the phone's hash.
alter table public.devices add column if not exists device_hash text;
create index if not exists devices_device_hash_idx on public.devices(device_hash) where device_hash is not null;

-- 2. Each AI call records the allowance tier it was made under, for the free/trial ceiling and the console.
alter table public.ai_usage add column if not exists tier text;
create index if not exists ai_usage_tier_idx on public.ai_usage(tier, created_at desc) where tier is not null;

-- What one account (its installs, or its signed-in user) spent on AI since a moment. Server only.
create or replace function public.ai_account_spend(p_devices uuid[], p_user uuid, p_since timestamptz)
returns numeric language sql stable security invoker set search_path = public as $$
  select coalesce(sum(cost_inr), 0) from public.ai_usage
   where created_at >= p_since
     and (device_id = any(p_devices) or (p_user is not null and user_id = p_user));
$$;

-- What all accounts of the given tiers spent since a moment (the shared trial/free ceiling). Server only.
create or replace function public.ai_tier_cost_since(p_tiers text[], p_since timestamptz)
returns numeric language sql stable security invoker set search_path = public as $$
  select coalesce(sum(cost_inr), 0) from public.ai_usage where created_at >= p_since and tier = any(p_tiers);
$$;

revoke all on function public.ai_account_spend(uuid[], uuid, timestamptz) from public, anon, authenticated;
revoke all on function public.ai_tier_cost_since(text[], timestamptz) from public, anon, authenticated;
grant execute on function public.ai_account_spend(uuid[], uuid, timestamptz) to service_role;
grant execute on function public.ai_tier_cost_since(text[], timestamptz) to service_role;

-- 3. Settings (all editable in the owner console › AI).
insert into public.app_config(key, value, description, is_public) values
  ('ai.allowance_inr', '{"trial":3,"free":5,"weekly":10,"paid":40}',
   'AI allowance in ₹ per account: trial (whole trial), free (a month), weekly (a week), paid (a month, every other paid plan)', true),
  ('ai.free_monthly_ceiling_inr', '500', 'Most that all trial and free accounts together may spend on AI in a month (₹). 0 = no ceiling', false),
  ('ai.premium_model', '"gemini-3.5-flash"', 'Better model, only for paid accounts with allowance left, only for ai.premium_features', false),
  ('ai.premium_features', '["food_photo","workout_plan"]', 'Features that use the better model for paid accounts', false),
  ('ai.thinking_level', '{"default":"low","gemini-3.1-flash-lite":"minimal","gemini-3.5-flash-lite":"minimal","gemini-flash-lite-latest":"minimal"}',
   'Gemini thinking level per model (billed as output): minimal, low, medium or high', false)
on conflict (key) do update set value = excluded.value, description = excluded.description, is_public = excluded.is_public;

-- The cheap model is now the default for everything; its own fallback is another Flash-Lite.
update public.app_config set value = '"gemini-3.1-flash-lite"' where key = 'ai.model';
update public.app_config set value = '["gemini-3.5-flash-lite","gemini-flash-lite-latest"]' where key = 'ai.fallback_models';

-- Correct per-model prices (USD per 1M tokens, paid Standard tier; output includes thinking tokens).
-- Unknown models are costed at the dearest Flash rate so the allowance is never under-counted.
update public.app_config set value = '{
  "gemini-3.1-flash-lite":   {"input": 0.25, "output": 1.50},
  "gemini-3.5-flash-lite":   {"input": 0.30, "output": 2.50},
  "gemini-flash-lite-latest":{"input": 0.30, "output": 2.50},
  "gemini-3.5-flash":        {"input": 1.50, "output": 9.00},
  "gemini-flash-latest":     {"input": 1.50, "output": 9.00},
  "default":                 {"input": 1.50, "output": 9.00}
}' where key = 'ai.prices_usd_per_million';

-- Replaced by the allowance (per-account ₹) and the premium-model settings above.
delete from public.app_config where key in ('ai.daily_limit_pro', 'ai.economy_model', 'ai.economy_features');

-- 4. Plans: add Weekly ₹29 (the other four keep their prices). The base plan "weekly" must exist in Play too.
update public.app_config
   set value = value || '{"weekly": {"period": "P1W", "label": "Weekly", "price_inr": 29, "enabled": true}}'::jsonb
 where key = 'plans' and not (value ? 'weekly');
