-- Puts back public.check_request(), dropped by 20261216120000_drop_leftover_functions.sql.
-- The database's API (PostgREST) is set to run it before every request (db-pre-request), so without it every
-- REST call fails with "function public.check_request() does not exist". That broke the app-sync server
-- function: the app never received the owner console settings (test payments stayed off, plans didn't load).
-- Definition copied unchanged from supabase/rollback/20261216_restore_leftover_functions.sql.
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

grant execute on function public.check_request() to anon, authenticated, service_role;
