-- Consent ledger: which policy and permission each install (and signed-in account) agreed to or withdrew, and when.
-- Only the consent itself is stored here. Health and fitness data never leave the phone (except the user's own
-- end-to-end encrypted sync file, which the server can't read).
--
-- Rows are written only by the app-sync edge function (service role) and are append-only: a withdrawal is a new row
-- with granted = false, so the history shows what was in force at any time. Admins can read, not change, them.
create table if not exists public.user_consents (
  id              bigint generated always as identity primary key,
  device_id       uuid references public.devices(id) on delete set null,
  user_id         uuid references auth.users(id) on delete set null,
  consent_type    text not null check (consent_type in ('privacy_policy', 'health_data', 'ai_cloud', 'barcode_lookup')),
  granted         boolean not null,
  policy_version  text not null,                 -- e.g. 2026-12-15, the privacy policy version shown
  app_version     text,
  locale          text,
  client_time     timestamptz,                    -- when the user tapped it on the phone (may differ from created_at if sent later)
  created_at      timestamptz not null default now()
);
create index if not exists user_consents_device_idx on public.user_consents(device_id, consent_type, created_at desc);
create index if not exists user_consents_user_idx on public.user_consents(user_id, consent_type, created_at desc);

alter table public.user_consents enable row level security;
drop policy if exists user_consents_admin_read on public.user_consents;
create policy user_consents_admin_read on public.user_consents for select to authenticated using (public.is_admin());

revoke all on public.user_consents from anon, authenticated;
grant select on public.user_consents to authenticated;
grant select, insert on public.user_consents to service_role;
grant usage, select on all sequences in schema public to service_role;

-- Latest state of each consent per install, for the console.
create or replace view public.user_consents_current with (security_invoker = true) as
  select distinct on (device_id, consent_type)
         device_id, user_id, consent_type, granted, policy_version, client_time, created_at
    from public.user_consents
   order by device_id, consent_type, created_at desc;
grant select on public.user_consents_current to authenticated;

-- Streak rewards are removed: the app no longer offers free Pro days for streaks, and app-sync no longer accepts
-- "reward_claim". Pro days already granted stay on devices.granted_pro_until; reward_claims is kept as the record
-- of those grants.
delete from public.app_config where key in ('rewards.enabled', 'rewards.pro_days', 'rewards.max_days_per_year');
