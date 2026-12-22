-- Data retention (Google Play User Data policy: the privacy policy must state how long data is kept, and the
-- server must actually do it). Periods match docs/PRIVACY_POLICY.md section 9:
--   * network-address hashes (AI abuse guard, free-trial guard): cleared after 7 days
--   * server request logs: 30 days
--   * shared AI answer cache: 30 days (same as ai.cache_ttl_hours = 720)
--   * AI usage records: 13 months (monthly AI cost accounting and fair-use limits)
--   * crash reports, app-issue reports and AI-answer reports: 12 months
--   * optional usage analytics: 12 months (already pruned by record_feature_usage)

create or replace function public.purge_expired_data()
returns void
language plpgsql
security definer
set search_path = public
as $$
begin
  update public.ai_usage    set ip_hash = null where ip_hash is not null and created_at < now() - interval '7 days';
  update public.free_trials set ip_hash = null where ip_hash is not null and started_at < now() - interval '7 days';
  delete from public.issue_report_rate_limits where day < current_date - 7;
  delete from public.api_request_logs where created_at < now() - interval '30 days';
  delete from public.ai_cache        where created_at < now() - interval '30 days';
  delete from public.ai_usage        where created_at < now() - interval '13 months';
  delete from public.crash_reports   where created_at < now() - interval '12 months';
  delete from public.issue_reports   where created_at < now() - interval '12 months';
  delete from public.ai_reports      where created_at < now() - interval '12 months';
  delete from public.feature_usage   where day < current_date - 365;
end $$;
revoke all on function public.purge_expired_data() from public, anon, authenticated;
grant execute on function public.purge_expired_data() to service_role;

-- Run it every night at 03:15 UTC with pg_cron (on Supabase: Database › Extensions › pg_cron). Where pg_cron
-- isn't available (local test database) this is skipped with a notice; enable pg_cron and run this migration again.
do $$
begin
  begin
    create extension if not exists pg_cron with schema pg_catalog;
  exception when others then
    raise notice 'pg_cron not available, nightly purge not scheduled: %', sqlerrm;
    return;
  end;
  perform cron.unschedule(jobid) from cron.job where jobname = 'fitdecoded_purge_expired_data';
  perform cron.schedule('fitdecoded_purge_expired_data', '15 3 * * *', 'select public.purge_expired_data()');
exception when others then
  raise notice 'nightly purge not scheduled: %', sqlerrm;
end $$;
