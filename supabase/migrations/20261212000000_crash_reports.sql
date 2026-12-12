-- Crash reports the user chose to send from the app (stack trace + app version + phone model; no health data).
create table if not exists public.crash_reports (
  id            bigint generated always as identity primary key,
  device_id     uuid references public.devices(id) on delete set null,
  app_version   text,
  version_code  int,
  device_model  text,
  android_sdk   int,
  report        text not null,
  created_at    timestamptz not null default now()
);
create index if not exists crash_reports_created_idx on public.crash_reports(created_at desc);

alter table public.crash_reports enable row level security;
drop policy if exists crash_reports_admin_all on public.crash_reports;
create policy crash_reports_admin_all on public.crash_reports for all to authenticated using (public.is_admin()) with check (public.is_admin());

grant select, insert, update, delete on public.crash_reports to authenticated, service_role;
grant usage, select on all sequences in schema public to authenticated, service_role;
