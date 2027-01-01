-- Owner console: who can reach what, and a worked money example that must agree to the paisa.
-- Runs after access_test.sql on the same throwaway database.
\set ON_ERROR_STOP 1

insert into auth.users(id,email,email_confirmed_at) values ('66666666-6666-6666-6666-666666666666','gym@test',now());
insert into public.commission_plans(id, name, kind, value) values ('a0000000-0000-0000-0000-000000000001','QA 10%','percent',10);
insert into public.gyms(id, name, referral_code, commission_plan_id, portal_email) values
  ('b0000000-0000-0000-0000-000000000001','QA Gym','QAGYM1','a0000000-0000-0000-0000-000000000001','gym@test'),
  ('b0000000-0000-0000-0000-000000000002','Other Gym','QAGYM2','a0000000-0000-0000-0000-000000000001',null);

-- 9. Every table and view, tried by no login, a normal user and a gym login: nothing can be read or changed.
create or replace function pg_temp.try_all(who text) returns void language plpgsql as $$
declare t record; n bigint; tried int := 0;
begin
  for t in select c.oid, c.relname, c.relkind from pg_class c join pg_namespace s on s.oid = c.relnamespace
            where s.nspname = 'public' and c.relkind in ('r','v') order by 1 loop
    tried := tried + 1;
    begin
      execute format('select count(*) from public.%I', t.relname) into n;
      -- Settings the app itself needs (is_public) are the only rows anyone signed in may read.
      -- installs_by_source always has one "no code" line; for anyone but the owner it must say 0.
      if t.relname = 'installs_by_source' then select count(*) into n from public.installs_by_source where gym_id is not null or installs > 0; end if;
      if n > 0 and not (t.relname = 'app_config' and not exists (select 1 from public.app_config where not is_public)) then
        raise exception 'FAIL % reads % rows of %', who, n, t.relname; end if;
    exception when insufficient_privilege then null; end;
    if t.relkind = 'r' then
      begin execute format('delete from public.%I', t.relname); get diagnostics n = row_count;
        if n > 0 then raise exception 'FAIL % deleted from %', who, t.relname; end if;
      exception when insufficient_privilege then null; end;
      begin
        execute (select format('update public.%I set %I = %I', t.relname, a.attname, a.attname) from pg_attribute a
                  where a.attrelid = t.oid and a.attnum > 0 and not a.attisdropped and a.attgenerated = '' and a.attidentity = '' order by a.attnum desc limit 1);
        get diagnostics n = row_count;
        if n > 0 then raise exception 'FAIL % changed %', who, t.relname; end if;
      exception when insufficient_privilege then null; end;
      begin execute format('insert into public.%I default values', t.relname);
        raise exception 'FAIL % inserted into %', who, t.relname;
      exception when insufficient_privilege or not_null_violation or check_violation then null; end;
    end if;
  end loop;
  raise notice 'PASS % reaches none of the % owner tables and views', who, tried;
end $$;
set role anon; set request.jwt.claim.sub = '';
select pg_temp.try_all('no login');
reset role; set role authenticated; set request.jwt.claim.sub = '22222222-2222-2222-2222-222222222222';
select pg_temp.try_all('a normal user');
set request.jwt.claim.sub = '66666666-6666-6666-6666-666666666666';
select pg_temp.try_all('a gym login');
do $$ begin
  begin perform public.record_payout('b0000000-0000-0000-0000-000000000001', 1, 'UPI', 'x', current_date, null); raise exception 'FAIL gym recorded a payout';
  exception when raise_exception then if sqlerrm like 'FAIL%' then raise; end if; end;
  begin perform public.admin_dashboard(current_date, current_date, false); raise exception 'FAIL gym opened the dashboard';
  exception when raise_exception then if sqlerrm like 'FAIL%' then raise; end if; end;
  begin perform public.admin_ai_summary(current_date, current_date); raise exception 'FAIL gym opened AI totals';
  exception when raise_exception then if sqlerrm like 'FAIL%' then raise; end if; end;
  raise notice 'PASS a gym login cannot run owner actions';
end $$;
reset role;

-- 10. Two gyms can't share a code.
do $$ begin
  insert into public.gyms(name, referral_code) values ('Copy', 'QAGYM1'); raise exception 'FAIL duplicate gym code accepted';
exception when unique_violation then raise notice 'PASS a second gym with the same code is refused'; end $$;

-- 11. The worked example in docs/OWNER_CONSOLE_REVIEW.md, on a day with no other data (1 March 2020).
insert into public.devices(id, gym_id, email, referred_at) values
  ('c0000000-0000-0000-0000-000000000001','b0000000-0000-0000-0000-000000000001','ravi@example.test','2020-03-01'),
  ('c0000000-0000-0000-0000-000000000002', null, null, null);
insert into public.payments(id, device_id, gym_id, provider, plan, amount_inr, store_fee_inr, order_id, verified, is_test, paid_at) values
  ('d0000000-0000-0000-0000-000000000001','c0000000-0000-0000-0000-000000000001','b0000000-0000-0000-0000-000000000001','google_play','yearly',599,89.85,'GPA.1',true,false,'2020-03-01 12:00+00'),
  ('d0000000-0000-0000-0000-000000000002','c0000000-0000-0000-0000-000000000002',null,'google_play','monthly',79,11.85,'GPA.2',true,false,'2020-03-01 12:00+00'),
  ('d0000000-0000-0000-0000-000000000003','c0000000-0000-0000-0000-000000000001','b0000000-0000-0000-0000-000000000001','test','yearly',599,0,'TEST.1',false,true,'2020-03-01 12:00+00'),
  ('d0000000-0000-0000-0000-000000000004','c0000000-0000-0000-0000-000000000001','b0000000-0000-0000-0000-000000000001','google_play','yearly',599,89.85,'GPA.fake',false,false,'2020-03-02 12:00+00');
