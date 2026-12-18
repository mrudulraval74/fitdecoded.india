-- AI cost and abuse guards counted in the database instead of in the edge function.
-- ai-proxy used to download every ai_usage row of the month and add up cost_inr itself. The API returns at most
-- 1000 rows per request (Supabase's default max_rows), so after about 1000 AI calls in a month the total stopped
-- growing and the owner's monthly AI budget was never reached. The free-installs-per-network cap had the same
-- 1000-row ceiling. These two functions return the true totals. Only the server (service_role) may call them.

create or replace function public.ai_cost_since(p_since timestamptz)
returns numeric language sql stable security invoker set search_path = public as $$
  select coalesce(sum(cost_inr), 0) from public.ai_usage where created_at >= p_since;
$$;

create or replace function public.ai_ip_installs(p_ip_hash text, p_since timestamptz, p_device uuid)
returns table (installs int, includes_device boolean)
language sql stable security invoker set search_path = public as $$
  select count(distinct device_id)::int, coalesce(bool_or(device_id = p_device), false)
    from public.ai_usage
   where ip_hash = p_ip_hash and created_at >= p_since and device_id is not null;
$$;

revoke all on function public.ai_cost_since(timestamptz) from public, anon, authenticated;
revoke all on function public.ai_ip_installs(text, timestamptz, uuid) from public, anon, authenticated;
grant execute on function public.ai_cost_since(timestamptz) to service_role;
grant execute on function public.ai_ip_installs(text, timestamptz, uuid) to service_role;
