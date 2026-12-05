-- FitDecoded: Supabase setup for accounts + encrypted cloud sync.
-- Run once in Supabase Dashboard › SQL Editor › New query › paste › Run. Safe to re-run.
--
-- What the app stores: ONE encrypted file per user at backups/<user id>/fitdecoded.fdbackup.
-- It is AES-256-GCM encrypted on the phone with the user's sync passphrase, so the server never sees health data.

-- 1) Private storage bucket (50 MB max per file).
insert into storage.buckets (id, name, public, file_size_limit)
values ('backups', 'backups', false, 52428800)
on conflict (id) do update set public = false, file_size_limit = excluded.file_size_limit;

-- 2) Row-level security: each signed-in user can only touch files in their own folder.
drop policy if exists "fd backups: owner select" on storage.objects;
drop policy if exists "fd backups: owner insert" on storage.objects;
drop policy if exists "fd backups: owner update" on storage.objects;
drop policy if exists "fd backups: owner delete" on storage.objects;

create policy "fd backups: owner select" on storage.objects for select to authenticated
  using (bucket_id = 'backups' and (storage.foldername(name))[1] = (select auth.uid())::text);
create policy "fd backups: owner insert" on storage.objects for insert to authenticated
  with check (bucket_id = 'backups' and (storage.foldername(name))[1] = (select auth.uid())::text);
create policy "fd backups: owner update" on storage.objects for update to authenticated
  using (bucket_id = 'backups' and (storage.foldername(name))[1] = (select auth.uid())::text);
create policy "fd backups: owner delete" on storage.objects for delete to authenticated
  using (bucket_id = 'backups' and (storage.foldername(name))[1] = (select auth.uid())::text);

-- 3) Self-service account deletion (Google Play requires in-app account deletion).
--    The app deletes the user's cloud file through the Storage API first, then calls this.
create or replace function public.delete_user()
returns void
language plpgsql
security definer
set search_path = ''
as $$
begin
  if auth.uid() is null then
    raise exception 'not signed in';
  end if;
  delete from auth.users where id = auth.uid();
end;
$$;

revoke all on function public.delete_user() from public, anon;
grant execute on function public.delete_user() to authenticated;
