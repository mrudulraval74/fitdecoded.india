-- Security hardening from Supabase's security advisor.

-- 1. Gym portal: tied to one existing account, not to "any confirmed email". Email confirmation is off, so every
--    sign-up counts as confirmed: whoever signed up first with a gym's portal email could see that gym's members
--    and earnings. Now, saving a portal email links it to the account that already uses that email (refused if
--    none does yet), and only that account opens the portal.
alter table public.gyms add column if not exists portal_user_id uuid references auth.users(id) on delete set null;

create or replace function public.gym_portal_link() returns trigger language plpgsql security definer set search_path = public as $$
begin
  if new.portal_email is null or btrim(new.portal_email) = '' then
    new.portal_email := null; new.portal_user_id := null; return new;
  end if;
  new.portal_email := lower(btrim(new.portal_email));
  if tg_op = 'UPDATE' and new.portal_email is not distinct from old.portal_email and old.portal_user_id is not null then
    return new;
  end if;
  select id into new.portal_user_id from auth.users where lower(email) = new.portal_email limit 1;
  if new.portal_user_id is null then
    raise exception 'No FitDecoded account uses % yet. Ask the gym owner to create one first (in the app or on this website), then save again.', new.portal_email;
  end if;
  return new;
end $$;
drop trigger if exists gyms_portal_link on public.gyms;
create trigger gyms_portal_link before insert or update of portal_email on public.gyms
  for each row execute function public.gym_portal_link();

-- gym_portal(): same as before, but finds the gym by the linked account.
do $$
declare def text;
begin
  select pg_get_functiondef('public.gym_portal()'::regprocedure) into def;
  def := replace(def,
    $a$select lower(email) into em from auth.users where id = auth.uid() and email_confirmed_at is not null;
  if em is null then return null; end if;
  select * into g from public.gyms where lower(portal_email) = em and active limit 1;$a$,
    $b$select * into g from public.gyms where portal_user_id = auth.uid() and active limit 1;$b$);
  if position('portal_user_id = auth.uid()' in def) = 0 then
    raise exception 'gym_portal() body changed; update this migration';
  end if;
  execute def;
end $$;
revoke execute on function public.gym_portal() from anon;

-- 2. Trigger functions can't be called directly, but they don't need to be callable through the API at all.
revoke execute on function public.payment_commission() from public, anon, authenticated;
revoke execute on function public.payment_before() from public, anon, authenticated;
revoke execute on function public.gym_portal_link() from public, anon, authenticated;

-- 3. Fixed search_path, so the function can't be pointed at look-alike tables.
alter function public.config_touch() set search_path = public;
