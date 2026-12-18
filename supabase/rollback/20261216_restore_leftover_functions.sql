-- Restores the 70 leftover functions (from another app) dropped from the FitDecoded project on 16 Dec 2026.
-- Run with: npx supabase db query --remote -f supabase/rollback/20261216_restore_leftover_functions.sql

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.adjust_stock(p_product_id uuid, p_change integer, p_reason text, p_note text DEFAULT ''::text)
 RETURNS integer
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_stock integer;
begin
  if not private.is_owner() then raise exception 'Only the Owner can adjust stock.' using errcode = '42501'; end if;
  if p_change = 0 then raise exception 'Quantity change cannot be zero.'; end if;
  if p_reason not in ('opening','purchase','return','damage','expired','correction') then
    raise exception 'Unsupported stock adjustment reason.';
  end if;
  if p_reason = 'correction' and coalesce(trim(p_note), '') = '' then
    raise exception 'A note is required for stock corrections.';
  end if;
  select stock into v_stock from public.supplement_products where id = p_product_id for update;
  if not found then raise exception 'Product not found.'; end if;
  if v_stock + p_change < 0 then raise exception 'Stock cannot go below zero (current stock %).', v_stock; end if;
  update public.supplement_products set stock = v_stock + p_change where id = p_product_id;
  insert into public.inventory_movements (product_id, quantity_change, reason, stock_after, note, actor_id)
  values (p_product_id, p_change, p_reason, v_stock + p_change, coalesce(p_note, ''), auth.uid());
  return v_stock + p_change;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.announcement_audience(p_filter jsonb)
 RETURNS TABLE(user_id uuid, full_name text, email text, role text)
 LANGUAGE plpgsql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  v_owner boolean := private.is_owner();
  v_trainer boolean := private.is_trainer();
  f jsonb := coalesce(p_filter, '{}'::jsonb);
  v_ids uuid[]; v_roles text[]; v_status text[]; v_plans uuid[];
  v_days integer; v_dues boolean;
begin
  if not (v_owner or v_trainer) then
    raise exception 'Only the Owner or an active Trainer can send announcements.' using errcode = '42501';
  end if;
  if jsonb_typeof(f) <> 'object' then raise exception 'Invalid filter.' using errcode = '22023'; end if;
  if not v_owner and (f ? 'trainer_id' or f ? 'has_dues') then
    raise exception 'This filter is available to the Owner only.' using errcode = '42501';
  end if;
  if f ? 'roles' and not v_owner and exists (select 1 from jsonb_array_elements_text(f->'roles') x where x <> 'member') then
    raise exception 'Trainers can send announcements to their assigned members only.' using errcode = '42501';
  end if;
  if f ? 'user_ids' then select array_agg(private.try_uuid(x)) into v_ids from jsonb_array_elements_text(f->'user_ids') x; end if;
  if f ? 'roles' then select array_agg(x) into v_roles from jsonb_array_elements_text(f->'roles') x; end if;
  if f ? 'member_status' then select array_agg(x) into v_status from jsonb_array_elements_text(f->'member_status') x; end if;
  if f ? 'plan_ids' then select array_agg(private.try_uuid(x)) into v_plans from jsonb_array_elements_text(f->'plan_ids') x; end if;
  if f ? 'expiring_days' then v_days := greatest(0, least((f->>'expiring_days')::int, 365)); end if;
  v_dues := coalesce((f->>'has_dues')::boolean, false);
  if not v_owner then v_roles := array['member']; end if;

  return query
  select p.id, p.full_name, p.email, p.role
  from public.profiles p
  where p.role = any (coalesce(v_roles, array['member']))
    and p.id <> auth.uid()
    and (v_owner or private.is_assigned_trainer(p.id))
    and (v_ids is null or p.id = any (v_ids))
    and (v_status is null or exists (select 1 from public.member_profiles mp where mp.member_id = p.id and mp.status = any (v_status)))
    and (v_plans is null or exists (select 1 from public.memberships m where m.user_id = p.id and m.status = 'active' and m.plan_id = any (v_plans)))
    and (v_days is null or exists (select 1 from public.memberships m
          where m.user_id = p.id and m.status = 'active'
            and m.ends_at >= now() and m.ends_at < now() + make_interval(days => v_days)))
    and (not v_dues or exists (select 1 from public.charge_balances cb
          where cb.member_id = p.id and cb.outstanding_inr > 0 and cb.cancelled_at is null))
    and (not f ? 'trainer_id' or exists (select 1 from public.trainer_member_assignments a
          where a.member_id = p.id and a.active and a.trainer_id = private.try_uuid(f->>'trainer_id')))
  order by p.full_name nulls last, p.id
  limit 5000;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.assign_meal_plan(p_member_id uuid, p_plan_id uuid, p_start_date date DEFAULT NULL::date, p_notes text DEFAULT ''::text)
 RETURNS uuid
 LANGUAGE plpgsql
 SET search_path TO ''
AS $function$
declare v_id uuid;
begin
  if not (private.is_owner() or private.is_assigned_trainer(p_member_id)) then
    raise exception 'Only the Owner or the member''s assigned Trainer can assign plans.' using errcode = '42501';
  end if;
  if not exists (select 1 from public.meal_plans where id = p_plan_id) then raise exception 'Meal plan not found.'; end if;
  update public.meal_plan_assignments set status = 'completed', updated_at = now()
  where member_id = p_member_id and status in ('active','paused');
  insert into public.meal_plan_assignments (member_id, plan_id, assigned_by, start_date, notes)
  values (p_member_id, p_plan_id, auth.uid(),
          coalesce(p_start_date, (now() at time zone 'Asia/Kolkata')::date), coalesce(trim(p_notes), ''))
  returning id into v_id;
  return v_id;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.assign_workout_program(p_member_id uuid, p_program_id uuid, p_start_date date DEFAULT NULL::date, p_notes text DEFAULT ''::text)
 RETURNS uuid
 LANGUAGE plpgsql
 SET search_path TO ''
AS $function$
declare v_id uuid;
begin
  if not (private.is_owner() or private.is_assigned_trainer(p_member_id)) then
    raise exception 'Only the Owner or the member''s assigned Trainer can assign plans.' using errcode = '42501';
  end if;
  if not exists (select 1 from public.workout_programs where id = p_program_id) then raise exception 'Program not found.'; end if;
  update public.workout_assignments set status = 'completed', updated_at = now()
  where member_id = p_member_id and status in ('active','paused');
  insert into public.workout_assignments (member_id, program_id, assigned_by, start_date, notes)
  values (p_member_id, p_program_id, auth.uid(),
          coalesce(p_start_date, (now() at time zone 'Asia/Kolkata')::date), coalesce(trim(p_notes), ''))
  returning id into v_id;
  return v_id;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.book_class(p_class_id uuid)
 RETURNS text
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
declare
  v_cap integer;
  v_count integer;
  v_uid uuid := auth.uid();
begin
  if v_uid is null then return 'not_authenticated'; end if;
  select capacity into v_cap from gym_classes where id = p_class_id;
  if v_cap is null then return 'class_not_found'; end if;
  select count(*) into v_count from class_bookings where class_id = p_class_id and status = 'booked';
  if v_count >= v_cap then return 'class_full'; end if;
  insert into class_bookings (class_id, user_id) values (p_class_id, v_uid)
    on conflict (class_id, user_id) do update set status = 'booked';
  return 'ok';
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.bulk_cancel_job(p_job_id uuid)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_job public.bulk_jobs; v_n integer;
begin
  v_job := private.bulk_job_for_caller(p_job_id);
  if v_job.status in ('completed', 'completed_with_errors', 'cancelled') then
    raise exception 'This job has already finished.' using errcode = '22023';
  end if;
  update public.bulk_job_items set status = 'cancelled' where job_id = p_job_id and status = 'pending';
  get diagnostics v_n = row_count;
  perform private.bulk_set_status(p_job_id, 'cancelled');
  perform private.bulk_refresh_counts(p_job_id);
  return jsonb_build_object('status', 'cancelled', 'cancelled', v_n);
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.bulk_confirm_job(p_job_id uuid, p_typed_count integer DEFAULT NULL::integer)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_job public.bulk_jobs;
begin
  v_job := private.bulk_job_for_caller(p_job_id);
  if v_job.status not in ('draft', 'validated') then raise exception 'This job is already confirmed or finished.' using errcode = '22023'; end if;
  v_job := private.bulk_refresh_counts(p_job_id);
  if v_job.pending_count = 0 then raise exception 'There are no valid records to apply.' using errcode = '22023'; end if;
  if v_job.requires_confirmation and p_typed_count is distinct from v_job.pending_count then
    raise exception 'Type % to confirm this operation.', v_job.pending_count using errcode = '22023';
  end if;
  update public.bulk_jobs set status = 'confirmed', confirmed_at = now(), confirmed_by = auth.uid(), updated_at = now()
  where id = p_job_id;
  return jsonb_build_object('status', 'confirmed', 'to_apply', v_job.pending_count);
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.bulk_create_job(p_client_key uuid, p_kind text, p_items jsonb, p_options jsonb DEFAULT '{}'::jsonb, p_filter jsonb DEFAULT NULL::jsonb, p_title text DEFAULT ''::text, p_source text DEFAULT 'web'::text, p_file_name text DEFAULT NULL::text)
 RETURNS uuid
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  v_id uuid;
  v_role text;
  v_rules record;
  v_count integer;
begin
  if p_client_key is null then raise exception 'A client key is required.' using errcode = '22023'; end if;
  select id into v_id from public.bulk_jobs where created_by = auth.uid() and client_key = p_client_key;
  if v_id is not null then return v_id; end if;            -- same request sent twice

  v_role := case when private.is_owner() then 'admin' when private.is_trainer() then 'trainer' end;
  if v_role is null then
    raise exception 'Only the Owner or an active Trainer can run bulk operations.' using errcode = '42501';
  end if;
  select * into v_rules from private.bulk_kind_rules(p_kind);
  if not ((v_role = 'admin' and v_rules.owner_ok) or (v_role = 'trainer' and v_rules.trainer_ok)) then
    raise exception 'You are not allowed to run this bulk operation.' using errcode = '42501';
  end if;
  if jsonb_typeof(p_items) is distinct from 'array' then raise exception 'Items must be a list.' using errcode = '22023'; end if;
  v_count := jsonb_array_length(p_items);
  if v_count < 1 or v_count > 2000 then raise exception 'Choose between 1 and 2000 records.' using errcode = '22023'; end if;

  insert into public.bulk_jobs (client_key, kind, created_by, created_by_role, source, title, file_name, options, filter, requires_confirmation)
  values (p_client_key, p_kind, auth.uid(), v_role, coalesce(p_source, 'web'), left(coalesce(p_title, ''), 200),
          left(p_file_name, 200), coalesce(p_options, '{}'::jsonb), p_filter, v_rules.needs_confirmation)
  returning id into v_id;

  insert into public.bulk_job_items (job_id, row_number, dedupe_key, target_id, payload, status, error)
  select v_id, x.n, x.key, x.target,
         coalesce(x.payload, '{}'::jsonb),
         case when x.target is null then 'invalid'
              when x.dup > 1 then 'skipped'
              when v_role = 'trainer' and not private.is_assigned_trainer(x.target) then 'invalid'
              else 'pending' end,
         case when x.target is null then 'Missing or invalid record id.'
              when x.dup > 1 then 'Duplicate of row ' || x.first_n || '.'
              when v_role = 'trainer' and not private.is_assigned_trainer(x.target) then 'This member is not assigned to you.'
              end
  from (
    select e.n::int n, private.try_uuid(e.v->>'target_id') target,
           coalesce(e.v->>'target_id', 'row-' || e.n) key, e.v->'payload' payload,
           row_number() over (partition by coalesce(e.v->>'target_id', 'row-' || e.n) order by e.n) dup,
           min(e.n) over (partition by coalesce(e.v->>'target_id', 'row-' || e.n))::int first_n
    from jsonb_array_elements(p_items) with ordinality e(v, n)
  ) x;

  perform private.bulk_refresh_counts(v_id);
  return v_id;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.bulk_retry_failed(p_job_id uuid)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_job public.bulk_jobs; v_n integer;
begin
  v_job := private.bulk_job_for_caller(p_job_id);
  if v_job.status not in ('completed_with_errors', 'running', 'confirmed') then
    raise exception 'Only a job with failed records can be retried.' using errcode = '22023';
  end if;
  update public.bulk_job_items set status = 'pending', validated_at = null
  where job_id = p_job_id and status = 'failed';
  get diagnostics v_n = row_count;
  if v_n = 0 then raise exception 'There are no failed records to retry.' using errcode = '22023'; end if;
  update public.bulk_jobs set status = 'draft', confirmed_at = null, confirmed_by = null, finished_at = null, updated_at = now()
  where id = p_job_id;
  perform private.bulk_refresh_counts(p_job_id);
  return jsonb_build_object('status', 'draft', 'requeued', v_n);
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.bulk_run_job(p_job_id uuid, p_limit integer DEFAULT 25)
 RETURNS jsonb
 LANGUAGE plpgsql
 SET search_path TO ''
