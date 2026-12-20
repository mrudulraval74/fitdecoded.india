-- Closes ways the app could lose money.

-- 1. Gym commissions only for purchases that are real: confirmed with Google (verified), entered by the owner
--    (manual), or test purchases (kept apart as test and never paid out). Without this, anyone could post a made-up
--    Play purchase from an install linked to a gym and create a commission the owner would pay in real money.
--    A purchase that Google confirms later (verified turns true) gets its commission then.
create or replace function public.payment_commission() returns trigger language plpgsql security definer set search_path = public as $$
declare
  p public.commission_plans%rowtype;
  g public.gyms%rowtype;
  d public.devices%rowtype;
  base numeric; amt numeric; prior int;
begin
  -- Refunds / cancellations void an unpaid commission.
  if tg_op = 'UPDATE' and new.status <> 'paid' then
    update public.commissions set status = 'void' where payment_id = new.id and status in ('pending','approved');
    return new;
  end if;
  if new.status <> 'paid' or new.gym_id is null then return new; end if;
  if not (coalesce(new.verified, false) or new.is_test or new.provider = 'manual') then return new; end if;
  if exists (select 1 from public.commissions where payment_id = new.id) then return new; end if;
  select * into g from public.gyms where id = new.gym_id;
  if g.commission_plan_id is null then return new; end if;
  select * into p from public.commission_plans where id = g.commission_plan_id and active;
  if not found then return new; end if;

  if p.applies_to = 'first_payment' then
    select count(*) into prior from public.payments
      where device_id = new.device_id and status = 'paid' and id <> new.id and paid_at <= new.paid_at;
    if prior > 0 then return new; end if;
  elsif p.applies_to = 'first_months' then
    select * into d from public.devices where id = new.device_id;
    if d.referred_at is null or new.paid_at > d.referred_at + make_interval(months => coalesce(p.months, 12)) then return new; end if;
  end if;

  base := case when p.on_net then new.amount_inr - new.store_fee_inr else new.amount_inr end;
  amt := case when p.kind = 'percent' then round(base * p.value / 100.0, 2) else p.value end;
  if amt <= 0 then return new; end if;
  insert into public.commissions(payment_id, gym_id, plan_id, amount_inr, is_test)
    values (new.id, new.gym_id, p.id, amt, new.is_test);
  return new;
end $$;
drop trigger if exists payments_commission on public.payments;
create trigger payments_commission after insert or update of status, verified on public.payments
  for each row execute function public.payment_commission();

-- Any unpaid commission already made from an unconfirmed purchase is voided.
update public.commissions c set status = 'void'
from public.payments p
where p.id = c.payment_id and c.status in ('pending','approved')
  and not (coalesce(p.verified, false) or p.is_test or p.provider = 'manual');

-- 2. Free trials remember the network address hash (salted, never the address), to cap scripted trials.
alter table public.free_trials add column if not exists ip_hash text;
create index if not exists free_trials_ip_idx on public.free_trials(ip_hash, started_at);

-- 3. Cloud backups: each account may store only its one sync file, so the bucket can't be used as free file
--    hosting. (The bucket's own 50 MB limit per file still applies.)
drop policy if exists "fd backups: owner insert" on storage.objects;
create policy "fd backups: owner insert" on storage.objects for insert to authenticated
  with check (bucket_id = 'backups' and name = (select auth.uid())::text || '/fitdecoded.fdbackup');
drop policy if exists "fd backups: owner update" on storage.objects;
create policy "fd backups: owner update" on storage.objects for update to authenticated
  using (bucket_id = 'backups' and (storage.foldername(name))[1] = (select auth.uid())::text)
  with check (bucket_id = 'backups' and name = (select auth.uid())::text || '/fitdecoded.fdbackup');
