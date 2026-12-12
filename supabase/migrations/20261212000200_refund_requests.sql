-- Refund requests sent from the app ("Request a refund"), approved or declined in the owner console.
create table if not exists public.refund_requests (
  id          bigint generated always as identity primary key,
  device_id   uuid not null references public.devices(id) on delete cascade,
  payment_id  uuid references public.payments(id) on delete set null,
  reason      text,
  status      text not null default 'pending' check (status in ('pending','refunded','declined')),
  owner_note  text,                    -- shown to the user in the app when declined
  created_at  timestamptz not null default now(),
  decided_at  timestamptz
);
create index if not exists refund_requests_status_idx on public.refund_requests(status, created_at desc);
create index if not exists refund_requests_device_idx on public.refund_requests(device_id, created_at desc);

alter table public.refund_requests enable row level security;
drop policy if exists refund_requests_admin_all on public.refund_requests;
create policy refund_requests_admin_all on public.refund_requests for all to authenticated using (public.is_admin()) with check (public.is_admin());

grant select, insert, update, delete on public.refund_requests to authenticated, service_role;
grant usage, select on all sequences in schema public to authenticated, service_role;
