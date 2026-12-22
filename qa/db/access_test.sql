-- Database access and privacy checks. Every block raises an exception (and the run stops) if a check fails.
\set ON_ERROR_STOP 1
insert into auth.users(id,email,email_confirmed_at) values
  ('11111111-1111-1111-1111-111111111111','owner@test',now()),
  ('22222222-2222-2222-2222-222222222222','stranger@test',now()),
  ('44444444-4444-4444-4444-444444444444','member@test',now());
insert into public.admins(user_id, email) values ('11111111-1111-1111-1111-111111111111','owner@test');
insert into public.devices(id) values ('33333333-3333-3333-3333-333333333333');
insert into public.devices(id, user_id, email) values ('55555555-5555-5555-5555-555555555555','44444444-4444-4444-4444-444444444444','member@test');
insert into public.payments(device_id, provider, plan, amount_inr, order_id, status, is_test)
  values ('33333333-3333-3333-3333-333333333333','test','monthly',79,'ORD-1','paid',true);

-- 1. Every table in public has row-level security on.
do $$ declare t text; begin
  select string_agg(relname, ', ') into t from pg_class c join pg_namespace n on n.oid = c.relnamespace
   where n.nspname = 'public' and relkind = 'r' and not relrowsecurity;
  if t is not null then raise exception 'FAIL tables without RLS: %', t; end if;
  raise notice 'PASS every public table has RLS';
end $$;

-- 2. The anonymous API role can't read any table.
set role anon;
do $$ begin
  begin perform 1 from public.devices; raise exception 'FAIL anon can read devices';
  exception when insufficient_privilege then raise notice 'PASS anon cannot read devices'; end;
  begin perform 1 from public.payments; raise exception 'FAIL anon can read payments';
  exception when insufficient_privilege then raise notice 'PASS anon cannot read payments'; end;
end $$;
reset role;

-- 3. A signed-in user who isn't the owner sees nothing and changes nothing.
set role authenticated; set request.jwt.claim.sub = '22222222-2222-2222-2222-222222222222';
do $$ declare n int; begin
  if public.is_admin() then raise exception 'FAIL stranger is admin'; end if;
  if public.claim_first_admin() then raise exception 'FAIL stranger claimed admin'; end if;
  select count(*) into n from public.devices; if n <> 0 then raise exception 'FAIL stranger sees % devices', n; end if;
  select count(*) into n from public.payments; if n <> 0 then raise exception 'FAIL stranger sees % payments', n; end if;
  update public.devices set granted_pro_until = now() + interval '1 year';
  begin insert into public.app_config(key, value) values ('payments.mode', '"test"'); raise exception 'FAIL stranger wrote config';
  exception when insufficient_privilege then null; end;
  begin perform public.admin_dashboard(current_date - 30, current_date, false); raise exception 'FAIL stranger opened dashboard';
  exception when raise_exception then if sqlerrm like 'FAIL%' then raise; end if; end;
  if public.gym_portal() is not null then raise exception 'FAIL stranger got a gym portal'; end if;
  raise notice 'PASS stranger sees and changes nothing';
end $$;
reset role;
do $$ begin
  if exists (select 1 from public.devices where granted_pro_until is not null) then raise exception 'FAIL stranger granted Pro'; end if;
end $$;

-- 4. The owner sees everything.
set role authenticated; set request.jwt.claim.sub = '11111111-1111-1111-1111-111111111111';
do $$ declare n int; begin
  if not public.is_admin() then raise exception 'FAIL owner is not admin'; end if;
  select count(*) into n from public.devices; if n < 2 then raise exception 'FAIL owner sees % devices', n; end if;
  perform public.admin_dashboard(current_date - 30, current_date, false);
  raise notice 'PASS owner sees all data';
end $$;
reset role;

-- 5. AI cost and per-network totals are exact past the API's 1000-row page, and only the server may read them.
insert into public.devices(id) select gen_random_uuid() from generate_series(1, 1500);
insert into public.ai_usage(device_id, feature, model, cost_inr, ok, ip_hash, created_at)
  select id, 'coach', 'm', 0.5, true, 'net-1', now() from public.devices;
