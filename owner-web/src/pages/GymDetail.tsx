import { useState } from "react";
import { fetchAll, must, supabase } from "../supabase";
import { BarChart } from "../Chart";
import { Badge, date, inr, Page, Stat, Status, useLoad } from "../ui";
import { PayDialog, type Row } from "./Payouts";

type Gym = { id: string; name: string; referral_code: string; city: string | null; contact_name: string | null; phone: string | null; email: string | null;
  upi_id: string | null; active: boolean; portal_email?: string | null };
type Member = { id: string; email: string | null; is_pro: boolean; plan: string | null; referred_at: string | null; last_seen: string; paid_inr: number; device_model: string | null };
type Com = { id: string; amount_inr: number; status: string; is_test: boolean; created_at: string };
type Pay = { amount_inr: number; paid_at: string; is_test: boolean; status: string };
type Payout = { id: string; amount_inr: number; method: string | null; reference: string | null; paid_on: string; notes: string | null };

const monthName = (key: string) => new Date(key + "-01T00:00:00").toLocaleDateString("en-IN", { month: "short", year: "numeric" });

/** Everything about one gym on one page: members, money per month, payouts. */
export default function GymDetail({ id }: { id: string }) {
  const [pay, setPay] = useState<{ row: Row; month: string } | null>(null);
  const { data, error, loading, reload } = useLoad(async () => {
    const [g, m, c, p, o] = await Promise.all([
      supabase.from("gyms").select("*").eq("id", id).single(),
      fetchAll<Member>((a, b) => supabase.from("device_overview").select("id,email,is_pro,plan,referred_at,last_seen,paid_inr,device_model").eq("gym_id", id).order("referred_at", { ascending: false }).order("id").range(a, b)),
      fetchAll<Com>((a, b) => supabase.from("commissions").select("id,amount_inr,status,is_test,created_at").eq("gym_id", id).neq("status", "void").eq("is_test", false).order("id").range(a, b)),
      fetchAll<Pay>((a, b) => supabase.from("payments").select("amount_inr,paid_at,is_test,status").eq("gym_id", id).eq("status", "paid").eq("is_test", false).order("id").range(a, b)),
      supabase.from("payouts").select("id,amount_inr,method,reference,paid_on,notes").eq("gym_id", id).order("paid_on", { ascending: false }).limit(200),
    ]);
    return { gym: must(g) as Gym, members: m, coms: c, pays: p, payouts: must(o) as Payout[] };
  }, [id]);

  if (!data) return <Page title="Gym"><Status error={error} loading={loading} /></Page>;
  const { gym, members, coms, pays, payouts } = data;
  const months = [...Array(12)].map((_, i) => { const d = new Date(); d.setDate(1); d.setMonth(d.getMonth() - i); return d.toISOString().slice(0, 7); });
  const monthly = months.map((m) => {
    const mc = coms.filter((c) => c.created_at.startsWith(m)), unpaid = mc.filter((c) => c.status === "pending" || c.status === "approved");
    return {
      month: m, members: members.filter((x) => x.referred_at?.startsWith(m)).length,
      payments: pays.filter((p) => p.paid_at.startsWith(m)).length, revenue: pays.filter((p) => p.paid_at.startsWith(m)).reduce((a, p) => a + Number(p.amount_inr), 0),
      earned: mc.reduce((a, c) => a + Number(c.amount_inr), 0), unpaid: unpaid.reduce((a, c) => a + Number(c.amount_inr), 0), unpaidIds: unpaid.map((c) => c.id),
      paid: mc.filter((c) => c.status === "paid").reduce((a, c) => a + Number(c.amount_inr), 0),
    };
  });
  const pro = members.filter((m) => m.is_pro).length;
  const due = coms.filter((c) => c.status === "pending" || c.status === "approved").reduce((a, c) => a + Number(c.amount_inr), 0);
  const paidOut = payouts.reduce((a, p) => a + Number(p.amount_inr), 0);

  return (
    <Page title={gym.name} sub={<>Code <code>{gym.referral_code}</code>{gym.city && <> · {gym.city}</>}{gym.contact_name && <> · {gym.contact_name}</>}{gym.phone && <> · {gym.phone}</>}{gym.upi_id && <> · UPI {gym.upi_id}</>}</>}
      actions={<>{!gym.active && <Badge tone="warn">inactive</Badge>}<a className="btn-link" href="#/gyms" style={{ background: "var(--surface-2)", color: "var(--text)", border: "1px solid var(--line)" }}>← All gyms</a></>}>
      <div className="stats">
        <Stat icon="users" label="Members" value={members.length} sub={`${monthly[0].members} joined this month`} />
        <Stat icon="star" iconTone="warn" label="Pro now" value={pro} sub={`${members.length ? Math.round((pro / members.length) * 100) : 0}% of members`} />
        <Stat icon="income" iconTone="good" label="Revenue from members" value={inr(pays.reduce((a, p) => a + Number(p.amount_inr), 0))} sub={`${pays.length} payments`} />
        <Stat icon="wallet" iconTone={due > 0 ? "warn" : "good"} label="Commission due" value={inr(due, 2)} sub={`${inr(paidOut, 2)} paid out so far`} />
      </div>
      <BarChart title="Commission earned per month" data={[...monthly].reverse().map((m) => ({ day: m.month + "-01", earned: m.earned }))}
        series={[{ key: "earned", label: "Commission", color: "var(--series-1)" }]} format={(n) => inr(n)} height={180} />

      <section className="stack">
        <h2>Month by month</h2>
        <div className="table-wrap"><table>
          <thead><tr><th>Month</th><th className="num">New members</th><th className="num">Payments</th><th className="num">Revenue</th><th className="num">Commission</th><th>Status</th><th className="num">To pay</th><th></th></tr></thead>
          <tbody>{monthly.filter((m, i) => i === 0 || m.members || m.payments || m.earned).map((m) => (
            <tr key={m.month}>
              <td><b>{monthName(m.month)}</b></td><td className="num">{m.members}</td><td className="num">{m.payments}</td><td className="num">{inr(m.revenue)}</td>
              <td className="num">{inr(m.earned, 2)}</td>
              <td>{m.earned === 0 ? <Badge>—</Badge> : m.unpaid === 0 ? <Badge tone="good">✓ paid</Badge> : m.paid > 0 ? <Badge tone="info">part paid</Badge> : <Badge tone="warn">due</Badge>}</td>
              <td className="num"><b>{inr(m.unpaid, 2)}</b></td>
              <td>{m.unpaid > 0 && <button className="small" onClick={() => setPay({ month: m.month, row: { gym: { id: gym.id, name: gym.name, upi_id: gym.upi_id, active: gym.active }, payments: m.payments, revenue: m.revenue, earned: m.earned, unpaid: m.unpaid, unpaidIds: m.unpaidIds, paid: m.paid, members: m.members } })}>Pay {inr(m.unpaid, Number.isInteger(m.unpaid) ? 0 : 2)}</button>}</td>
            </tr>
          ))}</tbody>
        </table></div>
      </section>

      <div className="grid2">
        <section className="stack">
          <h2>Members ({members.length})</h2>
          <div className="table-wrap" style={{ maxHeight: 420 }}><table>
            <thead><tr><th>Member</th><th>Joined</th><th>Status</th><th className="num">Paid</th></tr></thead>
            <tbody>{members.map((m) => (
              <tr key={m.id}><td>{m.email ?? <span className="muted">Anonymous · {m.id.slice(0, 8)}</span>}</td><td>{date(m.referred_at)}</td>
                <td>{m.is_pro ? <Badge tone="good">Pro{m.plan ? " · " + m.plan.replace("_", " ") : ""}</Badge> : <Badge>Free</Badge>}</td><td className="num">{inr(m.paid_inr)}</td></tr>
            ))}</tbody>
          </table></div>
        </section>
        <section className="stack">
          <h2>Payouts ({payouts.length})</h2>
          <div className="table-wrap" style={{ maxHeight: 420 }}><table>
            <thead><tr><th>Date</th><th className="num">Amount</th><th>Method</th><th>Reference</th></tr></thead>
            <tbody>{payouts.map((p) => <tr key={p.id} title={p.notes ?? ""}><td>{date(p.paid_on)}</td><td className="num">{inr(p.amount_inr, 2)}</td><td>{p.method ?? "—"}</td><td>{p.reference ?? "—"}</td></tr>)}</tbody>
          </table></div>
        </section>
      </div>
      {pay && <PayDialog row={pay.row} month={pay.month} onClose={() => setPay(null)} onDone={() => { setPay(null); reload(); }} />}
    </Page>
  );
}