AS $function$
declare
  v_job public.bulk_jobs;
  v_item public.bulk_job_items;
  v_result uuid; v_err text; v_state text;
  v_done integer := 0;
begin
  v_job := private.bulk_job_for_caller(p_job_id);
  -- Already finished (e.g. another device completed it): report, change nothing.
  if v_job.status in ('completed', 'completed_with_errors', 'cancelled') then
    return jsonb_build_object('status', v_job.status, 'processed', 0, 'pending', v_job.pending_count,
      'succeeded', v_job.succeeded_count, 'failed', v_job.failed_count,
      'invalid', v_job.invalid_count, 'skipped', v_job.skipped_count);
  end if;
  if v_job.status not in ('confirmed', 'running') then
    raise exception 'Confirm the job before running it.' using errcode = '22023';
  end if;
  perform private.bulk_set_status(p_job_id, 'running');
  perform set_config('mpf.bulk_job_id', p_job_id::text, true);   -- tags audit_logs rows

  for v_item in select * from private.bulk_claim_items(p_job_id, array['pending'], p_limit, false) loop
    begin
      v_result := private.bulk_apply(v_job.kind, v_item.target_id, v_item.payload, v_job.options);
      perform private.bulk_mark_item(v_item.id, 'succeeded', null, null, v_result, false);
    exception when others then
      get stacked diagnostics v_err = message_text, v_state = returned_sqlstate;
      perform private.bulk_mark_item(v_item.id, 'failed', v_err, v_state, null, false);
    end;
    v_done := v_done + 1;
  end loop;

  perform set_config('mpf.bulk_job_id', '', true);
  v_job := private.bulk_refresh_counts(p_job_id);
  if v_job.pending_count = 0 then
    perform private.bulk_set_status(p_job_id,
      case when v_job.failed_count > 0 then 'completed_with_errors' else 'completed' end);
    v_job := private.bulk_refresh_counts(p_job_id);
  end if;
  return jsonb_build_object('status', v_job.status, 'processed', v_done, 'pending', v_job.pending_count,
    'succeeded', v_job.succeeded_count, 'failed', v_job.failed_count,
    'invalid', v_job.invalid_count, 'skipped', v_job.skipped_count);
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.bulk_validate_job(p_job_id uuid, p_limit integer DEFAULT 50)
 RETURNS jsonb
 LANGUAGE plpgsql
 SET search_path TO ''
AS $function$
declare
  v_job public.bulk_jobs;
  v_item public.bulk_job_items;
  v_err text; v_state text;
begin
  v_job := private.bulk_job_for_caller(p_job_id);
  if v_job.status not in ('draft', 'validated') then
    raise exception 'This job can no longer be validated.' using errcode = '22023';
  end if;
  for v_item in select * from private.bulk_claim_items(p_job_id, array['pending'], p_limit, true) loop
    begin
      perform private.bulk_apply(v_job.kind, v_item.target_id, v_item.payload, v_job.options);
      raise exception using errcode = 'MPF00', message = 'dry-run ok';   -- undo the change
    exception
      when sqlstate 'MPF00' then
        perform private.bulk_mark_item(v_item.id, 'pending', null, null, null, true);
      when others then
        get stacked diagnostics v_err = message_text, v_state = returned_sqlstate;
        perform private.bulk_mark_item(v_item.id, 'invalid', v_err, v_state, null, true);
    end;
  end loop;
  if not exists (select 1 from public.bulk_job_items where job_id = p_job_id and status = 'pending' and validated_at is null) then
    perform private.bulk_set_status(p_job_id, 'validated');
  end if;
  v_job := private.bulk_refresh_counts(p_job_id);
  return jsonb_build_object('status', v_job.status,
    'remaining', (select count(*) from public.bulk_job_items where job_id = p_job_id and status = 'pending' and validated_at is null),
    'valid', v_job.pending_count, 'invalid', v_job.invalid_count, 'skipped', v_job.skipped_count);
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.cancel_booking(p_class_id uuid)
 RETURNS text
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
begin
  update class_bookings set status = 'cancelled'
  where user_id = auth.uid() and class_id = p_class_id and status = 'booked';
  return 'ok';
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.cancel_my_order(p_order_id uuid)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
begin
  update public.orders set status = 'cancelled'
  where id = p_order_id and user_id = auth.uid() and status = 'placed';
  if not found then raise exception 'Only your placed orders can be cancelled.'; end if;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.check_in_streaks()
 RETURNS TABLE(threshold integer, current_weeks integer, best_weeks integer, this_week_days integer)
 LANGUAGE plpgsql
 STABLE
 SET search_path TO 'public'
AS $function$
declare
  t integer;
begin
  foreach t in array array[1, 3, 5] loop
    return query
    with days as (
      select distinct (c.checked_in_at at time zone 'Asia/Kolkata')::date as d
      from check_ins c where c.user_id = (select auth.uid())
    ),
    weeks as (select date_trunc('week', d)::date as wk, count(*)::int as n from days group by 1),
    qualified as (select wk from weeks where n >= t),
    grouped as (select wk, wk - (row_number() over (order by wk) * 7)::int as g from qualified),
    runs as (select count(*)::int as len, max(wk) as last_wk from grouped group by g),
    cur as (select date_trunc('week', now() at time zone 'Asia/Kolkata')::date as w)
    select t,
      coalesce((select r.len from runs r, cur where r.last_wk in (cur.w, cur.w - 7) order by r.last_wk desc limit 1), 0),
      coalesce((select max(r.len) from runs r), 0),
      coalesce((select wk.n from weeks wk, cur where wk.wk = cur.w), 0);
  end loop;
end $function$;