do $$ declare total numeric; n int; inc boolean; begin
  set local role service_role;
  total := public.ai_cost_since(now() - interval '1 hour');
  select installs, includes_device into n, inc from public.ai_ip_installs('net-1', now() - interval '1 hour', '33333333-3333-3333-3333-333333333333');
  if total <> 751 then raise exception 'FAIL ai_cost_since = % (want 751)', total; end if;
  if n <> 1502 or not inc then raise exception 'FAIL ai_ip_installs = %, % (want 1502, true)', n, inc; end if;
  raise notice 'PASS AI totals are exact past 1000 rows';
end $$;
set role authenticated;
do $$ begin
  begin perform public.ai_cost_since(now()); raise exception 'FAIL signed-in users can read AI totals';
  exception when insufficient_privilege then raise notice 'PASS AI totals are server-only'; end;
end $$;
reset role;

-- 6. Deleting an account removes the email and account ID from the user's installs.
set role authenticated; set request.jwt.claim.sub = '44444444-4444-4444-4444-444444444444';
select public.delete_user();
reset role;
do $$ begin
  if exists (select 1 from auth.users where id = '44444444-4444-4444-4444-444444444444') then raise exception 'FAIL account still exists'; end if;
  if exists (select 1 from public.devices where id = '55555555-5555-5555-5555-555555555555' and (email is not null or user_id is not null)) then
    raise exception 'FAIL install still holds the deleted account''s email or ID'; end if;
  raise notice 'PASS account deletion leaves no email on installs';
end $$;

-- 7. Cloud-sync backups: a user can read and write only files in their own folder.
insert into storage.objects(bucket_id, name, owner) values
  ('backups', '11111111-1111-1111-1111-111111111111/sync.bin', '11111111-1111-1111-1111-111111111111');
set role authenticated; set request.jwt.claim.sub = '22222222-2222-2222-2222-222222222222';
do $$ declare n int; begin
  select count(*) into n from storage.objects; if n <> 0 then raise exception 'FAIL user sees % backup files of others', n; end if;
  begin insert into storage.objects(bucket_id, name) values ('backups', '11111111-1111-1111-1111-111111111111/evil.bin');
    raise exception 'FAIL user wrote into another user''s backup folder';
  exception when insufficient_privilege then null; end;
  insert into storage.objects(bucket_id, name) values ('backups', '22222222-2222-2222-2222-222222222222/fitdecoded.fdbackup');
  begin insert into storage.objects(bucket_id, name) values ('backups', '22222222-2222-2222-2222-222222222222/movie.mp4');
    raise exception 'FAIL bucket accepts files other than the one sync file';
  exception when insufficient_privilege then null; end;
  raise notice 'PASS backups are private to each user and limited to the sync file';
end $$;
reset role;

-- 8. Retention: the nightly purge clears old network-address hashes and deletes expired logs, and keeps recent rows.
insert into public.ai_usage(feature, model, ip_hash, created_at) values
  ('qa_old_ip', 'm', 'aaaa', now() - interval '8 days'), ('qa_new_ip', 'm', 'bbbb', now() - interval '1 day'),
  ('qa_expired', 'm', null, now() - interval '14 months');
insert into public.free_trials(device_hash, started_at, ends_at, ip_hash) values
  ('qa_trial_old', now() - interval '8 days', now(), 'cccc');
insert into public.api_request_logs(function_name, status, duration_ms, created_at) values
  ('qa_old', 200, 1, now() - interval '31 days'), ('qa_new', 200, 1, now());
set role anon;
do $$ begin
  begin perform public.purge_expired_data(); raise exception 'FAIL anon can run the purge';
  exception when insufficient_privilege then null; end;
end $$;
reset role;
select public.purge_expired_data();
do $$ begin
  if (select ip_hash from public.ai_usage where feature = 'qa_old_ip') is not null then raise exception 'FAIL old AI ip hash kept'; end if;
  if (select ip_hash from public.ai_usage where feature = 'qa_new_ip') is null then raise exception 'FAIL recent AI ip hash cleared too early'; end if;
  if exists (select 1 from public.ai_usage where feature = 'qa_expired') then raise exception 'FAIL expired AI usage kept'; end if;
  if (select ip_hash from public.free_trials where device_hash = 'qa_trial_old') is not null then raise exception 'FAIL old trial ip hash kept'; end if;
  if exists (select 1 from public.api_request_logs where function_name = 'qa_old') then raise exception 'FAIL old request log kept'; end if;
  if not exists (select 1 from public.api_request_logs where function_name = 'qa_new') then raise exception 'FAIL recent request log deleted'; end if;
  raise notice 'PASS retention purge clears old hashes and logs, keeps recent ones';
end $$;
