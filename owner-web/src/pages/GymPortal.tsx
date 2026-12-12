import { supabase } from "../supabase";
import { BarChart } from "../Chart";
import { Badge, date, inr, Page, Stat } from "../ui";

export type Portal = {
  gym: { name: string; code: string; city: string | null };
  plan: { kind: string; value: number; applies_to: string; months: number | null } | null;
  members: number; pro_now: number; revenue: number; earned: number; paid: number; due: number;
  monthly: { month: string; members: number; payments: number; earned: number; paid: number }[];
  recent_members: { joined: string | null; is_pro: boolean }[];
  payouts: { paid_on: string; amount: number; method: string | null; reference: string | null }[];
};

const monthName = (key: string) => new Date(key + "-01T00:00:00").toLocaleDateString("en-IN", { month: "short", year: "numeric" });
const planText = (p: NonNullable<Portal["plan"]>) =>
  `${p.kind === "percent" ? p.value + "%" : inr(p.value)} ${p.applies_to === "first_payment" ? "of each member's first payment" : p.applies_to === "first_months" ? `of payments in each member's first ${p.months} months` : "of every member payment"}`;

/** What a gym owner sees when they sign in: only their own gym, no member identities. */
export default function GymPortal({ data, email }: { data: Portal; email: string }) {
  return (
    <div className="shell">
      <nav className="side">
        <div className="brand"><div className="brand-mark">F</div><div><b>FitDecoded</b><span>Gym partner portal</span></div></div>
        <a className="active" href="#"><span style={{ fontSize: 16 }}>🏋</span>{data.gym.name}</a>
        <div className="side-foot">
          <div className="avatar">{email[0]?.toUpperCase()}</div>
          <div className="who"><div className="small">{email}</div><div className="small muted">Gym partner</div></div>
          <button className="ghost small" onClick={() => supabase.auth.signOut()}>Sign out</button>
        </div>
      </nav>
      <main>
        <Page title={data.gym.name} sub={<>Your referral code <code>{data.gym.code}</code>{data.plan && <> · you earn {planText(data.plan)}</>}</>}>
          <div className="hero">
            <div>
              <div className="hero-label">Waiting to be paid to you</div>
              <div className="hero-value">{inr(data.due, 2)}</div>
              <div className="hero-sub">{inr(data.paid, 2)} paid to you so far · {inr(data.earned, 2)} earned in total</div>
            </div>
            <div className="hero-kpis">
              <div className="hero-kpi"><span>Members</span><b>{data.members}</b></div>
              <div className="hero-kpi"><span>Pro members</span><b>{data.pro_now}</b></div>
              <div className="hero-kpi"><span>Joined this month</span><b>{data.monthly[0]?.members ?? 0}</b></div>
            </div>
          </div>
          <div className="stats">
            <Stat icon="users" label="Members who used your code" value={data.members} />
            <Stat icon="star" iconTone="warn" label="Pro members now" value={data.pro_now} sub={`${data.members ? Math.round((data.pro_now / data.members) * 100) : 0}% upgraded`} />
            <Stat icon="income" iconTone="good" label="Commission earned" value={inr(data.earned, 2)} />
            <Stat icon="wallet" label="Paid to you" value={inr(data.paid, 2)} />
          </div>
          <BarChart title="Your commission per month" data={[...data.monthly].reverse().map((m) => ({ day: m.month + "-01", earned: Number(m.earned) }))}
            series={[{ key: "earned", label: "Commission", color: "var(--series-1)" }]} format={(n) => inr(n)} height={180} />
          <div className="table-wrap"><table>
            <thead><tr><th>Month</th><th className="num">New members</th><th className="num">Member payments</th><th className="num">Commission</th><th>Status</th></tr></thead>
            <tbody>{data.monthly.filter((m, i) => i === 0 || m.members || m.payments || Number(m.earned)).map((m) => (
              <tr key={m.month}><td><b>{monthName(m.month)}</b></td><td className="num">{m.members}</td><td className="num">{m.payments}</td><td className="num">{inr(m.earned, 2)}</td>
                <td>{Number(m.earned) === 0 ? <Badge>—</Badge> : Number(m.paid) >= Number(m.earned) ? <Badge tone="good">✓ paid</Badge> : Number(m.paid) > 0 ? <Badge tone="info">part paid</Badge> : <Badge tone="warn">to be paid</Badge>}</td></tr>
            ))}</tbody>
          </table></div>
          <div className="grid2">
            <section className="stack">
              <h2>Recent members</h2>
              <p className="muted small" style={{ margin: 0 }}>For members' privacy you see when they joined and whether they upgraded, not who they are.</p>
              <div className="table-wrap" style={{ maxHeight: 380 }}><table>
                <thead><tr><th>#</th><th>Joined</th><th>Plan</th></tr></thead>
                <tbody>{data.recent_members.map((m, i) => <tr key={i}><td className="muted">{data.members - i}</td><td>{date(m.joined)}</td><td>{m.is_pro ? <Badge tone="good">Pro</Badge> : <Badge>Free</Badge>}</td></tr>)}</tbody>
              </table></div>
            </section>
            <section className="stack">
              <h2>Payments to you</h2>
              <div className="table-wrap" style={{ maxHeight: 380 }}><table>
                <thead><tr><th>Date</th><th className="num">Amount</th><th>Method</th><th>Reference</th></tr></thead>
                <tbody>{data.payouts.map((p, i) => <tr key={i}><td>{date(p.paid_on)}</td><td className="num">{inr(p.amount, 2)}</td><td>{p.method ?? "—"}</td><td>{p.reference ?? "—"}</td></tr>)}</tbody>
              </table></div>
            </section>
          </div>
          <p className="muted small">Questions about your earnings? Contact FitDecoded. Figures update as members pay; test purchases are never counted.</p>
        </Page>
      </main>
    </div>
  );
}
