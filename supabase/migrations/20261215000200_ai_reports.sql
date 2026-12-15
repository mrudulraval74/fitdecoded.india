-- Reports of AI answers that users flagged in the app (Google Play AI-generated content policy: users must be able to
-- report offensive or harmful AI output in the app). The user sees and chooses to send the AI text with the report.
create table if not exists public.ai_reports (
  id          bigint generated always as identity primary key,
  device_id   uuid references public.devices(id) on delete set null,
  feature     text not null check (feature in ('coach', 'recipes', 'body_photo', 'workout_plan', 'food_photo', 'other')),
  reason      text not null check (reason in ('offensive', 'unsafe', 'wrong', 'other')),
  note        text,
  ai_text     text,
  app_version text,
  status      text not null default 'open' check (status in ('open', 'reviewed')),
  created_at  timestamptz not null default now()
);
create index if not exists ai_reports_created_idx on public.ai_reports(created_at desc);

alter table public.ai_reports enable row level security;
drop policy if exists ai_reports_admin_all on public.ai_reports;
create policy ai_reports_admin_all on public.ai_reports for all to authenticated using (public.is_admin()) with check (public.is_admin());
grant select, update, delete on public.ai_reports to authenticated;
grant select, insert, update, delete on public.ai_reports to service_role;
grant usage, select on all sequences in schema public to service_role;
