import { useState } from "react";
import { must, supabase } from "../supabase";
import { Badge, date, downloadCsv, Field, inr, Modal, Page, Status, useAction, useLoad } from "../ui";

type GymStat = { id: string; name: string; referral_code: string; city: string | null; active: boolean; commission_plan_id: string | null;
  installs: number; pro_now: number; revenue_inr: number; commission_due_inr: number; commission_paid_inr: number };
type Gym = { id?: string; name: string; contact_name: string | null; phone: string | null; email: string | null; city: string | null;
  referral_code: string; commission_plan_id: string | null; upi_id: string | null; active: boolean; notes: string | null };
type Plan = { id: string; name: string; kind: string; value: number; applies_to: string; months: number | null };

export const planText = (p: Plan) =>
  `${p.kind === "percent" ? p.value + "%" : inr(p.value)} ${p.applies_to === "first_payment" ? "of first payment" : p.applies_to === "first_months" ? `for ${p.months} months` : "of every payment"}`;

const randomCode = (name: string) =>
  (name.replace(/[^A-Za-z]/g, "").toUpperCase().slice(0, 4).padEnd(3, "X") + Math.floor(100 + Math.random() * 900)).slice(0, 10);

export default function Gyms() {
  const [edit, setEdit] = useState<Gym | null>(null);
  const [view, setView] = useState<GymStat | null>(null);
  const { data, error, loading, reload } = useLoad(async () => must(await supabase.from("gym_stats").select("*").order("installs", { ascending: false })) as GymStat[]);
  const plans = useLoad(async () => must(await supabase.from("commission_plans").select("id,name,kind,value,applies_to,months").eq("active", true).order("name")) as Plan[]);

  const openEdit = async (id?: string) => {
    if (!id) return setEdit({ name: "", contact_name: null, phone: null, email: null, city: null, referral_code: "", commission_plan_id: plans.data?.[0]?.id ?? null, upi_id: null, active: true, notes: null });
    setEdit(must(await supabase.from("gyms").select("*").eq("id", id).single()) as Gym);
  };

  return (
    <Page title="Gyms & referrals" actions={<>
      <button className="ghost" onClick={() => downloadCsv("gyms.csv", data ?? [])}>Export CSV</button>
      <button onClick={() => openEdit()}>Add gym</button>
    </>}>
      <Sources />
      <p className="muted">Each gym gets a referral code. Members type it in the app (Profile › Gym referral code), and every payment they make earns the gym's commission plan.</p>
      <Status error={error} loading={loading} />
      {data && data.length === 0 && <div className="alert info">No gyms yet. Create a commission plan first (Commissions page), then add a gym.</div>}
      <div className="table-wrap">
        <table>
          <thead><tr><th>Gym</th><th>Code</th><th>City</th><th>Commission</th><th className="num">Installs</th><th className="num">Pro now</th><th className="num">Revenue</th><th className="num">Due</th><th className="num">Paid</th><th></th></tr></thead>
          <tbody>{(data ?? []).map((g) => {
            const p = plans.data?.find((x) => x.id === g.commission_plan_id);
            return (
              <tr key={g.id} className="click" onClick={() => setView(g)}>
                <td>{g.name} {!g.active && <Badge tone="warn">inactive</Badge>}</td>
                <td><code>{g.referral_code}</code></td>
                <td>{g.city ?? "—"}</td>
                <td>{p ? planText(p) : <span className="muted">none</span>}</td>
                <td className="num">{g.installs}</td><td className="num">{g.pro_now}</td>
                <td className="num">{inr(g.revenue_inr)}</td><td className="num">{inr(g.commission_due_inr)}</td><td className="num">{inr(g.commission_paid_inr)}</td>
                <td><button className="ghost small" onClick={(e) => { e.stopPropagation(); openEdit(g.id); }}>Edit</button></td>
              </tr>
            );
          })}</tbody>
        </table>
      </div>
      {edit && <GymEditor gym={edit} plans={plans.data ?? []} onClose={() => setEdit(null)} onSaved={() => { setEdit(null); reload(); }} />}
      {view && <GymMembers gym={view} onClose={() => setView(null)} />}
    </Page>
  );
}

