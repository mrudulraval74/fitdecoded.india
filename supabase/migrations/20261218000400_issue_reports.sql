-- User-submitted app issues. Reports contain reproduction details and basic device/app context only.
create table if not exists public.issue_reports (
  id                bigint generated always as identity primary key,
  device_id         uuid not null,
  category          text not null check (category in ('bug', 'data', 'ui', 'performance', 'other')),
  page              text not null,
  title             text not null check (char_length(title) between 5 and 160),
  description       text not null check (char_length(description) between 15 and 5000),
  expected_behavior text,
  reproduction_steps text,
  app_version       text,
  version_code      int,
  device_model      text,
  android_sdk       int,
  locale            text,
  status            text not null default 'open' check (status in ('open', 'in_progress', 'resolved', 'closed')),
  owner_note        text,
  created_at        timestamptz not null default now(),
  updated_at        timestamptz not null default now()
);

create index if not exists issue_reports_created_idx on public.issue_reports(created_at desc);
create index if not exists issue_reports_device_created_idx on public.issue_reports(device_id, created_at desc);
create index if not exists issue_reports_status_created_idx on public.issue_reports(status, created_at desc);

alter table public.issue_reports enable row level security;
drop policy if exists issue_reports_admin_read on public.issue_reports;
create policy issue_reports_admin_read on public.issue_reports for select to authenticated using (public.is_admin());
drop policy if exists issue_reports_admin_update on public.issue_reports;
create policy issue_reports_admin_update on public.issue_reports for update to authenticated using (public.is_admin()) with check (public.is_admin());
revoke all on public.issue_reports from anon;
revoke all on public.issue_reports from authenticated;
grant select, update on public.issue_reports to authenticated;
grant insert, select on public.issue_reports to service_role;
grant usage, select on sequence public.issue_reports_id_seq to service_role;

-- Per-network anti-spam counter. Only a salted hash is stored, and old counters are pruned after seven days.
create table if not exists public.issue_report_rate_limits (
  day           date not null,
  ip_hash       text not null check (ip_hash ~ '^[a-f0-9]{32}$'),
  reports       int not null default 0,
  updated_at    timestamptz not null default now(),
  primary key (day, ip_hash)
);
alter table public.issue_report_rate_limits enable row level security;
revoke all on public.issue_report_rate_limits from anon, authenticated;
grant select, insert, update, delete on public.issue_report_rate_limits to service_role;

create or replace function public.claim_issue_report(p_ip_hash text)
returns boolean language plpgsql security definer set search_path = public as $$
declare n int;
begin
  if p_ip_hash is null or p_ip_hash !~ '^[a-f0-9]{32}$' then return true; end if;
  insert into public.issue_report_rate_limits(day, ip_hash, reports)
  values (current_date, p_ip_hash, 1)
  on conflict (day, ip_hash) do update
    set reports = least(public.issue_report_rate_limits.reports + 1, 31), updated_at = now()
  returning reports into n;
  delete from public.issue_report_rate_limits where day < current_date - 7;
  return n <= 30;
end $$;
revoke all on function public.claim_issue_report(text) from public, anon, authenticated;
grant execute on function public.claim_issue_report(text) to service_role;
