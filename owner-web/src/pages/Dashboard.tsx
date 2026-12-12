import { useState } from "react";
import { must, supabase } from "../supabase";
import { BarChart } from "../Chart";
import { daysAgo, inr, isoDay, Page, Stat, Status, useLoad } from "../ui";

type Dash = Record<string, number> & {
  by_plan: Record<string, number>; expenses_by_category: Record<string, number>;
  daily: { day: string; revenue: number; expenses: number; ai_cost: number; ai_requests: number; new_installs: number; active: number }[];
};

export default function Dashboard() {
  const [range, setRange] = useState(30);
  const [test, setTest] = useState(false);
  const { data: d, error, loading } = useLoad(async () =>
    must(await supabase.rpc("admin_dashboard", { p_from: daysAgo(range - 1), p_to: isoDay(new Date()), p_include_test: test })) as Dash,
  [range, test]);

  const costs = d ? Number(d.expenses) + Number(d.ai_cost) + Number(d.commissions) : 0;
  const profit = d ? Number(d.revenue_net) - costs : 0;
  const daily = (d?.daily ?? []).map((r) => ({ ...r, costs: Number(r.expenses) + Number(r.ai_cost) }));

  return (
    <Page title="Dashboard" sub={`How FitDecoded is doing over the ${range === 365 ? "last 12 months" : `last ${range} days`}`} actions={<>
      <select value={range} onChange={(e) => setRange(Number(e.target.value))} aria-label="Date range">
        <option value={7}>Last 7 days</option><option value={30}>Last 30 days</option><option value={90}>Last 90 days</option><option value={365}>Last 12 months</option>
      </select>
      <label className="row small"><input type="checkbox" checked={test} onChange={(e) => setTest(e.target.checked)} />Include test payments</label>
    </>}>
      <Status error={error} loading={loading && !d} />
      {d && <>
        <div className="section-title">Money</div>
        <div className="stats">
          <Stat icon="wallet" label="Net income" value={inr(d.revenue_net)} sub={`${inr(d.revenue_gross)} paid − ${inr(d.store_fees)} store fees · ${d.payments_count} payments`} />
          <Stat icon="receipt" iconTone="warn" label="Costs" value={inr(costs)} sub={`Expenses ${inr(d.expenses)} · AI ${inr(d.ai_cost)} · Gyms ${inr(d.commissions)}`} />
          <Stat icon="profit" iconTone={profit >= 0 ? "good" : "bad"} label="Profit" value={inr(profit)} tone={profit >= 0 ? "good" : "bad"} sub="Net income − costs" />
          <Stat icon="handshake" label="Gym commission due" value={inr(d.commission_due)} sub={<a href="#/commissions">Pay gyms →</a>} />
        </div>
        <div className="section-title">Users</div>
        <div className="stats">
          <Stat icon="download" label="Installs" value={d.installs_total.toLocaleString("en-IN")} sub={`+${d.installs_new} in this period`} />
          <Stat icon="activity" iconTone="good" label="Active users (7 days)" value={d.active_7d.toLocaleString("en-IN")} sub={`today ${d.active_1d} · 30 days ${d.active_30d}`} />
          <Stat icon="star" iconTone="warn" label="Pro now" value={d.pro_now.toLocaleString("en-IN")} sub={`${d.signed_in} signed in`} />
          <Stat icon="link" label="Referred by gyms" value={d.referred.toLocaleString("en-IN")} sub={`${d.gyms_active} active gyms`} />
          <Stat icon="ai" label="AI requests" value={d.ai_requests.toLocaleString("en-IN")} sub={`${d.ai_errors} failed · ${inr(d.ai_cost, 2)}`} iconTone={d.ai_errors > 0 ? "warn" : undefined} />
        </div>
        <div className="section-title">Trends</div>
        <BarChart title="Net income vs costs (₹ per day)" total={`${inr(d.revenue_net)} income · ${inr(Number(d.expenses) + Number(d.ai_cost))} expenses + AI`} data={daily}
          series={[{ key: "revenue", label: "Net income", color: "var(--series-1)" }, { key: "costs", label: "Expenses + AI", color: "var(--series-2)" }]}
          format={(n) => inr(n)} />
        <div className="grid2">
          <BarChart title="Active installs per day" total={`${d.active_30d} different installs active`} data={daily} series={[{ key: "active", label: "Active", color: "var(--series-1)" }]} height={170} />
          <BarChart title="New installs per day" total={`+${d.installs_new} in this period`} data={daily} series={[{ key: "new_installs", label: "New installs", color: "var(--series-1)" }]} height={170} />
        </div>
        <div className="grid2">
          <Breakdown title="Payments by plan" rows={d.by_plan} fmt={(n) => String(n)} />
          <Breakdown title="Expenses by category" rows={d.expenses_by_category} fmt={(n) => inr(n)} />
        </div>
      </>}
    </Page>
  );
}

function Breakdown({ title, rows, fmt }: { title: string; rows: Record<string, number>; fmt: (n: number) => string }) {
  const entries = Object.entries(rows).sort((a, b) => b[1] - a[1]);
  return (
    <div className="card">
      <h3>{title}</h3>
      {entries.length === 0 ? <p className="muted">Nothing in this period.</p> : (
        <table><tbody>{entries.map(([k, v]) => <tr key={k}><td>{k.replace(/_/g, " ")}</td><td className="num">{fmt(Number(v))}</td></tr>)}</tbody></table>
      )}
    </div>
  );
}
