-- Keep the app's report form and database validation aligned so short, clear reports can be sent.
alter table public.issue_reports drop constraint if exists issue_reports_title_check;
alter table public.issue_reports drop constraint if exists issue_reports_description_check;
alter table public.issue_reports
  add constraint issue_reports_title_check check (char_length(title) between 3 and 160),
  add constraint issue_reports_description_check check (char_length(description) between 5 and 5000);