insert into public.expenses(category, amount_inr, spent_on, recurring) values ('hosting', 100, '2020-03-01', 'monthly');
insert into public.ai_usage(feature, model, cost_inr, created_at) values ('qa', 'm', 5.5, '2020-03-01 12:00+00');
-- Google confirming the same order again must not pay the gym twice.
update public.payments set verified = true where id = 'd0000000-0000-0000-0000-000000000001';
update public.payments set status = 'paid' where id = 'd0000000-0000-0000-0000-000000000001';

set role authenticated; set request.jwt.claim.sub = '11111111-1111-1111-1111-111111111111';
do $$ declare d jsonb; begin
  d := public.admin_dashboard('2020-03-01','2020-03-01',false);
  if (d->>'revenue_gross')::numeric <> 678 or (d->>'store_fees')::numeric <> 101.70 or (d->>'revenue_net')::numeric <> 576.30 then
    raise exception 'FAIL income % / % / %', d->>'revenue_gross', d->>'store_fees', d->>'revenue_net'; end if;
  if (d->>'commissions')::numeric <> 50.92 or (d->>'expenses')::numeric <> 100 or (d->>'ai_cost')::numeric <> 5.5 then
    raise exception 'FAIL costs % / % / %', d->>'commissions', d->>'expenses', d->>'ai_cost'; end if;
  if (d->>'revenue_net')::numeric - (d->>'commissions')::numeric - (d->>'expenses')::numeric - (d->>'ai_cost')::numeric <> 419.88 then
    raise exception 'FAIL profit'; end if;
  if (select count(*) from public.commissions where payment_id = 'd0000000-0000-0000-0000-000000000001') <> 1 then raise exception 'FAIL commission not exactly once'; end if;
  if exists (select 1 from public.commissions where payment_id = 'd0000000-0000-0000-0000-000000000004') then raise exception 'FAIL commission for a purchase Google has not confirmed'; end if;
  raise notice 'PASS income, fee, commission (once), costs and profit agree: 678 - 101.70 - 50.92 - 100 - 5.50 = 419.88';
  if (select commission_due_inr from public.gym_stats where name = 'QA Gym') <> 50.92 then raise exception 'FAIL due'; end if;
  if (select paid_inr from public.device_overview where id = 'c0000000-0000-0000-0000-000000000001') <> 1198 then raise exception 'FAIL install total counts test money'; end if;
  raise notice 'PASS test payments earn no payable commission and are left out of totals';
end $$;

-- The gym sees its own money and no names.
set request.jwt.claim.sub = '66666666-6666-6666-6666-666666666666';
do $$ declare p jsonb := public.gym_portal(); begin
  if (p->>'due')::numeric <> 50.92 or (p->>'members')::int <> 1 then raise exception 'FAIL portal %', p; end if;
  if p::text like '%ravi%' or p::text like '%c0000000%' or p::text like '%@%' then raise exception 'FAIL portal shows who the member is'; end if;
  raise notice 'PASS the gym portal shows counts and earnings, no names';
end $$;

-- Payout, then a refund of the other kinds.
set request.jwt.claim.sub = '11111111-1111-1111-1111-111111111111';
select public.record_payout('b0000000-0000-0000-0000-000000000001', 50.92, 'UPI', 'UTR-QA-1', '2020-04-01', null) \g /dev/null
set request.jwt.claim.sub = '66666666-6666-6666-6666-666666666666';
do $$ declare p jsonb := public.gym_portal(); begin
  if (p->>'due')::numeric <> 0 or (p->>'paid')::numeric <> 50.92 or p->'payouts'->0->>'reference' <> 'UTR-QA-1' then raise exception 'FAIL payout in portal %', p; end if;
  raise notice 'PASS a payout clears the amount owed and the gym sees it with its reference';
end $$;
reset role;
update public.payments set status = 'refunded' where id = 'd0000000-0000-0000-0000-000000000001';
insert into public.payments(id, device_id, gym_id, provider, plan, amount_inr, store_fee_inr, order_id, verified, paid_at) values
  ('d0000000-0000-0000-0000-000000000005','c0000000-0000-0000-0000-000000000001','b0000000-0000-0000-0000-000000000001','google_play','monthly',79,11.85,'GPA.5',true,'2020-03-05');
update public.payments set status = 'refunded' where id = 'd0000000-0000-0000-0000-000000000005';
do $$ begin
  if (select status from public.commissions where payment_id = 'd0000000-0000-0000-0000-000000000005') <> 'void' then raise exception 'FAIL refund kept an unpaid commission'; end if;
  if (select status from public.commissions where payment_id = 'd0000000-0000-0000-0000-000000000001') <> 'paid' then raise exception 'FAIL refund changed a paid commission'; end if;
  raise notice 'PASS a refund cancels commission not yet paid out; one already paid out stays as a cost';
end $$;

-- 12. A problem report can be read and closed by the owner only (reads are covered above).
insert into public.owner_alerts(kind, level, period, message) values ('ai_budget', 70, '2020-03', 'qa');
do $$ begin
  insert into public.owner_alerts(kind, level, period, message) values ('ai_budget', 70, '2020-03', 'qa'); raise exception 'FAIL the same budget alert twice';
exception when unique_violation then raise notice 'PASS each AI budget level alerts once a month'; end $$;

-- 13. A double tap claims an AI request once.
do $$ begin
  if not public.ai_claim_request('33333333-3333-3333-3333-333333333333', 'k') or public.ai_claim_request('33333333-3333-3333-3333-333333333333', 'k') then
    raise exception 'FAIL the same AI request was claimed twice'; end if;
  raise notice 'PASS the same AI request sent twice is paid for once';
end $$;