-- previous grants: {postgres=X/postgres,anon=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.check_request()
 RETURNS void
 LANGUAGE plpgsql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_uid uuid;
begin
  v_uid := private.try_uuid(nullif(current_setting('request.jwt.claims', true), '')::jsonb ->> 'sub');
  if v_uid is null then return; end if;   -- anonymous requests: unchanged
  if exists (select 1 from auth.users u where u.id = v_uid and u.banned_until is not null and u.banned_until > now()) then
    raise exception 'This account has been disabled. Contact the gym.'
      using errcode = '42501', hint = 'account_disabled';
  end if;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.delete_my_account(p_confirm text)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v uuid := auth.uid(); v_role text;
begin
  if v is null then raise exception 'Sign in is required.' using errcode = '42501'; end if;
  if p_confirm is distinct from 'DELETE' then raise exception 'Type DELETE to confirm account deletion.'; end if;
  select role into v_role from public.profiles where id = v;
  if v_role = 'admin' then
    raise exception 'The Owner account cannot be deleted from the app. Transfer ownership first.';
  end if;

  delete from public.body_measurements where member_id = v;
  delete from public.daily_wellness where member_id = v;
  delete from public.daily_activity where member_id = v;
  delete from public.progress_photos where member_id = v;
  delete from public.meal_logs where user_id = v;
  delete from public.water_logs where user_id = v;
  delete from public.workouts where user_id = v;
  delete from public.check_ins where user_id = v;
  delete from public.checkin_qr_tokens where member_id = v;
  delete from public.cart_items where user_id = v;
  delete from public.class_bookings where user_id = v;
  delete from public.notifications where user_id = v;
  delete from public.direct_messages where sender_id = v or recipient_id = v;
  delete from public.member_notes where member_id = v;
  delete from public.workout_assignments where member_id = v;
  delete from public.meal_plan_assignments where member_id = v;
  delete from public.support_requests where member_id = v;
  update public.trainer_member_assignments set active = false, ended_at = now() where (member_id = v or trainer_id = v) and active;
  delete from public.member_profiles where member_id = v;
  delete from public.trainer_profiles where trainer_id = v;
  delete from public.user_consents where user_id = v;

  update public.profiles set full_name = 'Deleted account', email = '', phone = null, avatar_url = null where id = v;
  insert into public.audit_logs (actor_id, table_name, record_id, action, new_data)
  values (v, 'accounts', v::text, 'DELETE', jsonb_build_object('event', 'account_deleted_by_user'));

  -- Disable sign-in permanently and remove identifiers from Auth.
  delete from auth.identities where user_id = v;
  delete from auth.sessions where user_id = v;
  delete from auth.refresh_tokens where user_id = v::text;
  update auth.users set email = 'deleted+' || v || '@invalid.mpfitness', phone = null,
    encrypted_password = '', raw_user_meta_data = '{}'::jsonb, banned_until = 'infinity'
  where id = v;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.event_eligibility(p_event_id uuid, p_dob date DEFAULT NULL::date, p_gender text DEFAULT NULL::text)
 RETURNS jsonb
 LANGUAGE plpgsql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  e public.events;
  v_dob date := p_dob;
  v_source text := 'input';
  v_out jsonb := '[]';
  d public.event_distances;
  v_on date;
  v_age integer;
  v_group public.event_age_groups;
  v_has_groups boolean;
  v_reason text;
  v_tier public.event_price_tiers;
begin
  if not private.can_view_event(p_event_id) then raise exception 'Event not found.' using errcode = 'P0002'; end if;
  select * into e from public.events where id = p_event_id;
  if v_dob is null then
    select date_of_birth into v_dob from public.member_profiles where member_id = auth.uid();
    v_source := 'profile';
  end if;
  if v_dob is null then
    return jsonb_build_object('needs_dob', true, 'event_id', e.id);
  end if;
  if v_dob > private.ist_today() or v_dob < date '1900-01-01' then raise exception 'Enter a valid date of birth.'; end if;
  if p_gender is not null and not p_gender = any (e.gender_categories) then
    raise exception 'Choose one of this event''s categories.';
  end if;

  for d in select * from public.event_distances where event_id = e.id and active order by sort_order, distance_km loop
    v_on := coalesce(d.age_eligibility_date, e.age_eligibility_date, e.event_date);
    v_age := private.age_on(v_dob, v_on);
    v_reason := null;
    v_group := null;
    if d.min_age is not null and v_age < d.min_age then
      v_reason := format('Minimum age is %s on %s.', d.min_age, to_char(v_on, 'DD Mon YYYY'));
    elsif d.max_age is not null and v_age > d.max_age then
      v_reason := format('Maximum age is %s on %s.', d.max_age, to_char(v_on, 'DD Mon YYYY'));
    elsif cardinality(d.gender_categories) > 0 and p_gender is not null and not p_gender = any (d.gender_categories) then
      v_reason := 'Not offered for this category.';
    end if;
    select exists (select 1 from public.event_age_groups g where g.event_id = e.id and g.active
                   and (cardinality(g.distance_ids) = 0 or d.id = any (g.distance_ids))) into v_has_groups;
    if v_reason is null and v_has_groups then
      select * into v_group from public.event_age_groups g
      where g.event_id = e.id and g.active
        and (cardinality(g.distance_ids) = 0 or d.id = any (g.distance_ids))
        and v_age >= g.min_age and (g.max_age is null or v_age <= g.max_age)
        and (g.gender_category is null or g.gender_category = p_gender)
      order by (g.gender_category is null), g.sort_order, g.min_age
      limit 1;
      if v_group.id is null then
        v_reason := case when p_gender is null and exists (
                          select 1 from public.event_age_groups g where g.event_id = e.id and g.active and g.gender_category is not null
                            and (cardinality(g.distance_ids) = 0 or d.id = any (g.distance_ids))
                            and v_age >= g.min_age and (g.max_age is null or v_age <= g.max_age))
                         then 'Choose a category to see the age group.'
                         else format('No age group for age %s.', v_age) end;
      end if;
    end if;
    v_tier := null;
    select * into v_tier from public.event_price_tiers t
    where t.distance_id = d.id and t.active
      and (t.age_group_id is null or t.age_group_id = v_group.id)
      and (t.starts_at is null or t.starts_at <= now()) and (t.ends_at is null or t.ends_at > now())
    order by (t.age_group_id is null), t.starts_at desc nulls last
    limit 1;
    v_out := v_out || jsonb_build_object(
      'distance_id', d.id, 'name', d.name, 'distance_km', d.distance_km,
      'eligibility_date', v_on, 'age', v_age, 'is_minor', v_age < 18,
      'eligible', v_reason is null, 'reason', v_reason,
      'age_group_id', v_group.id, 'age_group', v_group.name,
      'registration_open', d.registration_open,
      'fee_inr', v_tier.fee_inr, 'price_label', v_tier.label);
  end loop;
  return jsonb_build_object('needs_dob', false, 'dob_source', v_source, 'event_id', e.id, 'distances', v_out);
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.export_my_data()
 RETURNS jsonb
 LANGUAGE plpgsql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v uuid := auth.uid();
begin
  if v is null then raise exception 'Sign in is required.' using errcode = '42501'; end if;
  return jsonb_build_object(
    'exported_at', now(),
    'profile', (select to_jsonb(p) - 'id' from public.profiles p where p.id = v),
    'member_profile', (select to_jsonb(m) from public.member_profiles m where m.member_id = v),
    'trainer_profile', (select to_jsonb(t) from public.trainer_profiles t where t.trainer_id = v),
    'consents', (select coalesce(jsonb_agg(to_jsonb(c)), '[]') from public.user_consents c where c.user_id = v),
    'memberships', (select coalesce(jsonb_agg(to_jsonb(m)), '[]') from public.memberships m where m.user_id = v),
    'charges', (select coalesce(jsonb_agg(to_jsonb(c)), '[]') from public.charges c where c.member_id = v),
    'payments', (select coalesce(jsonb_agg(to_jsonb(p)), '[]') from public.payments p where p.member_id = v),
    'check_ins', (select coalesce(jsonb_agg(jsonb_build_object('at', c.checked_in_at, 'method', c.method)), '[]') from public.check_ins c where c.user_id = v),
    'workouts', (select coalesce(jsonb_agg(to_jsonb(w) || jsonb_build_object('sets',
        (select coalesce(jsonb_agg(to_jsonb(s)), '[]') from public.workout_sets s where s.workout_id = w.id))), '[]')
        from public.workouts w where w.user_id = v),
    'meal_logs', (select coalesce(jsonb_agg(to_jsonb(m)), '[]') from public.meal_logs m where m.user_id = v),
    'water_logs', (select coalesce(jsonb_agg(to_jsonb(w)), '[]') from public.water_logs w where w.user_id = v),
    'body_measurements', (select coalesce(jsonb_agg(to_jsonb(b)), '[]') from public.body_measurements b where b.member_id = v),
    'daily_wellness', (select coalesce(jsonb_agg(to_jsonb(d)), '[]') from public.daily_wellness d where d.member_id = v),
    'daily_activity', (select coalesce(jsonb_agg(to_jsonb(d)), '[]') from public.daily_activity d where d.member_id = v),
    'progress_photos', (select coalesce(jsonb_agg(jsonb_build_object('taken_on', p.taken_on, 'pose', p.pose, 'path', p.storage_path)), '[]')
        from public.progress_photos p where p.member_id = v),
    'orders', (select coalesce(jsonb_agg(to_jsonb(o)), '[]') from public.orders o where o.user_id = v),
    'requests', (select coalesce(jsonb_agg(to_jsonb(r)), '[]') from public.support_requests r where r.member_id = v),
    'messages_sent', (select count(*) from public.direct_messages d where d.sender_id = v),
    'shared_coach_feedback', (select coalesce(jsonb_agg(jsonb_build_object('at', n.created_at, 'note', n.body)), '[]')
        from public.member_notes n where n.member_id = v and n.shared_with_member)
  );
end $function$;

-- previous grants: {postgres=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.fulfill_payment(p_rzp_order_id text, p_payment_id text)
 RETURNS text
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
declare
  po public.payment_orders%rowtype;
  v_plan public.membership_plans%rowtype;
  v_start timestamptz;
  v_order_id uuid;
  v_item jsonb;
begin
  select * into po from payment_orders where razorpay_order_id = p_rzp_order_id for update;
  if not found then return 'not_found'; end if;
  if po.status = 'paid' then return 'already_paid'; end if;

  if po.kind = 'membership' then
    select * into v_plan from membership_plans where id = (po.snapshot->>'plan_id')::uuid;
    if not found then return 'plan_not_found'; end if;
    -- Extend from the end of any active membership so no days are lost.
    select greatest(now(), coalesce(max(ends_at), now())) into v_start
      from memberships where user_id = po.user_id and status = 'active';
    update memberships set status = 'expired' where user_id = po.user_id and status = 'active';
    insert into memberships (user_id, plan_id, starts_at, ends_at, status)
      values (po.user_id, v_plan.id, now(), v_start + make_interval(days => v_plan.duration_days), 'active')
      returning id into v_order_id;
  else
    insert into orders (user_id, total_inr, status, payment_status, razorpay_payment_id)
      values (po.user_id, po.amount_paise / 100, 'confirmed', 'paid', p_payment_id)
      returning id into v_order_id;
    for v_item in select * from jsonb_array_elements(po.snapshot->'items') loop
      insert into order_items (order_id, product_id, product_name, qty, unit_price_inr)
        values (v_order_id, (v_item->>'product_id')::uuid, v_item->>'name',
                (v_item->>'qty')::int, (v_item->>'unit_price_inr')::int);
      update supplement_products set stock = greatest(stock - (v_item->>'qty')::int, 0)
        where id = (v_item->>'product_id')::uuid;
      delete from cart_items where user_id = po.user_id and product_id = (v_item->>'product_id')::uuid;
    end loop;
  end if;

  update payment_orders
    set status = 'paid', razorpay_payment_id = p_payment_id, paid_at = now(), result_ref = v_order_id
    where id = po.id;
  return 'paid';
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.get_unassigned_members(p_search text DEFAULT NULL::text, p_limit integer DEFAULT 25, p_offset integer DEFAULT 0)
 RETURNS TABLE(id uuid, full_name text, email text, phone text, status text, total_count bigint)
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
  with filtered as (
    select
      p.id,
      p.full_name,
      p.email,
      p.phone,
      coalesce(mp.status, 'active') as status
    from public.profiles p
    left join public.member_profiles mp on mp.member_id = p.id
    where p.role = 'member'
      and p.email <> ''
      and not exists (
        select 1 from public.trainer_member_assignments a
        where a.member_id = p.id and a.active
      )
      and (
        p_search is null
        or p_search = ''
        or p.full_name ilike '%' || p_search || '%'
        or p.email ilike '%' || p_search || '%'
        or p.phone ilike '%' || p_search || '%'
      )
  ),
  counted as (
    select count(*) as cnt from filtered
  )
  select
    f.id,
    f.full_name,
    f.email,
    f.phone,
    f.status,
    coalesce(c.cnt, 0)::bigint as total_count
  from filtered f
  cross join counted c
  order by f.full_name
  limit coalesce(p_limit, 25) offset coalesce(p_offset, 0);
$function$;

-- previous grants: {postgres=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.handle_new_user()
 RETURNS trigger
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$ begin
  insert into public.profiles (id, email, full_name)
  values (
    new.id,
    coalesce(new.email, ''),
    coalesce(new.raw_user_meta_data->>'full_name', split_part(coalesce(new.email, 'member'), '@', 1))
  )
  on conflict (id) do nothing;
  return new;
end; $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.is_staff()
 RETURNS boolean
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO 'public'
AS $function$ select exists (select 1 from public.profiles where id = (select auth.uid()) and role in ('trainer','admin')); $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.issue_checkin_qr()
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_uid uuid := auth.uid(); v_token uuid; v_exp timestamptz := now() + interval '90 seconds';
begin
  if not exists (select 1 from public.profiles where id = v_uid and role = 'member') then
    raise exception 'Only members can generate a check-in code.' using errcode = '42501';
  end if;
  if not exists (select 1 from public.memberships where user_id = v_uid and status = 'active'
                 and starts_at <= now() and ends_at > now()) then
    raise exception 'You need an active membership to check in.';
  end if;
  delete from public.checkin_qr_tokens where member_id = v_uid and (expires_at < now() or used_at is not null);
  insert into public.checkin_qr_tokens (member_id, expires_at) values (v_uid, v_exp) returning token into v_token;
  return jsonb_build_object('token', v_token, 'expires_at', v_exp);
end $function$;

-- previous grants: {=X/postgres,postgres=X/postgres,anon=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.marathon_set_updated_at()
 RETURNS trigger
 LANGUAGE plpgsql
 SET search_path TO 'public'
AS $function$
BEGIN NEW.updated_at = now(); RETURN NEW; END
$function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.mark_all_notifications_read()
 RETURNS integer
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  v_user uuid := auth.uid();
  v_count integer;
begin
  if v_user is null then
    raise exception 'Not authenticated' using errcode = '42501';
  end if;
  update public.notifications
  set read_at = now()
  where user_id = v_user and read_at is null;
  get diagnostics v_count = row_count;
  return v_count;
end;
$function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.mark_notification_read(p_id uuid)
 RETURNS boolean
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  v_user uuid := auth.uid();
begin
  if v_user is null then
    raise exception 'Not authenticated' using errcode = '42501';
  end if;
  update public.notifications
  set read_at = now()
  where id = p_id and user_id = v_user and read_at is null;
  return found;
end;
$function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.my_access()
 RETURNS jsonb
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
  select jsonb_build_object(
    'user_id', p.id,
    'role', p.role,
    'trainer_status', case when p.role = 'trainer' then coalesce(tp.status, 'active') end,
    'is_owner', p.role = 'admin',
    'is_active_trainer', p.role = 'trainer' and coalesce(tp.status, 'active') <> 'inactive',
    'disabled', coalesce(u.banned_until > now(), false),
    'checked_at', now())
  from public.profiles p
  left join public.trainer_profiles tp on tp.trainer_id = p.id
  left join auth.users u on u.id = p.id
  where p.id = auth.uid();
$function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.my_conversations()
 RETURNS TABLE(other_id uuid, other_name text, other_role text, last_body text, last_at timestamp with time zone, unread bigint)
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
  with mine as (
    select case when m.sender_id = auth.uid() then m.recipient_id else m.sender_id end as other_id, m.*
    from public.direct_messages m
    where m.sender_id = auth.uid() or m.recipient_id = auth.uid()
  ), last_msg as (
    select distinct on (other_id) other_id, body, created_at from mine order by other_id, created_at desc
  )
  select l.other_id, p.full_name, p.role, l.body, l.created_at,
    (select count(*) from mine u where u.other_id = l.other_id and u.recipient_id = auth.uid() and u.read_at is null)
  from last_msg l join public.profiles p on p.id = l.other_id
  order by l.created_at desc
  limit 200;
$function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.my_event_permissions(p_event_id uuid)
 RETURNS text[]
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
  select case
    when private.is_owner() then array['owner'] || private.event_staff_permissions()
    when private.is_trainer() then coalesce((select s.permissions from public.event_staff s
                                             where s.event_id = p_event_id and s.trainer_id = auth.uid()), '{}')
    else '{}'::text[] end;
$function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.my_message_contacts()
 RETURNS TABLE(id uuid, full_name text, role text)
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
  select p.id, p.full_name, p.role from public.profiles p
  where p.id <> auth.uid() and (
    private.is_owner()
    or p.role = 'admin'
    or private.is_assigned_trainer(p.id)
    or private.is_my_trainer(p.id))
  order by p.role, p.full_name
  limit 500;
$function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.my_notification_preferences()
 RETURNS TABLE(category text, label text, description text, essential boolean, can_opt_out boolean, channels text[], in_app boolean, push boolean, email boolean)
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
  select c.id, c.label, c.description, c.essential, c.member_can_opt_out, c.channels,
    c.essential or not c.member_can_opt_out or coalesce((select p.enabled from public.notification_preferences p
      where p.user_id = auth.uid() and p.category = c.id and p.channel = 'in_app'), true),
    c.essential or not c.member_can_opt_out or coalesce((select p.enabled from public.notification_preferences p
      where p.user_id = auth.uid() and p.category = c.id and p.channel = 'push'), true),
    c.essential or not c.member_can_opt_out or coalesce((select p.enabled from public.notification_preferences p
      where p.user_id = auth.uid() and p.category = c.id and p.channel = 'email'), true)
  from public.notification_categories c
  where auth.uid() is not null
  order by c.sort_order;
$function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_account_status(p_user_ids uuid[])
 RETURNS TABLE(user_id uuid, last_sign_in_at timestamp with time zone, invite_pending boolean, disabled boolean)
 LANGUAGE plpgsql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
begin
  if not private.is_owner() then raise exception 'Only the Owner can view account status.' using errcode = '42501'; end if;
  if coalesce(array_length(p_user_ids, 1), 0) > 500 then raise exception 'Ask for at most 500 accounts at a time.'; end if;
  return query
    select u.id, u.last_sign_in_at, u.last_sign_in_at is null,
      coalesce(u.banned_until > now(), false)
    from auth.users u where u.id = any(p_user_ids);
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_assign_membership(p_member_id uuid, p_plan_id uuid, p_starts_on date DEFAULT NULL::date, p_create_charge boolean DEFAULT true, p_discount numeric DEFAULT 0, p_joining_fee numeric DEFAULT 0, p_request_id uuid DEFAULT NULL::uuid)
 RETURNS uuid
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  v_plan public.membership_plans%rowtype;
  v_start timestamptz;
  v_end timestamptz;
  v_id uuid;
  v_had_prior boolean;
  v_amount numeric;
  v_existing public.memberships%rowtype;
begin
  if not private.is_owner() then raise exception 'Only the Owner can assign memberships.' using errcode = '42501'; end if;
  if p_request_id is not null then
    select * into v_existing from public.memberships where request_id = p_request_id;
    if found then
      if v_existing.user_id <> p_member_id then raise exception 'This request was already used for another member.'; end if;
      return v_existing.id;
    end if;
  end if;
  if not exists (select 1 from public.profiles where id = p_member_id and role = 'member') then
    raise exception 'Member not found.';
  end if;
  select * into v_plan from public.membership_plans where id = p_plan_id and active;
  if not found then raise exception 'Plan not found or inactive.'; end if;
  if coalesce(p_discount, 0) < 0 or coalesce(p_discount, 0) > v_plan.price_inr then raise exception 'Discount is not valid.'; end if;
  if coalesce(p_joining_fee, 0) < 0 then raise exception 'Joining fee cannot be negative.'; end if;

  if p_starts_on is null then
    select greatest(now(), coalesce(max(ends_at), now())) into v_start from public.memberships
    where user_id = p_member_id and status = 'active';
  else
    v_start := (p_starts_on::timestamp at time zone 'Asia/Kolkata');
  end if;
  v_end := v_start + make_interval(days => v_plan.duration_days);
  if exists (select 1 from public.memberships m where m.user_id = p_member_id and m.status = 'active'
             and tstzrange(m.starts_at, m.ends_at) && tstzrange(v_start, v_end)) then
    raise exception 'This period overlaps an existing active membership. Choose a later start date.';
  end if;
  select exists (select 1 from public.memberships where user_id = p_member_id) into v_had_prior;

  insert into public.memberships (user_id, plan_id, starts_at, ends_at, status, request_id)
  values (p_member_id, p_plan_id, v_start, v_end, 'active', p_request_id) returning id into v_id;
  insert into public.membership_events (membership_id, event, actor_id)
  values (v_id, case when v_had_prior then 'renewed' else 'created' end, auth.uid());

  if p_create_charge then
    v_amount := v_plan.price_inr - coalesce(p_discount, 0);
    if v_amount > 0 then
      insert into public.charges (member_id, kind, description, amount_inr, due_on, membership_id)
      values (p_member_id, 'membership', v_plan.name || case when coalesce(p_discount, 0) > 0
        then ' (discount â‚¹' || p_discount || ')' else '' end, v_amount, (v_start at time zone 'Asia/Kolkata')::date, v_id);
    end if;
    if coalesce(p_joining_fee, 0) > 0 then
      insert into public.charges (member_id, kind, description, amount_inr, due_on, membership_id)
      values (p_member_id, 'joining_fee', 'Joining fee', p_joining_fee, (v_start at time zone 'Asia/Kolkata')::date, v_id);
    end if;
  end if;
  insert into public.member_profiles (member_id, status) values (p_member_id, 'active')
  on conflict (member_id) do update set status = 'active'
    where public.member_profiles.status in ('lead','trial','expired','cancelled','frozen');
  perform private.notify(p_member_id, 'membership', 'Membership ' || case when v_had_prior then 'renewed' else 'activated' end,
    v_plan.name || ' until ' || to_char(v_end at time zone 'Asia/Kolkata', 'DD Mon YYYY'), '/m/membership');
  return v_id;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_attendance_report(p_from date, p_to date)
 RETURNS jsonb
 LANGUAGE plpgsql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  v_from timestamptz := p_from::timestamp at time zone 'Asia/Kolkata';
  v_to timestamptz := (p_to + 1)::timestamp at time zone 'Asia/Kolkata';
begin
  if not private.is_owner() then raise exception 'Only the Owner can view reports.' using errcode = '42501'; end if;
  if p_to < p_from then raise exception 'End date must be on or after start date.'; end if;
  if p_to - p_from > 366 then raise exception 'Choose a range of one year or less.'; end if;
  return jsonb_build_object(
    'total', (select count(*) from public.check_ins where checked_in_at >= v_from and checked_in_at < v_to),
    'unique_members', (select count(distinct user_id) from public.check_ins where checked_in_at >= v_from and checked_in_at < v_to),
    'by_day', (select coalesce(jsonb_agg(jsonb_build_object('day', d, 'count', n) order by d), '[]'::jsonb) from (
      select (checked_in_at at time zone 'Asia/Kolkata')::date d, count(*) n from public.check_ins
      where checked_in_at >= v_from and checked_in_at < v_to group by 1) t),
    'by_hour', (select coalesce(jsonb_agg(jsonb_build_object('hour', h, 'count', n) order by h), '[]'::jsonb) from (
      select extract(hour from checked_in_at at time zone 'Asia/Kolkata')::int h, count(*) n from public.check_ins
      where checked_in_at >= v_from and checked_in_at < v_to group by 1) t),
    'by_method', (select coalesce(jsonb_object_agg(method, n), '{}'::jsonb) from (
      select method, count(*) n from public.check_ins where checked_in_at >= v_from and checked_in_at < v_to group by 1) t),
    'members', (select coalesce(jsonb_agg(jsonb_build_object('member_id', user_id, 'full_name', full_name, 'visits', n,
        'last_visit', last_at) order by n desc, full_name), '[]'::jsonb) from (
      select c.user_id, p.full_name, count(*) n, max(c.checked_in_at) last_at from public.check_ins c
      join public.profiles p on p.id = c.user_id
      where c.checked_in_at >= v_from and c.checked_in_at < v_to group by c.user_id, p.full_name) t)
  );
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_cancel_charge(p_charge_id uuid, p_reason text)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
begin
  if not private.is_owner() then raise exception 'Only the Owner can cancel dues.' using errcode = '42501'; end if;
  if coalesce(trim(p_reason), '') = '' then raise exception 'A cancellation reason is required.'; end if;
  if exists (select 1 from public.payment_allocations a join public.payments p on p.id = a.payment_id
             where a.charge_id = p_charge_id and p.voided_at is null) then
    raise exception 'This due has payments allocated. Void or refund the payment first.';
  end if;
  update public.charges set cancelled_at = now(), cancel_reason = trim(p_reason)
  where id = p_charge_id and cancelled_at is null;
  if not found then raise exception 'Due not found or already cancelled.'; end if;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_cancel_membership(p_membership_id uuid, p_reason text)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v public.memberships%rowtype;
begin
  if not private.is_owner() then raise exception 'Only the Owner can cancel memberships.' using errcode = '42501'; end if;
  if coalesce(trim(p_reason), '') = '' then raise exception 'A cancellation reason is required.'; end if;
  select * into v from public.memberships where id = p_membership_id for update;
  if not found or v.status <> 'active' then raise exception 'Only active memberships can be cancelled.'; end if;
  update public.memberships set status = 'cancelled' where id = p_membership_id;
  insert into public.membership_events (membership_id, event, reason, actor_id)
  values (p_membership_id, 'cancelled', trim(p_reason), auth.uid());
  perform private.notify(v.user_id, 'membership', 'Membership cancelled', trim(p_reason), '/m/membership');
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_create_charge(p_member_id uuid, p_kind text, p_description text, p_amount numeric, p_due_on date DEFAULT CURRENT_DATE, p_order_id uuid DEFAULT NULL::uuid, p_request_id uuid DEFAULT NULL::uuid)
 RETURNS uuid
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_id uuid; v_order public.orders%rowtype; v_existing public.charges%rowtype;
begin
  if not private.is_owner() then raise exception 'Only the Owner can create dues.' using errcode = '42501'; end if;
  if p_request_id is not null then
    select * into v_existing from public.charges where request_id = p_request_id;
    if found then
      if v_existing.member_id <> p_member_id then raise exception 'This request was already used for another member.'; end if;
      return v_existing.id;
    end if;
  end if;
  if not exists (select 1 from public.profiles where id = p_member_id and role = 'member') then
    raise exception 'Member not found.';
  end if;
  if p_order_id is not null then
    select * into v_order from public.orders where id = p_order_id;
    if not found or v_order.user_id <> p_member_id then raise exception 'Order does not belong to this member.'; end if;
    if v_order.status = 'cancelled' then raise exception 'Cancelled orders cannot be billed.'; end if;
    p_amount := v_order.total_inr; p_kind := 'shop';
  end if;
  if p_amount is null or p_amount <= 0 then raise exception 'Amount must be greater than zero.'; end if;
  insert into public.charges (member_id, kind, description, amount_inr, due_on, order_id, request_id)
  values (p_member_id, p_kind, trim(p_description), round(p_amount, 2), coalesce(p_due_on, current_date), p_order_id, p_request_id)
  returning id into v_id;
  perform private.notify(p_member_id, 'payment', 'New due added',
    trim(p_description) || ': â‚¹' || to_char(round(p_amount, 2), 'FM999999990.00'), '/m/payments');
  return v_id;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_dashboard_stats()
 RETURNS jsonb
 LANGUAGE plpgsql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  v_today timestamptz := date_trunc('day', now() at time zone 'Asia/Kolkata') at time zone 'Asia/Kolkata';
  v_month timestamptz := date_trunc('month', now() at time zone 'Asia/Kolkata') at time zone 'Asia/Kolkata';
  v_collected numeric; v_refunds numeric; v_expenses numeric;
begin
  if not private.is_owner() then raise exception 'Only the Owner can view gym statistics.' using errcode = '42501'; end if;
  select coalesce(sum(amount_inr), 0) into v_collected from public.payments where voided_at is null and paid_at >= v_month;
  select coalesce(sum(amount_inr), 0) into v_refunds from public.refunds where refunded_at >= v_month;
  select coalesce(sum(amount_inr), 0) into v_expenses from public.expenses where spent_on >= (v_month at time zone 'Asia/Kolkata')::date;
  return jsonb_build_object(
    'members', (select count(*) from public.profiles where role = 'member'),
    'trainers', (select count(*) from public.profiles where role = 'trainer'),
    'active_members', (select count(distinct user_id) from public.memberships
      where status = 'active' and starts_at <= now() and ends_at > now()),
    'expiring_7d', (select count(distinct m.user_id) from public.memberships m
      where m.status = 'active' and m.ends_at > now() and m.ends_at <= now() + interval '7 days'
        and not exists (select 1 from public.memberships n where n.user_id = m.user_id and n.status = 'active'
          and n.starts_at >= m.ends_at)),
    'expired_members', (select count(*) from public.profiles p where p.role = 'member'
      and exists (select 1 from public.memberships m where m.user_id = p.id)
      and not exists (select 1 from public.memberships m where m.user_id = p.id and m.status = 'active' and m.ends_at > now())),
    'checkins_today', (select count(*) from public.check_ins where checked_in_at >= v_today),
    'collected_month', v_collected,
    'refunds_month', v_refunds,
    'expenses_month', v_expenses,
    'net_month', v_collected - v_refunds - v_expenses,
    'outstanding_dues', (select coalesce(sum(outstanding_inr), 0) from public.charge_balances),
    'members_with_dues', (select count(distinct member_id) from public.charge_balances where outstanding_inr > 0),
    'open_orders', (select count(*) from public.orders where status in ('placed','confirmed','packed')),
    'shop_sales_month', (select coalesce(sum(total_inr), 0) from public.orders where status = 'delivered' and created_at >= v_month),
    'low_stock', (select count(*) from public.supplement_products where active and stock <= min_stock),
    'open_requests', (select count(*) from public.support_requests where status in ('open','in_progress')),
    'workouts_7d', (select count(*) from public.workouts where status = 'finished' and started_at >= now() - interval '7 days'),
    'members_trained_7d', (select count(distinct user_id) from public.workouts where status = 'finished' and started_at >= now() - interval '7 days'),
    'members_logged_meals_7d', (select count(distinct user_id) from public.meal_logs where log_date >= current_date - 6)
  );
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_dues_by_member()
 RETURNS TABLE(member_id uuid, full_name text, phone text, dues integer, outstanding_inr numeric, oldest_due date)
 LANGUAGE plpgsql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
begin
  if not private.is_owner() then raise exception 'Only the Owner can view dues.' using errcode = '42501'; end if;
  return query
    select c.member_id, p.full_name, p.phone, count(*)::integer, sum(c.outstanding_inr)::numeric, min(c.due_on)
    from public.charge_balances c join public.profiles p on p.id = c.member_id
    where c.outstanding_inr > 0
    group by c.member_id, p.full_name, p.phone
    order by sum(c.outstanding_inr) desc;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_duplicate_event(p_event_id uuid, p_code text, p_name text, p_event_date date)
 RETURNS uuid
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  src public.events;
  v_new uuid := gen_random_uuid();
  v_shift integer;
  d record;
  v_map jsonb := '{}';
  v_did uuid;
  g record;
  v_gmap jsonb := '{}';
  v_gid uuid;
begin
  if not private.is_owner() then raise exception 'Only the Owner can duplicate events.' using errcode = '42501'; end if;
  select * into src from public.events where id = p_event_id;
  if not found then raise exception 'Event not found.' using errcode = 'P0002'; end if;
  if p_event_date is null then raise exception 'Choose the new event date.'; end if;
  v_shift := p_event_date - src.event_date;

  insert into public.events (id, code, name, event_type, description, organiser, contact_name, contact_phone, contact_email,
    event_date, reporting_time, start_time, venue, start_location, finish_location, route_details, route_map_url,
    registration_opens_at, registration_closes_at, capacity, rules, terms, waiver, refund_policy, age_eligibility_date,
    gender_categories, approval_required, allow_family, allow_group, max_participants_per_registration, member_discount_pct,
    group_min_size, group_discount_pct, edit_cutoff_hours, seat_hold_hours, waitlist_offer_hours, logo_path, banner_path,
    duplicated_from)
  values (v_new, p_code, coalesce(nullif(trim(p_name), ''), src.name), src.event_type, src.description, src.organiser,
    src.contact_name, src.contact_phone, src.contact_email, p_event_date, src.reporting_time, src.start_time, src.venue,
    src.start_location, src.finish_location, src.route_details, src.route_map_url,
    src.registration_opens_at + make_interval(days => v_shift), src.registration_closes_at + make_interval(days => v_shift),
    src.capacity, src.rules, src.terms, src.waiver, src.refund_policy, src.age_eligibility_date + v_shift,
    src.gender_categories, src.approval_required, src.allow_family, src.allow_group, src.max_participants_per_registration,
    src.member_discount_pct, src.group_min_size, src.group_discount_pct, src.edit_cutoff_hours, src.seat_hold_hours,
    src.waitlist_offer_hours, src.logo_path, src.banner_path, src.id);

  for d in select * from public.event_distances where event_id = src.id order by sort_order, created_at loop
    insert into public.event_distances (event_id, name, distance_km, description, capacity, min_age, max_age,
      age_eligibility_date, gender_categories, registration_open, cutoff_minutes, route_details, required_documents,
      kit_notes, bib_prefix, bib_start, bib_end, sort_order, active)
    values (v_new, d.name, d.distance_km, d.description, d.capacity, d.min_age, d.max_age, d.age_eligibility_date + v_shift,
      d.gender_categories, d.registration_open, d.cutoff_minutes, d.route_details, d.required_documents, d.kit_notes,
      d.bib_prefix, d.bib_start, d.bib_end, d.sort_order, d.active)
    returning id into v_did;
    v_map := v_map || jsonb_build_object(d.id::text, v_did);
  end loop;

  for g in select * from public.event_age_groups where event_id = src.id order by sort_order, created_at loop
    insert into public.event_age_groups (event_id, name, min_age, max_age, distance_ids, gender_category, capacity,
      award_eligible, award_places, sort_order, active)
    values (v_new, g.name, g.min_age, g.max_age,
      coalesce((select array_agg((v_map->>x::text)::uuid) from unnest(g.distance_ids) x), '{}'),
      g.gender_category, g.capacity, g.award_eligible, g.award_places, g.sort_order, g.active)
    returning id into v_gid;
    v_gmap := v_gmap || jsonb_build_object(g.id::text, v_gid);
  end loop;

  insert into public.event_price_tiers (event_id, distance_id, age_group_id, label, fee_inr, starts_at, ends_at, active)
  select v_new, (v_map->>t.distance_id::text)::uuid, (v_gmap->>t.age_group_id::text)::uuid, t.label, t.fee_inr,
         t.starts_at + make_interval(days => v_shift), t.ends_at + make_interval(days => v_shift), t.active
  from public.event_price_tiers t where t.event_id = src.id;

  return v_new;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_expiry_report(p_from date, p_to date)
 RETURNS TABLE(membership_id uuid, member_id uuid, full_name text, phone text, plan_name text, ends_at timestamp with time zone, renewed boolean)
 LANGUAGE plpgsql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
begin
  if not private.is_owner() then raise exception 'Only the Owner can view reports.' using errcode = '42501'; end if;
  if p_to < p_from then raise exception 'End date must be on or after start date.'; end if;
  return query
    select m.id, m.user_id, p.full_name, p.phone, pl.name, m.ends_at,
      exists (select 1 from public.memberships n where n.user_id = m.user_id and n.id <> m.id
        and n.status = 'active' and n.starts_at >= m.ends_at - interval '30 days')
    from public.memberships m
    join public.profiles p on p.id = m.user_id
    left join public.membership_plans pl on pl.id = m.plan_id
    where m.status = 'active'
      and m.ends_at >= p_from::timestamp at time zone 'Asia/Kolkata'
      and m.ends_at < (p_to + 1)::timestamp at time zone 'Asia/Kolkata'
    order by m.ends_at;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_feature_event(p_event_id uuid, p_featured boolean)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare e public.events;
begin
  if not private.is_owner() then raise exception 'Only the Owner can choose the featured event.' using errcode = '42501'; end if;
  perform pg_advisory_xact_lock(hashtext('mpf.events.featured_on_home'));
  select * into e from public.events where id = p_event_id for update;
  if not found then raise exception 'Event not found.' using errcode = 'P0002'; end if;
  if coalesce(p_featured, false) then
    if e.status not in ('published', 'registration_open', 'registration_closed') then
      raise exception 'Only a published, upcoming event can be featured on the homepage.' using errcode = '22023';
    end if;
    update public.events set featured_on_home = false where featured_on_home and id <> p_event_id;
    update public.events set featured_on_home = true where id = p_event_id and not featured_on_home;
  else
    update public.events set featured_on_home = false where id = p_event_id and featured_on_home;
  end if;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_finance_report(p_from date, p_to date)
 RETURNS jsonb
 LANGUAGE plpgsql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  v_from timestamptz := p_from::timestamp at time zone 'Asia/Kolkata';
  v_to timestamptz := (p_to + 1)::timestamp at time zone 'Asia/Kolkata';
  v_collected numeric; v_refunds numeric; v_expenses numeric;
begin
  if not private.is_owner() then raise exception 'Only the Owner can view finance reports.' using errcode = '42501'; end if;
  if p_to < p_from then raise exception 'End date must be on or after start date.'; end if;
  select coalesce(sum(amount_inr), 0) into v_collected from public.payments where voided_at is null and paid_at >= v_from and paid_at < v_to;
  select coalesce(sum(amount_inr), 0) into v_refunds from public.refunds where refunded_at >= v_from and refunded_at < v_to;
  select coalesce(sum(amount_inr), 0) into v_expenses from public.expenses where spent_on between p_from and p_to;
  return jsonb_build_object(
    'collected', v_collected,
    'refunds', v_refunds,
    'net_collected', v_collected - v_refunds,
    'expenses', v_expenses,
    'profit_loss', v_collected - v_refunds - v_expenses,
    'outstanding_dues_now', (select coalesce(sum(outstanding_inr), 0) from public.charge_balances),
    'by_method', (select coalesce(jsonb_object_agg(method, total), '{}'::jsonb) from (
      select method, sum(amount_inr) total from public.payments
      where voided_at is null and paid_at >= v_from and paid_at < v_to group by method) t),
    'allocated_by_kind', (select coalesce(jsonb_object_agg(kind, total), '{}'::jsonb) from (
      select c.kind, sum(a.amount_inr) total from public.payment_allocations a
      join public.payments p on p.id = a.payment_id join public.charges c on c.id = a.charge_id
      where p.voided_at is null and p.paid_at >= v_from and p.paid_at < v_to group by c.kind) t),
    'unallocated', v_collected - (select coalesce(sum(a.amount_inr), 0) from public.payment_allocations a
      join public.payments p on p.id = a.payment_id
      where p.voided_at is null and p.paid_at >= v_from and p.paid_at < v_to),
    'expenses_by_category', (select coalesce(jsonb_object_agg(category, total), '{}'::jsonb) from (
      select category, sum(amount_inr) total from public.expenses where spent_on between p_from and p_to group by category) t),
    'shop_delivered_sales', (select coalesce(sum(total_inr), 0) from public.orders
      where status = 'delivered' and created_at >= v_from and created_at < v_to),
    'new_memberships', (select count(*) from public.memberships where created_at >= v_from and created_at < v_to),
    'checkins', (select count(*) from public.check_ins where checked_in_at >= v_from and checked_in_at < v_to),
    'workouts_finished', (select count(*) from public.workouts where status = 'finished' and started_at >= v_from and started_at < v_to)
  );
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_freeze_membership(p_membership_id uuid, p_days integer, p_reason text)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v public.memberships%rowtype;
begin
  if not private.is_owner() then raise exception 'Only the Owner can freeze memberships.' using errcode = '42501'; end if;
  if p_days not between 1 and 180 then raise exception 'Freeze must be between 1 and 180 days.'; end if;
  select * into v from public.memberships where id = p_membership_id for update;
  if not found or v.status <> 'active' or v.ends_at <= now() then raise exception 'Only current active memberships can be frozen.'; end if;
  if exists (select 1 from public.memberships m where m.user_id = v.user_id and m.status = 'active' and m.id <> v.id
             and m.starts_at < v.ends_at + make_interval(days => p_days) and m.ends_at > v.ends_at) then
    raise exception 'Extending this period would overlap a later membership.';
  end if;
  update public.memberships set ends_at = ends_at + make_interval(days => p_days) where id = p_membership_id;
  insert into public.membership_events (membership_id, event, days, reason, actor_id)
  values (p_membership_id, 'frozen', p_days, coalesce(trim(p_reason), ''), auth.uid());
  perform private.notify(v.user_id, 'membership', 'Membership frozen',
    'Your membership was frozen for ' || p_days || ' days; expiry moved accordingly.', '/m/membership');
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_inventory_report(p_from date, p_to date)
 RETURNS TABLE(product_id uuid, name text, brand text, category text, stock integer, min_stock integer, active boolean, units_sold integer, sales_inr numeric, low_stock boolean)
 LANGUAGE plpgsql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
begin
  if not private.is_owner() then raise exception 'Only the Owner can view reports.' using errcode = '42501'; end if;
  if p_to < p_from then raise exception 'End date must be on or after start date.'; end if;
  return query
    select s.id, s.name, s.brand, s.category, s.stock, s.min_stock, s.active,
      coalesce(sold.units, 0)::integer, coalesce(sold.amount, 0)::numeric, s.active and s.stock <= s.min_stock
    from public.supplement_products s
    left join lateral (select sum(i.qty) units, sum(i.qty * i.unit_price_inr) amount
      from public.order_items i join public.orders o on o.id = i.order_id
      where i.product_id = s.id and o.status = 'delivered'
        and o.created_at >= p_from::timestamp at time zone 'Asia/Kolkata'
        and o.created_at < (p_to + 1)::timestamp at time zone 'Asia/Kolkata') sold on true
    order by s.name;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_members_report()
 RETURNS jsonb
 LANGUAGE plpgsql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
begin
  if not private.is_owner() then raise exception 'Only the Owner can view reports.' using errcode = '42501'; end if;
  return jsonb_build_object(
    'total', (select count(*) from public.profiles where role = 'member' and email <> ''),
    'by_status', (select coalesce(jsonb_object_agg(s, n), '{}'::jsonb) from (
      select coalesce(mp.status, 'active') s, count(*) n from public.profiles p
      left join public.member_profiles mp on mp.member_id = p.id
      where p.role = 'member' and p.email <> '' group by 1) t),
    'joined_by_month', (select coalesce(jsonb_agg(jsonb_build_object('month', m, 'count', n) order by m), '[]'::jsonb) from (
      select to_char(coalesce(mp.joined_on, (p.created_at at time zone 'Asia/Kolkata')::date), 'YYYY-MM') m, count(*) n
      from public.profiles p left join public.member_profiles mp on mp.member_id = p.id
      where p.role = 'member' and p.email <> ''
        and coalesce(mp.joined_on, (p.created_at at time zone 'Asia/Kolkata')::date) >= (now() at time zone 'Asia/Kolkata')::date - 365
      group by 1) t)
  );
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_record_payment(p_request_id uuid, p_member_id uuid, p_amount numeric, p_method text, p_paid_at timestamp with time zone DEFAULT now(), p_reference text DEFAULT ''::text, p_notes text DEFAULT ''::text, p_allocations jsonb DEFAULT '[]'::jsonb)
 RETURNS uuid
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  v_existing public.payments%rowtype;
  v_id uuid;
  v_alloc jsonb;
  v_charge public.charges%rowtype;
  v_amount numeric;
  v_total_alloc numeric := 0;
  v_outstanding numeric;
begin
  if not private.is_owner() then raise exception 'Only the Owner can record payments.' using errcode = '42501'; end if;
  select * into v_existing from public.payments where request_id = p_request_id;
  if found then
    if v_existing.member_id <> p_member_id then raise exception 'This request was already used for another member.'; end if;
    return v_existing.id;
  end if;
  if not exists (select 1 from public.profiles where id = p_member_id and role = 'member') then
    raise exception 'Member not found.';
  end if;
  if p_amount is null or p_amount <= 0 then raise exception 'Amount must be greater than zero.'; end if;
  if p_method not in ('cash','upi','bank_transfer','card_pos','other') then raise exception 'Unsupported payment method.'; end if;
  if p_paid_at > now() + interval '5 minutes' then raise exception 'Payment date cannot be in the future.'; end if;

  insert into public.payments (receipt_no, member_id, amount_inr, method, paid_at, reference, notes, request_id, recorded_by)
  values ('MPF-' || to_char(now() at time zone 'Asia/Kolkata', 'YYYY') || '-' ||
            lpad(nextval('public.receipt_number_seq')::text, 6, '0'),
          p_member_id, round(p_amount, 2), p_method, coalesce(p_paid_at, now()),
          coalesce(trim(p_reference), ''), coalesce(trim(p_notes), ''), p_request_id, auth.uid())
  returning id into v_id;

  for v_alloc in select * from jsonb_array_elements(coalesce(p_allocations, '[]'::jsonb)) loop
    select * into v_charge from public.charges where id = (v_alloc->>'charge_id')::uuid for update;
    if not found or v_charge.member_id <> p_member_id or v_charge.cancelled_at is not null then
      raise exception 'A selected due is not valid for this member.';
    end if;
    v_amount := round((v_alloc->>'amount')::numeric, 2);
    if v_amount is null or v_amount <= 0 then continue; end if;
    v_outstanding := private.charge_outstanding(v_charge.id);
    if v_amount > v_outstanding then
      raise exception 'Allocation for "%" exceeds its outstanding amount (â‚¹%).', v_charge.description, v_outstanding;
    end if;
    v_total_alloc := v_total_alloc + v_amount;
    insert into public.payment_allocations (payment_id, charge_id, amount_inr) values (v_id, v_charge.id, v_amount);
    perform private.sync_order_payment_status(v_charge.order_id);
  end loop;
  if v_total_alloc > round(p_amount, 2) then raise exception 'Allocations exceed the payment amount.'; end if;

  perform private.notify(p_member_id, 'payment', 'Payment received',
    'â‚¹' || to_char(round(p_amount, 2), 'FM999999990.00') || ' received. Receipt available in Payments.', '/m/payments/' || v_id);
  return v_id;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_record_refund(p_payment_id uuid, p_amount numeric, p_method text, p_reason text, p_request_id uuid DEFAULT NULL::uuid)
 RETURNS uuid
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_payment public.payments%rowtype; v_refunded numeric; v_id uuid; v_existing public.refunds%rowtype;
begin
  if not private.is_owner() then raise exception 'Only the Owner can record refunds.' using errcode = '42501'; end if;
  if p_request_id is not null then
    select * into v_existing from public.refunds where request_id = p_request_id;
    if found then
      if v_existing.payment_id <> p_payment_id then raise exception 'This request was already used for another payment.'; end if;
      return v_existing.id;
    end if;
  end if;
  if p_method not in ('cash','upi','bank_transfer','card_pos','other') then raise exception 'Unsupported refund method.'; end if;
  if coalesce(char_length(trim(p_reason)), 0) < 3 then raise exception 'Enter a refund reason (at least 3 characters).'; end if;
  select * into v_payment from public.payments where id = p_payment_id for update;
  if not found or v_payment.voided_at is not null then raise exception 'Payment not found or voided.'; end if;
  select coalesce(sum(amount_inr), 0) into v_refunded from public.refunds where payment_id = p_payment_id;
  if p_amount is null or p_amount <= 0 then raise exception 'Refund amount must be greater than zero.'; end if;
  if round(p_amount, 2) > v_payment.amount_inr - v_refunded then
    raise exception 'Refund exceeds the refundable amount (â‚¹%).', v_payment.amount_inr - v_refunded;
  end if;
  insert into public.refunds (payment_id, amount_inr, method, reason, recorded_by, request_id)
  values (p_payment_id, round(p_amount, 2), p_method, trim(p_reason), auth.uid(), p_request_id) returning id into v_id;
  perform private.notify(v_payment.member_id, 'payment', 'Refund recorded',
    'â‚¹' || to_char(round(p_amount, 2), 'FM999999990.00') || ' refunded against receipt ' || v_payment.receipt_no, '/m/payments/' || p_payment_id);
  return v_id;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_send_due_reminders()
 RETURNS integer
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_count integer;
begin
  if not private.is_owner() then raise exception 'Only the Owner can send reminders.' using errcode = '42501'; end if;
  with dues as (
    select member_id, sum(outstanding_inr) total from public.charge_balances
    where outstanding_inr > 0 and cancelled_at is null group by member_id
  ), sent as (
    insert into public.notifications (user_id, kind, title, body, link)
    select d.member_id, 'payment', 'Payment reminder',
      'You have outstanding dues of â‚¹' || to_char(d.total, 'FM999999990.00') || '. Please pay at the front desk.', '/m/payments'
    from dues d returning 1)
  select count(*) into v_count from sent;
  return v_count;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_send_expiry_reminders(p_days integer DEFAULT 7)
 RETURNS integer
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_count integer;
begin
  if not private.is_owner() then raise exception 'Only the Owner can send reminders.' using errcode = '42501'; end if;
  if p_days not between 1 and 60 then raise exception 'Choose between 1 and 60 days.'; end if;
  with expiring as (
    select distinct on (m.user_id) m.user_id, m.ends_at
    from public.memberships m
    where m.status = 'active' and m.ends_at > now() and m.ends_at <= now() + make_interval(days => p_days)
      and not exists (select 1 from public.memberships later where later.user_id = m.user_id
        and later.status = 'active' and later.starts_at >= m.ends_at)
    order by m.user_id, m.ends_at desc
  ), sent as (
    insert into public.notifications (user_id, kind, title, body, link)
    select e.user_id, 'membership', 'Membership expiring soon',
      'Your MP FITNESS membership ends on ' || to_char(e.ends_at at time zone 'Asia/Kolkata', 'DD Mon YYYY') ||
      '. Visit the front desk or contact us to renew.', '/m/membership'
    from expiring e returning 1)
  select count(*) into v_count from sent;
  return v_count;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_set_category_opt_out(p_category text, p_allowed boolean)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
begin
  if not private.is_owner() then raise exception 'Only the Owner can change notification categories.' using errcode = '42501'; end if;
  update public.notification_categories set member_can_opt_out = coalesce(p_allowed, true), updated_at = now()
  where id = p_category and not essential;
  if not found then raise exception 'Essential or unknown categories cannot be changed.' using errcode = '22023'; end if;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_set_order_status(p_order_id uuid, p_status text)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  v_order public.orders%rowtype;
  r record;
  v_stock integer;
begin
  if not private.is_owner() then raise exception 'Only the Owner can update orders.' using errcode = '42501'; end if;
  if p_status not in ('confirmed','packed','delivered','cancelled') then raise exception 'Unsupported order status.'; end if;
  select * into v_order from public.orders where id = p_order_id for update;
  if not found then raise exception 'Order not found.'; end if;
  if v_order.status in ('delivered','cancelled') then
    raise exception 'This order is already %.', v_order.status;
  end if;
  if p_status = 'delivered' then
    for r in select oi.product_id, oi.qty, oi.product_name from public.order_items oi
             where oi.order_id = p_order_id and oi.product_id is not null loop
      select stock into v_stock from public.supplement_products where id = r.product_id for update;
      if v_stock < r.qty then raise exception 'Not enough stock for % (available %).', r.product_name, v_stock; end if;
      update public.supplement_products set stock = v_stock - r.qty where id = r.product_id;
      insert into public.inventory_movements (product_id, quantity_change, reason, stock_after, order_id, actor_id)
      values (r.product_id, -r.qty, 'sale', v_stock - r.qty, p_order_id, auth.uid());
    end loop;
  end if;
  update public.orders set status = p_status where id = p_order_id;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_set_role(p_user_id uuid, p_role text)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
begin
  raise exception 'A reason is now required to change a role. Update the app or website and try again.' using errcode = '22023';
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_set_role(p_user_id uuid, p_role text, p_reason text)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_old text; v_reason text := trim(coalesce(p_reason, ''));
begin
  if not private.is_owner() then raise exception 'Only the Owner can change roles.' using errcode = '42501'; end if;
  if p_role not in ('member','trainer','admin') then raise exception 'Choose Member, Trainer or Owner.'; end if;
  if p_user_id = auth.uid() then raise exception 'You cannot change your own role.'; end if;
  if char_length(v_reason) < 3 or char_length(v_reason) > 300 then
    raise exception 'Give a reason for the role change (3 to 300 characters).' using errcode = '22023';
  end if;
  select role into v_old from public.profiles where id = p_user_id for update;
  if not found then raise exception 'Account not found.'; end if;
  if v_old = p_role then return; end if;
  if exists (select 1 from auth.users u where u.id = p_user_id and u.email like 'deleted+%@invalid.mpfitness') then
    raise exception 'Deleted accounts cannot be changed.';
  end if;
  perform set_config('mpf.role_change_reason', v_reason, true);
  update public.profiles set role = p_role where id = p_user_id;
  perform set_config('mpf.role_change_reason', '', true);
  update public.trainer_member_assignments set active = false, ended_at = now()
  where active and ((v_old = 'trainer' and trainer_id = p_user_id) or (v_old = 'member' and member_id = p_user_id));
  if p_role = 'trainer' then
    insert into public.trainer_profiles (trainer_id) values (p_user_id) on conflict (trainer_id) do nothing;
  end if;
  perform private.notify(p_user_id, 'general', 'Your role was changed',
    'Your account is now: ' || case p_role when 'admin' then 'Owner' when 'trainer' then 'Trainer' else 'Member' end || '.', '/');
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_trainer_report()
 RETURNS TABLE(trainer_id uuid, full_name text, email text, status text, members integer, needs_attention integer, workouts_28d integer)
 LANGUAGE plpgsql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
begin
  if not private.is_owner() then
    raise exception 'Only the Owner can view reports.' using errcode = '42501';
  end if;

  return query
    select
      t.id as trainer_id,
      t.full_name,
      t.email,
      coalesce(tp.status, 'active') as status,
      coalesce(m.cnt, 0)::integer as members,
      coalesce(att.cnt, 0)::integer as needs_attention,
      coalesce(w.cnt, 0)::integer as workouts_28d
    from public.profiles t
    left join public.trainer_profiles tp on tp.trainer_id = t.id
    left join lateral (
      select count(*)::integer as cnt
      from public.trainer_member_assignments a
      where a.trainer_id = t.id and a.active
    ) m on true
    left join lateral (
      select count(*)::integer as cnt
      from public.trainer_member_assignments a
      join public.profiles mp on mp.id = a.member_id and mp.role = 'member' and mp.email <> ''
      left join lateral (
        select max(mship.ends_at) as ends_at
        from public.memberships mship
        where mship.user_id = a.member_id and mship.status = 'active' and mship.starts_at <= now() and mship.ends_at > now()
      ) cur on true
      left join lateral (
        select max(c.checked_in_at) as last_at
        from public.check_ins c
        where c.user_id = a.member_id
      ) ci on true
      where a.trainer_id = t.id and a.active
        and (
          cur.ends_at is null
          or cur.ends_at <= now() + interval '7 days'
          or ci.last_at is null
          or ci.last_at < now() - interval '7 days'
        )
    ) att on true
    left join lateral (
      select count(*)::integer as cnt
      from public.trainer_member_assignments a
      join public.workouts x on x.user_id = a.member_id and x.status = 'finished' and x.started_at >= now() - interval '28 days'
      where a.trainer_id = t.id and a.active
    ) w on true
    where t.role = 'trainer' and t.email <> ''
    order by t.full_name;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_update_profile(p_user_id uuid, p_full_name text, p_phone text DEFAULT NULL::text)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
begin
  if not private.is_owner() then raise exception 'Only the Owner can edit other accounts.' using errcode = '42501'; end if;
  if char_length(coalesce(trim(p_full_name), '')) not between 1 and 120 then raise exception 'Name is required (maximum 120 characters).'; end if;
  if char_length(coalesce(trim(p_phone), '')) > 40 then raise exception 'Phone number is too long.'; end if;
  update public.profiles set full_name = trim(p_full_name), phone = nullif(trim(coalesce(p_phone, '')), '')
  where id = p_user_id and email <> '';
  if not found then raise exception 'Account not found.'; end if;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.owner_void_payment(p_payment_id uuid, p_reason text)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare r record;
begin
  if not private.is_owner() then raise exception 'Only the Owner can void payments.' using errcode = '42501'; end if;
  if coalesce(trim(p_reason), '') = '' then raise exception 'A reason is required to void a payment.'; end if;
  if exists (select 1 from public.refunds where payment_id = p_payment_id) then
    raise exception 'Payments with refunds cannot be voided.';
  end if;
  update public.payments set voided_at = now(), void_reason = trim(p_reason), voided_by = auth.uid()
  where id = p_payment_id and voided_at is null;
  if not found then raise exception 'Payment not found or already voided.'; end if;
  for r in select c.order_id from public.payment_allocations a join public.charges c on c.id = a.charge_id
           where a.payment_id = p_payment_id and c.order_id is not null loop
    perform private.sync_order_payment_status(r.order_id);
  end loop;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.personal_records()
 RETURNS TABLE(exercise_id uuid, exercise_name text, muscle_group text, best_weight numeric, best_reps integer, best_e1rm numeric, achieved_at timestamp with time zone)
 LANGUAGE sql
 STABLE
 SET search_path TO 'public'
AS $function$
  select distinct on (s.exercise_id)
    s.exercise_id, e.name, e.muscle_group,
    s.weight_kg, s.reps,
    round(s.weight_kg * (1 + s.reps / 30.0), 1),
    w.started_at
  from workout_sets s
  join workouts w on w.id = s.workout_id
  join exercises e on e.id = s.exercise_id
  where w.user_id = (select auth.uid()) and w.status = 'finished' and s.weight_kg > 0 and s.reps > 0
  order by s.exercise_id, s.weight_kg desc, s.reps desc, w.started_at asc;
$function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.place_shop_order()
 RETURNS uuid
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  v_uid uuid := auth.uid();
  v_total integer := 0;
  v_order uuid;
  r record;
begin
  if v_uid is null then raise exception 'Sign in is required.' using errcode = '42501'; end if;
  if not exists (select 1 from public.cart_items where user_id = v_uid) then
    raise exception 'Your cart is empty.';
  end if;
  for r in
    select c.qty, p.name, p.price_inr, p.stock, p.active
    from public.cart_items c join public.supplement_products p on p.id = c.product_id
    where c.user_id = v_uid for update of p
  loop
    if not r.active then raise exception '% is no longer available.', r.name; end if;
    if r.stock < r.qty then raise exception 'Only % of % left in stock.', r.stock, r.name; end if;
    v_total := v_total + r.qty * r.price_inr;
  end loop;
  insert into public.orders (user_id, total_inr, status, payment_status)
  values (v_uid, v_total, 'placed', 'unpaid') returning id into v_order;
  insert into public.order_items (order_id, product_id, product_name, qty, unit_price_inr)
  select v_order, c.product_id, p.name, c.qty, p.price_inr
  from public.cart_items c join public.supplement_products p on p.id = c.product_id
  where c.user_id = v_uid;
  delete from public.cart_items where user_id = v_uid;
  return v_order;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.send_targeted_announcement(p_client_key uuid, p_title text, p_body text, p_kind text, p_filter jsonb, p_expected_count integer, p_expires_at timestamp with time zone DEFAULT NULL::timestamp with time zone)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_id uuid; v_n integer; v_delivered integer; v_suppressed integer;
begin
  if p_client_key is null then raise exception 'A client key is required.' using errcode = '22023'; end if;
  select a.id, a.recipient_count into v_id, v_n from public.announcements a
  where a.created_by = auth.uid() and a.client_key = p_client_key;
  if v_id is not null then
    select count(*) filter (where status = 'delivered'), count(*) filter (where status = 'suppressed')
      into v_delivered, v_suppressed from public.notification_deliveries where announcement_id = v_id;
    return jsonb_build_object('id', v_id, 'recipients', v_n, 'delivered', v_delivered, 'suppressed', v_suppressed, 'repeat', true);
  end if;

  create temporary table if not exists pg_temp.mpf_recipients (user_id uuid primary key) on commit drop;
  truncate pg_temp.mpf_recipients;
  insert into pg_temp.mpf_recipients select a.user_id from public.announcement_audience(p_filter) a;
  select count(*) into v_n from pg_temp.mpf_recipients;
  if v_n = 0 then raise exception 'No one matches this group.' using errcode = '22023'; end if;
  if v_n is distinct from p_expected_count then
    raise exception 'The group changed from % to % people. Preview it again before sending.', p_expected_count, v_n
      using errcode = '40001';
  end if;

  -- The existing title/body/kind CHECK constraints still apply.
  insert into public.announcements (title, body, audience, kind, created_by, expires_at, target, recipient_count, client_key)
  values (trim(p_title), trim(p_body), 'selected', coalesce(p_kind, 'general'), auth.uid(), p_expires_at,
          coalesce(p_filter, '{}'::jsonb), v_n, p_client_key)
  returning id into v_id;
  insert into public.announcement_recipients (announcement_id, user_id)
  select v_id, r.user_id from pg_temp.mpf_recipients r;
  -- The notifications trigger applies each recipient's preference and logs the delivery.
  insert into public.notifications (user_id, kind, title, body, link, category, announcement_id)
  select r.user_id, 'announcement', trim(p_title), left(trim(p_body), 280), '/announcements',
         private.announcement_category(coalesce(p_kind, 'general')), v_id
  from pg_temp.mpf_recipients r;

  select count(*) filter (where status = 'delivered'), count(*) filter (where status = 'suppressed')
    into v_delivered, v_suppressed from public.notification_deliveries where announcement_id = v_id;
  return jsonb_build_object('id', v_id, 'recipients', v_n, 'delivered', v_delivered, 'suppressed', v_suppressed, 'repeat', false);
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.set_notification_preference(p_category text, p_channel text, p_enabled boolean)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare c public.notification_categories;
begin
  if auth.uid() is null then raise exception 'Sign in to change notification settings.' using errcode = '42501'; end if;
  select * into c from public.notification_categories where id = p_category;
  if not found then raise exception 'Unknown notification category.' using errcode = '22023'; end if;
  if c.essential or not c.member_can_opt_out then
    raise exception '% notifications are essential and cannot be turned off.', c.label using errcode = '42501';
  end if;
  if p_channel not in ('in_app', 'push', 'email') or not (p_channel = any (c.channels)) then
    raise exception 'This channel is not available for % notifications.', c.label using errcode = '22023';
  end if;
  insert into public.notification_preferences (user_id, category, channel, enabled, updated_at)
  values (auth.uid(), p_category, p_channel, coalesce(p_enabled, true), now())
  on conflict (user_id, category, channel) do update set enabled = excluded.enabled, updated_at = now();
end $function$;

-- previous grants: {postgres=X/postgres,anon=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.site_event(p_code text)
 RETURNS jsonb
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
  select private.site_event_json(e) || jsonb_build_object(
      'rules', e.rules, 'terms', e.terms, 'refund_policy', e.refund_policy,
      'age_groups', coalesce((select jsonb_agg(jsonb_build_object('name', g.name, 'min_age', g.min_age, 'max_age', g.max_age,
                                                                  'gender_category', g.gender_category) order by g.sort_order, g.min_age)
                              from public.event_age_groups g where g.event_id = e.id and g.active), '[]'::jsonb))
  from public.events e
  where upper(e.code) = upper(trim(coalesce(p_code, '')))
    and e.status in ('published', 'registration_open', 'registration_closed', 'completed');
$function$;

-- previous grants: {postgres=X/postgres,anon=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.site_events(p_include_past boolean DEFAULT false)
 RETURNS jsonb
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
  select coalesce(jsonb_agg(private.site_event_json(e) order by e.event_date, e.code), '[]'::jsonb)
  from public.events e
  where e.status in ('published', 'registration_open', 'registration_closed', 'completed')
    and (p_include_past or e.event_date >= (now() at time zone 'Asia/Kolkata')::date)
    and e.event_date >= (now() at time zone 'Asia/Kolkata')::date - 400;
$function$;

-- previous grants: {postgres=X/postgres,anon=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.site_membership_plans()
 RETURNS jsonb
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
  select coalesce(jsonb_agg(jsonb_build_object('name', p.name, 'description', p.description, 'price_inr', p.price_inr,
                                               'duration_days', p.duration_days, 'features', to_jsonb(p.features))
                            order by p.price_inr, p.duration_days), '[]'::jsonb)
  from public.membership_plans p
  where p.active and p.public_listing;
$function$;

-- previous grants: {postgres=X/postgres,anon=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.site_products(p_category text DEFAULT NULL::text)
 RETURNS jsonb
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
  select coalesce(jsonb_agg(jsonb_build_object('name', p.name, 'brand', p.brand, 'category', p.category,
                                               'description', p.description, 'price_inr', p.price_inr, 'mrp_inr', p.mrp_inr,
                                               'image_url', p.image_url, 'flavor', p.flavor, 'in_stock', p.stock > 0)
                            order by p.category, p.name), '[]'::jsonb)
  from public.supplement_products p
  where p.active and p.public_listing and (p_category is null or p.category = p_category);
$function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.staff_check_in(p_user_id uuid)
 RETURNS TABLE(status text, full_name text, plan_name text, ends_at timestamp with time zone, checked_in_at timestamp with time zone)
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  v_name text;
  v_plan text;
  v_ends timestamptz;
  v_at timestamptz;
begin
  if not (private.is_owner() or private.is_assigned_trainer(p_user_id)) then
    return query select 'forbidden'::text, null::text, null::text, null::timestamptz, null::timestamptz;
    return;
  end if;

  select p.full_name into v_name from public.profiles p where p.id = p_user_id;
  if v_name is null then
    return query select 'unknown_member'::text, null::text, null::text, null::timestamptz, null::timestamptz;
    return;
  end if;

  select mp.name, m.ends_at into v_plan, v_ends
  from public.memberships m
  join public.membership_plans mp on mp.id = m.plan_id
  where m.user_id = p_user_id and m.status = 'active'
    and m.starts_at <= now() and m.ends_at > now()
  order by m.ends_at desc limit 1;
  if v_plan is null then
    return query select 'no_membership'::text, v_name, null::text, null::timestamptz, null::timestamptz;
    return;
  end if;

  select c.checked_in_at into v_at
  from public.check_ins c
  where c.user_id = p_user_id and c.checked_in_at >= now() - interval '2 minutes'
  order by c.checked_in_at desc limit 1;
  if v_at is not null then
    return query select 'duplicate'::text, v_name, v_plan, v_ends, v_at;
    return;
  end if;

  insert into public.check_ins (user_id, method)
  values (p_user_id, 'manual')
  returning public.check_ins.checked_in_at into v_at;
  return query select 'ok'::text, v_name, v_plan, v_ends, v_at;
end;
$function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.staff_member_summaries(p_trainer_id uuid DEFAULT NULL::uuid)
 RETURNS TABLE(member_id uuid, full_name text, email text, phone text, member_status text, membership_ends_at timestamp with time zone, membership_current boolean, renewed boolean, last_check_in timestamp with time zone, checked_in_today boolean, workouts_28d integer, needs_attention boolean, attention_reason text, trainer_id uuid, trainer_name text)
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
  with me as (
    select (select auth.uid()) uid, private.is_owner() is_owner, private.is_trainer() is_trainer,
      date_trunc('day', now() at time zone 'Asia/Kolkata') at time zone 'Asia/Kolkata' today
  ),
  base as (
    select p.id, p.full_name, p.email, p.phone, coalesce(mp.status, 'active') member_status,
      (select a.trainer_id from public.trainer_member_assignments a
        where a.member_id = p.id and a.active order by a.assigned_at desc limit 1) trainer_id
    from public.profiles p
    left join public.member_profiles mp on mp.member_id = p.id
    cross join me
    where p.role = 'member' and p.email <> ''
      and ((me.is_owner and (p_trainer_id is null or exists (select 1 from public.trainer_member_assignments a
              where a.member_id = p.id and a.active and a.trainer_id = p_trainer_id)))
        or (not me.is_owner and me.is_trainer and exists (select 1 from public.trainer_member_assignments a
              where a.member_id = p.id and a.active and a.trainer_id = me.uid)))
  )
  select b.id, b.full_name, b.email, b.phone, b.member_status,
    cur.ends_at, cur.ends_at is not null, coalesce(nxt.renewed, false),
    ci.last_at, coalesce(ci.last_at >= me.today, false), coalesce(w.n, 0),
    r.reason is not null, r.reason, b.trainer_id, tp.full_name
  from base b
  cross join me
  left join lateral (select max(m.ends_at) ends_at from public.memberships m
    where m.user_id = b.id and m.status = 'active' and m.starts_at <= now() and m.ends_at > now()) cur on true
  left join lateral (select exists (select 1 from public.memberships n where n.user_id = b.id and n.status = 'active'
    and cur.ends_at is not null and n.starts_at >= cur.ends_at) renewed) nxt on true
  left join lateral (select max(c.checked_in_at) last_at from public.check_ins c where c.user_id = b.id) ci on true
  left join lateral (select count(*)::integer n from public.workouts x
    where x.user_id = b.id and x.status = 'finished' and x.started_at >= now() - interval '28 days') w on true
  left join lateral (select case
      when cur.ends_at is null then 'No current membership'
      when cur.ends_at <= now() + interval '7 days' and not coalesce(nxt.renewed, false) then 'Membership expires within 7 days'
      when ci.last_at is null then 'Has not checked in yet'
      when ci.last_at < now() - interval '7 days' then 'No visit in 7+ days'
    end reason) r on true
  left join public.profiles tp on tp.id = b.trainer_id
  order by b.full_name;
$function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.staff_qr_check_in(p_token uuid)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  t public.checkin_qr_tokens%rowtype;
  v_name text; v_plan text; v_ends timestamptz; v_at timestamptz;
begin
  select * into t from public.checkin_qr_tokens where token = p_token for update;
  if not found then raise exception 'This QR code is not valid.'; end if;
  if not (private.is_owner() or private.is_assigned_trainer(t.member_id)) then
    raise exception 'Only the Owner or the member''s assigned trainer can scan this code.' using errcode = '42501';
  end if;
  if t.used_at is not null then raise exception 'This QR code was already used. Ask the member to refresh it.'; end if;
  if t.expires_at < now() then raise exception 'This QR code has expired. Ask the member to refresh it.'; end if;
  select p.full_name into v_name from public.profiles p where p.id = t.member_id;
  select mp.name, m.ends_at into v_plan, v_ends from public.memberships m
    join public.membership_plans mp on mp.id = m.plan_id
    where m.user_id = t.member_id and m.status = 'active' and m.starts_at <= now() and m.ends_at > now()
    order by m.ends_at desc limit 1;
  if v_plan is null then raise exception '% does not have an active membership.', coalesce(v_name, 'This member'); end if;
  update public.checkin_qr_tokens set used_at = now() where token = p_token;
  select c.checked_in_at into v_at from public.check_ins c
    where c.user_id = t.member_id and c.checked_in_at >= now() - interval '2 minutes'
    order by c.checked_in_at desc limit 1;
  if v_at is not null then
    return jsonb_build_object('status', 'duplicate', 'full_name', v_name, 'plan_name', v_plan, 'ends_at', v_ends, 'checked_in_at', v_at);
  end if;
  insert into public.check_ins (user_id, method, request_id) values (t.member_id, 'qr', p_token)
  returning checked_in_at into v_at;
  return jsonb_build_object('status', 'ok', 'full_name', v_name, 'plan_name', v_plan, 'ends_at', v_ends, 'checked_in_at', v_at);
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.trainer_member_report(p_from date, p_to date, p_trainer_id uuid DEFAULT NULL::uuid)
 RETURNS TABLE(member_id uuid, full_name text, email text, member_status text, trainer_id uuid, trainer_name text, workout_program text, planned_workouts integer, completed_workouts integer, workout_adherence_pct integer, sets_done integer, training_volume_kg numeric, last_workout_at timestamp with time zone, meal_plan text, plan_days integer, days_logged integer, nutrition_adherence_pct integer, avg_daily_kcal integer, avg_daily_protein_g integer, check_ins integer, last_check_in timestamp with time zone, measurements integer, weight_start_kg numeric, weight_latest_kg numeric, weight_change_kg numeric, body_fat_start_pct numeric, body_fat_latest_pct numeric, waist_change_cm numeric, active_days integer, avg_steps integer, avg_sleep_minutes integer)
 LANGUAGE plpgsql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  v_owner boolean := private.is_owner();
  v_trainer boolean := private.is_trainer();
  v_from timestamptz; v_to timestamptz;
begin
  if not (v_owner or v_trainer) then
    raise exception 'Only the Owner or an active Trainer can view member reports.' using errcode = '42501';
  end if;
  if p_from is null or p_to is null or p_from > p_to then
    raise exception 'Choose a valid date range.' using errcode = '22023';
  end if;
  if p_to - p_from > 366 then
    raise exception 'Choose a range of up to one year.' using errcode = '22023';
  end if;
  if not v_owner and p_trainer_id is not null and p_trainer_id <> auth.uid() then
    raise exception 'Trainers can only see their own members.' using errcode = '42501';
  end if;
  v_from := p_from::timestamp at time zone 'Asia/Kolkata';
  v_to := (p_to + 1)::timestamp at time zone 'Asia/Kolkata';

  -- Each figure is a per-member lookup on that table's (member, date) index,
  -- so the plan stays fast even when table statistics are missing or stale
  -- (measured on staging: 13 s with set-based joins and no statistics).
  return query
  with scope as materialized (
    select p.id, p.full_name, p.email, coalesce(mp.status, 'active') member_status, a.trainer_id
    from public.profiles p
    left join public.member_profiles mp on mp.member_id = p.id
    left join lateral (select x.trainer_id from public.trainer_member_assignments x
      where x.member_id = p.id and x.active order by x.assigned_at desc limit 1) a on true
    where p.role = 'member'
      and (
        (v_owner and (p_trainer_id is null or a.trainer_id = p_trainer_id))
        or (not v_owner and v_trainer and exists (select 1 from public.trainer_member_assignments x
              where x.member_id = p.id and x.active and x.trainer_id = auth.uid()))
      )
  )
  select s.id, s.full_name, s.email, s.member_status, s.trainer_id, tp.full_name,
    wp.name, coalesce(pl.n, 0), coalesce(dn.n, 0),
    case when coalesce(pl.n, 0) = 0 then null else least(100, round(100.0 * coalesce(dn.n, 0) / pl.n))::int end,
    coalesce(vo.sets, 0), coalesce(vo.kg, 0), dn.last_at,
    mpn.name, coalesce(pd.n, 0), coalesce(ml.days, 0),
    case when coalesce(pd.n, 0) = 0 then null else least(100, round(100.0 * coalesce(ml.days, 0) / pd.n))::int end,
    ml.kcal, ml.protein,
    coalesce(vi.n, 0), vi.last_at,
    coalesce(me.n, 0), me.w0, me.w1, (me.w1 - me.w0)::numeric(6,1), me.f0, me.f1, (me.wa1 - me.wa0)::numeric(6,1),
    coalesce(ad.days, 0), da.steps, da.sleep
  from scope s
  left join public.profiles tp on tp.id = s.trainer_id
  -- current program and meal plan names
  left join lateral (select w.name from public.workout_assignments x join public.workout_programs w on w.id = x.program_id
    where x.member_id = s.id and x.status in ('active','paused') order by x.start_date desc limit 1) wp on true
  left join lateral (select m.name from public.meal_plan_assignments x join public.meal_plans m on m.id = x.plan_id
    where x.member_id = s.id and x.status in ('active','paused') order by x.start_date desc limit 1) mpn on true
  -- planned workout days: program days with exercises, placed on the calendar
  -- from each assignment's start, inside the range and the assignment's life
  left join lateral (
    select count(*)::int n
    from public.workout_assignments wa
    join public.workout_program_days d on d.program_id = wa.program_id
    where wa.member_id = s.id
      and exists (select 1 from public.workout_program_exercises e where e.day_id = d.id)
      and wa.start_date + ((d.week_number - 1) * 7 + (d.day_number - 1))
          between greatest(p_from, wa.start_date)
              and least(p_to, case when wa.status in ('completed','cancelled') then wa.updated_at::date else p_to end)
  ) pl on true
  left join lateral (select count(*)::int n, max(w.started_at) last_at from public.workouts w
    where w.user_id = s.id and w.status = 'finished' and w.started_at >= v_from and w.started_at < v_to) dn on true
  left join lateral (select count(*)::int sets, coalesce(sum(coalesce(ws.weight_kg, 0) * coalesce(ws.reps, 0)), 0)::numeric(12,1) kg
    from public.workouts w join public.workout_sets ws on ws.workout_id = w.id
    where w.user_id = s.id and w.started_at >= v_from and w.started_at < v_to and ws.done) vo on true
  left join lateral (select sum(greatest(0, least(p_to, case when m.status in ('completed','cancelled') then m.updated_at::date else p_to end)
      - greatest(p_from, m.start_date) + 1))::int n
    from public.meal_plan_assignments m where m.member_id = s.id) pd on true
  left join lateral (select count(distinct l.log_date)::int days,
      (sum(coalesce(l.calories, 0)) / nullif(count(distinct l.log_date), 0))::int kcal,
      (sum(coalesce(l.protein_g, 0)) / nullif(count(distinct l.log_date), 0))::int protein
    from public.meal_logs l where l.user_id = s.id and l.log_date between p_from and p_to) ml on true
  left join lateral (select count(*)::int n, max(c.checked_in_at) last_at from public.check_ins c
    where c.user_id = s.id and c.checked_in_at >= v_from and c.checked_in_at < v_to) vi on true
  left join lateral (select count(*)::int n,
      (array_agg(b.weight_kg order by b.measured_on) filter (where b.weight_kg is not null))[1] w0,
      (array_agg(b.weight_kg order by b.measured_on desc) filter (where b.weight_kg is not null))[1] w1,
      (array_agg(b.body_fat_pct order by b.measured_on) filter (where b.body_fat_pct is not null))[1] f0,
      (array_agg(b.body_fat_pct order by b.measured_on desc) filter (where b.body_fat_pct is not null))[1] f1,
      (array_agg(b.waist_cm order by b.measured_on) filter (where b.waist_cm is not null))[1] wa0,
      (array_agg(b.waist_cm order by b.measured_on desc) filter (where b.waist_cm is not null))[1] wa1
    from public.body_measurements b where b.member_id = s.id and b.measured_on between p_from and p_to) me on true
  left join lateral (select avg(x.steps)::int steps, avg(x.sleep_minutes)::int sleep from public.daily_activity x
    where x.member_id = s.id and x.activity_date between p_from and p_to) da on true
  left join lateral (select count(*)::int days from (
      select (w.started_at at time zone 'Asia/Kolkata')::date d from public.workouts w where w.user_id = s.id and w.started_at >= v_from and w.started_at < v_to
      union select l.log_date from public.meal_logs l where l.user_id = s.id and l.log_date between p_from and p_to
      union select (c.checked_in_at at time zone 'Asia/Kolkata')::date from public.check_ins c where c.user_id = s.id and c.checked_in_at >= v_from and c.checked_in_at < v_to
      union select x.activity_date from public.daily_activity x where x.member_id = s.id and x.activity_date between p_from and p_to and coalesce(x.steps, 0) > 0
    ) u) ad on true
  order by s.full_name nulls last, s.id;
end $function$;

-- previous grants: {postgres=X/postgres,authenticated=X/postgres,service_role=X/postgres}
CREATE OR REPLACE FUNCTION public.upcoming_classes()
 RETURNS TABLE(id uuid, slug text, title text, description text, coach text, starts_at timestamp with time zone, duration_min integer, capacity integer, seats_left bigint, booked boolean)
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
  select c.id, c.slug, c.title, c.description, c.coach, c.starts_at, c.duration_min, c.capacity,
    greatest(c.capacity - (select count(*) from class_bookings b where b.class_id = c.id and b.status = 'booked'), 0)::bigint as seats_left,
    exists(select 1 from class_bookings b where b.class_id = c.id and b.user_id = auth.uid() and b.status = 'booked') as booked
  from gym_classes c
  where c.starts_at >= now()
  order by c.starts_at asc
  limit 20;
$function$;

