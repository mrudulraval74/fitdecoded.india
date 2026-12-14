-- AI abuse guard: remember a salted hash of the caller's network address with each AI request, so ai-proxy can
-- cap how many different free installs use AI from one address per day. The raw IP address is never stored.
alter table public.ai_usage add column if not exists ip_hash text;
create index if not exists ai_usage_ip_day_idx on public.ai_usage(ip_hash, created_at desc) where ip_hash is not null;

insert into public.app_config(key, value, description, is_public) values
  ('ai.free_installs_per_ip', '20', 'Different free installs that may use AI from one network address per day (0 = no cap)', false)
on conflict (key) do nothing;