function GymEditor({ gym, plans, onClose, onSaved }: { gym: Gym; plans: Plan[]; onClose: () => void; onSaved: () => void }) {
  const [g, setG] = useState<Gym>(gym);
  const { busy, run } = useAction();
  const set = (k: keyof Gym, v: unknown) => setG({ ...g, [k]: v === "" ? null : v });
  const save = () => run(async () => {
    const row = { ...g, referral_code: (g.referral_code || randomCode(g.name)).toUpperCase().replace(/[^A-Z0-9]/g, "") };
    if (!row.name.trim()) throw new Error("Gym name is required");
    if (row.id) must(await supabase.from("gyms").update(row).eq("id", row.id));
    else must(await supabase.from("gyms").insert(row));
    onSaved();
  });
  const del = () => confirm(`Delete ${g.name}? Its installs keep working but lose the gym link, and its unpaid commissions are deleted.`) &&
    run(async () => { must(await supabase.from("gyms").delete().eq("id", g.id!)); onSaved(); });

  return (
    <Modal title={g.id ? "Edit gym" : "Add gym"} onClose={onClose}>
      <Field label="Gym name"><input value={g.name} onChange={(e) => setG({ ...g, name: e.target.value })} /></Field>
      <Field label="Referral code" hint="4–16 letters/numbers. Leave empty to generate one.">
        <div className="row"><input value={g.referral_code} onChange={(e) => setG({ ...g, referral_code: e.target.value.toUpperCase() })} style={{ width: 200 }} />
          <button className="ghost small" onClick={() => setG({ ...g, referral_code: randomCode(g.name || "GYM") })}>Generate</button></div>
      </Field>
      <Field label="Commission plan">
        <select value={g.commission_plan_id ?? ""} onChange={(e) => set("commission_plan_id", e.target.value)}>
          <option value="">No commission</option>
          {plans.map((p) => <option key={p.id} value={p.id}>{p.name} — {planText(p)}</option>)}
        </select>
      </Field>
      <div className="grid2">
        <Field label="Contact person"><input value={g.contact_name ?? ""} onChange={(e) => set("contact_name", e.target.value)} /></Field>
        <Field label="Phone"><input value={g.phone ?? ""} onChange={(e) => set("phone", e.target.value)} /></Field>
        <Field label="Email"><input value={g.email ?? ""} onChange={(e) => set("email", e.target.value)} /></Field>
        <Field label="City"><input value={g.city ?? ""} onChange={(e) => set("city", e.target.value)} /></Field>
        <Field label="UPI ID for payouts"><input value={g.upi_id ?? ""} onChange={(e) => set("upi_id", e.target.value)} /></Field>
      </div>
      <Field label="Notes"><textarea rows={2} value={g.notes ?? ""} onChange={(e) => set("notes", e.target.value)} /></Field>
      <label className="row"><input type="checkbox" checked={g.active} onChange={(e) => setG({ ...g, active: e.target.checked })} /> Active (code works in the app)</label>
      <div className="row"><button onClick={save} disabled={busy}>Save</button><button className="ghost" onClick={onClose}>Cancel</button>
        {g.id && <button className="danger" onClick={del} disabled={busy} style={{ marginLeft: "auto" }}>Delete</button>}</div>
    </Modal>
  );
}

function GymMembers({ gym, onClose }: { gym: GymStat; onClose: () => void }) {
  const { data, error, loading } = useLoad(async () =>
    must(await supabase.from("device_overview").select("id,email,is_pro,plan,referred_at,last_seen,paid_inr").eq("gym_id", gym.id).order("referred_at", { ascending: false })) as
      { id: string; email: string | null; is_pro: boolean; plan: string | null; referred_at: string | null; last_seen: string; paid_inr: number }[]);
  return (
    <Modal title={`${gym.name} · ${gym.referral_code}`} onClose={onClose}>
      <Status error={error} loading={loading} />
      {data && data.length === 0 && <p className="muted">Nobody has used this code yet.</p>}
      {data && data.length > 0 && (
        <div className="table-wrap"><table><thead><tr><th>Member</th><th>Joined</th><th>Status</th><th className="num">Paid</th></tr></thead>
          <tbody>{data.map((d) => <tr key={d.id}><td>{d.email ?? d.id.slice(0, 8)}</td><td>{date(d.referred_at)}</td>
            <td>{d.is_pro ? <Badge tone="good">Pro</Badge> : <Badge>Free</Badge>}</td><td className="num">{inr(d.paid_inr)}</td></tr>)}</tbody></table></div>
      )}
    </Modal>
  );
}

/** Where users come from: people who installed on their own ("Direct") next to each gym. */
function Sources() {
  const { data } = useLoad(async () => must(await supabase.from("device_overview").select("gym_id,gym_name,is_pro,paid_inr").limit(10000)) as
    { gym_id: string | null; gym_name: string | null; is_pro: boolean; paid_inr: number }[]);
  if (!data || data.length === 0) return null;
  const groups = new Map<string, { name: string; installs: number; pro: number; revenue: number; direct: boolean }>();
  for (const d of data) {
    const k = d.gym_id ?? "direct";
    const g = groups.get(k) ?? { name: d.gym_name ?? "Direct (no gym)", installs: 0, pro: 0, revenue: 0, direct: !d.gym_id };
    g.installs++; if (d.is_pro) g.pro++; g.revenue += Number(d.paid_inr);
    groups.set(k, g);
  }
  const rows = [...groups.values()].sort((a, b) => Number(b.direct) - Number(a.direct) || b.installs - a.installs);
  const total = data.length, fromGyms = data.filter((d) => d.gym_id).length;
  return (
    <div className="card">
      <div className="page-head" style={{ paddingBottom: 8 }}>
        <h3>Where your users come from</h3>
        <span className="muted small">{fromGyms} of {total} installs ({Math.round((fromGyms / total) * 100)}%) came from a gym</span>
      </div>
      <div className="source-bar" aria-hidden="true">
        {rows.map((r) => <div key={r.name} style={{ flex: r.installs, background: r.direct ? "var(--line-strong)" : "var(--series-1)" }} title={`${r.name}: ${r.installs}`} />)}
      </div>
      <table><thead><tr><th>Source</th><th className="num">Installs</th><th className="num">Share</th><th className="num">Pro now</th><th className="num">Conversion</th><th className="num">Revenue</th></tr></thead>
        <tbody>{rows.map((r) => (
          <tr key={r.name}>
            <td>{r.direct ? <Badge>Direct</Badge> : <Badge tone="info">🏋 {r.name}</Badge>}</td>
            <td className="num">{r.installs}</td>
            <td className="num">{Math.round((r.installs / total) * 100)}%</td>
            <td className="num">{r.pro}</td>
            <td className="num">{r.installs ? Math.round((r.pro / r.installs) * 100) : 0}%</td>
            <td className="num">{inr(r.revenue)}</td>
          </tr>
        ))}</tbody>
      </table>
    </div>
  );
}
