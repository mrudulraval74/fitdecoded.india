-- Deleting an account must also remove the email the server copied onto the user's installs.
-- app-sync's "hello" stores the signed-in user's email on public.devices so the owner console can show it. When the
-- user deleted their account (public.delete_user() removes the auth.users row), devices.user_id was set to null by
-- its foreign key but devices.email stayed, although the deletion page promises the email is deleted.
-- This trigger clears both before the account row goes. Purchase and consent records stay, unlinked, as the
-- deletion page says.

create or replace function public.forget_account_on_installs() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  update public.devices set email = null, user_id = null where user_id = old.id;
  return old;
end $$;

revoke all on function public.forget_account_on_installs() from public, anon, authenticated;

drop trigger if exists forget_account_on_installs on auth.users;
create trigger forget_account_on_installs before delete on auth.users
  for each row execute function public.forget_account_on_installs();

-- Accounts deleted before this migration: their installs lost user_id but kept the email.
update public.devices d set email = null
 where d.user_id is null and d.email is not null
   and not exists (select 1 from auth.users u where lower(u.email) = lower(d.email));
