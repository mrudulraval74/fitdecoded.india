import { useState } from "react";
import { fetchAll, must, supabase } from "../supabase";
import { BarChart } from "../Chart";
import { byGym, type GymFilter, useGymFilter } from "../gymFilter";
import { BarList, daysAgo, inr, isoDay, Page, Segmented, Stat, Status, useLoad } from "../ui";
import { loadAttention } from "../attention";

type Dash = Record<string, number> & {
  by_plan: Record<string, number>; expenses_by_category: Record<string, number>;
  daily: { day: string; revenue: number; expenses: number; ai_cost: number; ai_requests: number; new_installs: number; active: number }[];
};

export default function Dashboard() {
  const [range, setRange] = useState(30);
  const [test, setTest] = useState(false);
  const { filter, label } = useGymFilter();
  const { data: d, error, loading } = useLoad(async () => filter === "all"
    ? must(await supabase.rpc("admin_dashboard", { p_from: daysAgo(range - 1), p_to: isoDay(new Date()), p_include_test: test })) as Dash
    : await filteredDashboard(daysAgo(range - 1), isoDay(new Date()), test, filter),
  [range, test, filter]);

  const costs = d ? Number(d.expenses) + Number(d.ai_cost) + Number(d.commissions) : 0;
  const profit = d ? Number(d.revenue_net) - costs : 0;
  const daily = (d?.daily ?? []).map((r) => ({ ...r, costs: Number(r.expenses) + Number(r.ai_cost) }));

  return (
    <Page help={{ what: "Your daily check-in. The list at the top shows anything waiting for you; below it is how the app is doing.", steps: ["Work through “Needs your attention” first: each item has a button that takes you to the right page.", "Profit = money you kept after Google's fee, minus your costs, AI and gym commission.", "Use 7D / 30D / 90D / 12M at the top right to change the period."] }} title={greeting()} sub={`Here's how FitDecoded is doing over the ${range === 365 ? "last 12 months" : `last ${range} days`} · ${new Date().toLocaleDateString("en-IN", { weekday: "long", day: "numeric", month: "long" })}`} actions={<>
      <label className="row small muted"><input type="checkbox" checked={test} onChange={(e) => setTest(e.target.checked)} />Include test payments</label>
      <Segmented label="Date range" value={range} onChange={setRange}
        options={[{ value: 7, label: "7D" }, { value: 30, label: "30D" }, { value: 90, label: "90D" }, { value: 365, label: "12M" }]} />
    </>}>
      <TodoList />
      {filter !== "all" && <div className="alert info">Showing <b>{label}</b> only. Expenses are shared costs, so they're left out of this view. Change it under “Showing” in the sidebar.</div>}
      <Status error={error} loading={loading && !d} />
      {d && <>
        <div className="hero hero-photo" style={{ backgroundImage: "url(/heroes/hero_home_today.webp)" }}>
          <div>
            <div className="hero-label">Profit · {range === 365 ? "12 months" : `${range} days`}</div>
            <div className="hero-value">{inr(profit)}</div>
            <div className="hero-sub">{inr(d.revenue_net)} net income − {inr(costs)} costs</div>
          </div>
          <div className="hero-kpis">
            <div className="hero-kpi"><span>Pro members</span><b>{d.pro_now.toLocaleString("en-IN")}</b></div>
            <div className="hero-kpi"><span>Active (7 days)</span><b>{d.active_7d.toLocaleString("en-IN")}</b></div>
            <div className="hero-kpi"><span>New installs</span><b>+{d.installs_new.toLocaleString("en-IN")}</b></div>
            <div className="hero-kpi"><span>AI requests</span><b>{d.ai_requests.toLocaleString("en-IN")}</b></div>
          </div>
        </div>
        <div className="section-title">Money <span className="muted small" style={{ fontWeight: 400 }}>· net income is what you keep after Google's fee</span></div>
        <div className="stats">
          <Stat icon="wallet" label="Net income" spark={daily.map((r) => Number(r.revenue))} value={inr(d.revenue_net)} sub={`${inr(d.revenue_gross)} paid − ${inr(d.store_fees)} store fees · ${d.payments_count} payments`} />
          <Stat icon="receipt" iconTone="warn" label="Costs" spark={daily.map((r) => r.costs)} sparkColor="var(--series-2)" value={inr(costs)} sub={`Expenses ${inr(d.expenses)} · AI ${inr(d.ai_cost)} · Gyms ${inr(d.commissions)}`} />
          <Stat icon="profit" iconTone={profit >= 0 ? "good" : "bad"} label="Profit" value={inr(profit)} tone={profit >= 0 ? "good" : "bad"} sub="Net income − costs" />
          <Stat icon="handshake" label="Gym commission due" value={inr(d.commission_due)} sub={<a href="#/payouts">Pay gyms →</a>} />
        </div>
        <div className="section-title">Users</div>
        <div className="stats">
          <Stat icon="download" label="Installs" spark={cumulative(daily.map((r) => Number(r.new_installs)))} value={d.installs_total.toLocaleString("en-IN")} sub={`+${d.installs_new} in this period`} />
          <Stat icon="activity" iconTone="good" label="Opened the app (last 7 days)" spark={daily.map((r) => Number(r.active))} sparkColor="var(--series-3)" value={d.active_7d.toLocaleString("en-IN")} sub={`today ${d.active_1d} · 30 days ${d.active_30d}`} />
          <Stat icon="star" iconTone="warn" label="Paying for Pro now" value={d.pro_now.toLocaleString("en-IN")} sub={`${d.signed_in} signed in`} />
          <Stat icon="link" label="Came from a gym" value={d.referred.toLocaleString("en-IN")} sub={`${d.gyms_active} active gyms`} />
          <Stat icon="ai" label="AI requests" spark={daily.map((r) => Number(r.ai_requests))} value={d.ai_requests.toLocaleString("en-IN")} sub={`${d.ai_errors} failed · ${inr(d.ai_cost, 2)}`} iconTone={d.ai_errors > 0 ? "warn" : undefined} />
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
          <Breakdown title="Expenses by category" rows={d.expenses_by_category} fmt={(n) => inr(n)} color="var(--series-2)" />
        </div>
      </>}
    </Page>
  );
}

function Breakdown({ title, rows, fmt, color }: { title: string; rows: Record<string, number>; fmt: (n: number) => string; color?: string }) {
  const entries = Object.entries(rows).map(([k, v]) => [k, Number(v)] as [string, number]).sort((a, b) => b[1] - a[1]);
  return (
    <div className="card">
      <h3>{title}</h3>
      {entries.length === 0 ? <p className="muted">Nothing in this period.</p> : <BarList rows={entries} fmt={fmt} color={color} />}
    </div>
  );
}

function greeting() {
  const h = new Date().getHours();
  return h < 12 ? "Good morning" : h < 17 ? "Good afternoon" : "Good evening";
}

const cumulative = (xs: number[]) => xs.reduce<number[]>((a, x) => [...a, (a[a.length - 1] ?? 0) + x], []);

/** The same numbers as admin_dashboard, worked out in the browser for one gym or for direct users. */
async function filteredDashboard(from: string, to: string, test: boolean, filter: GymFilter): Promise<Dash> {
  const toEnd = to + "T23:59:59";
  const devs = await fetchAll<{ id: string; first_seen: string; pro_until: string | null; granted_pro_until: string | null; user_id: string | null; gym_id: string | null }>((a, b) =>
    byGym(supabase.from("devices").select("id,first_seen,pro_until,granted_pro_until,user_id,gym_id"), filter).order("id").range(a, b));
  const pays = await fetchAll<{ amount_inr: number; store_fee_inr: number; net_inr: number; plan: string | null; paid_at: string }>((a, b) => {
    let pq = byGym(supabase.from("payments").select("amount_inr,store_fee_inr,net_inr,plan,paid_at,is_test").eq("status", "paid").gte("paid_at", from).lte("paid_at", toEnd), filter);
    if (!test) pq = pq.eq("is_test", false);
    return pq.order("id").range(a, b);
  });
  const coms = filter === "direct" ? [] : await fetchAll<{ amount_inr: number; status: string; created_at: string; is_test: boolean }>((a, b) =>
    byGym(supabase.from("commissions").select("amount_inr,status,created_at,is_test").neq("status", "void"), filter).order("id").range(a, b));
  const ids = devs.map((x) => x.id);
  const chunks = <T,>(xs: T[], n: number) => [...Array(Math.ceil(xs.length / n))].map((_, i) => xs.slice(i * n, i * n + n));
  const days: { device_id: string; day: string }[] = [], ai: { created_at: string; ok: boolean; cost_inr: number }[] = [];
  for (const c of chunks(ids, 200)) {
    days.push(...await fetchAll<(typeof days)[number]>((a, b) => supabase.from("device_days").select("device_id,day").in("device_id", c).gte("day", daysAgo(29) < from ? daysAgo(29) : from).lte("day", to).order("device_id").order("day").range(a, b)));
    ai.push(...await fetchAll<(typeof ai)[number]>((a, b) => supabase.from("ai_usage").select("created_at,ok,cost_inr").in("device_id", c).gte("created_at", from).lte("created_at", toEnd).order("id").range(a, b)));
  }
  const now = Date.now();
  const activeSince = (n: number) => new Set(days.filter((x) => x.day >= daysAgo(n - 1)).map((x) => x.device_id)).size;
  const inRange = (iso: string | null) => !!iso && iso.slice(0, 10) >= from && iso.slice(0, 10) <= to;
  const comsInRange = coms.filter((c) => (test || !c.is_test) && inRange(c.created_at));
  const dates: string[] = [];
  for (let t = new Date(from + "T00:00:00"); isoDay(t) <= to; t.setDate(t.getDate() + 1)) dates.push(isoDay(t));
  const sum = <T,>(xs: T[], f: (x: T) => number) => xs.reduce((a, x) => a + f(x), 0);
  const byPlan: Record<string, number> = {};
  pays.forEach((p) => { const k = p.plan ?? "other"; byPlan[k] = (byPlan[k] ?? 0) + 1; });
  return {
    revenue_net: sum(pays, (p) => Number(p.net_inr)), revenue_gross: sum(pays, (p) => Number(p.amount_inr)), store_fees: sum(pays, (p) => Number(p.store_fee_inr)),
    payments_count: pays.length, expenses: 0, ai_cost: sum(ai, (a) => Number(a.cost_inr)), commissions: sum(comsInRange, (c) => Number(c.amount_inr)),
    commission_due: sum(coms.filter((c) => !c.is_test && (c.status === "pending" || c.status === "approved")), (c) => Number(c.amount_inr)),
    installs_total: devs.length, installs_new: devs.filter((x) => inRange(x.first_seen)).length,
    active_1d: activeSince(1), active_7d: activeSince(7), active_30d: activeSince(30),
    pro_now: devs.filter((x) => Math.max(Date.parse(x.pro_until ?? "") || 0, Date.parse(x.granted_pro_until ?? "") || 0) > now).length,
    signed_in: devs.filter((x) => x.user_id).length, referred: devs.filter((x) => x.gym_id).length,
    gyms_active: new Set(devs.map((x) => x.gym_id).filter(Boolean)).size,
    ai_requests: ai.length, ai_errors: ai.filter((a) => !a.ok).length,
    by_plan: byPlan, expenses_by_category: {},
    daily: dates.map((day) => ({
      day,
      revenue: sum(pays.filter((p) => p.paid_at?.slice(0, 10) === day), (p) => Number(p.net_inr)),
      expenses: 0,
      ai_cost: sum(ai.filter((a) => a.created_at?.slice(0, 10) === day), (a) => Number(a.cost_inr)),
      ai_requests: ai.filter((a) => a.created_at?.slice(0, 10) === day).length,
      new_installs: devs.filter((x) => x.first_seen?.slice(0, 10) === day).length,
      active: days.filter((x) => x.day === day).length,
    })),
  } as unknown as Dash;
}

/** The first thing on the home page: what needs you today, in plain words, each with a button. */
function TodoList() {
  const { data } = useLoad(loadAttention, []);
  if (!data) return null;
  return (
    <div className="card stack">
      <h2 style={{ margin: 0 }}>Needs your attention</h2>
      {data.todos.length === 0
        ? <div className="todo-ok">✓ Nothing needs you right now. No refunds waiting, no gyms to pay, no new problems.</div>
        : <div className="todo">{data.todos.map((t) => (
          <div key={t.id} className={"todo-row " + t.tone}>
            <span className="dot" />
            <span className="txt">{t.text}</span>
            <a className="button small" href={t.href}>{t.action}</a>
          </div>
        ))}</div>}
    </div>
  );
}
