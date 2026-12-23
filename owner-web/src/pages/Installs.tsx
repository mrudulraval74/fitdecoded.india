import { useState } from "react";
import { must, supabase } from "../supabase";
import { byGym, useGymFilter } from "../gymFilter";
import { Badge, date, dateTime, downloadCsv, Field, inr, Modal, Page, Status, useAction, useLoad } from "../ui";

type Device = {
  id: string; email: string | null; user_id: string | null; app_version: string | null; version_code: number | null; device_model: string | null;
  android_sdk: number | null; locale: string | null; gym_id: string | null; gym_name: string | null; referred_at: string | null; plan: string | null;
  pro_until: string | null; granted_pro_until: string | null; is_pro: boolean; blocked: boolean; payments_tester: boolean; trial_until: string | null; ai_limit_override: number | null; notes: string | null;
  first_seen: string; last_seen: string; ai_requests_30d: number; ai_cost_inr: number; paid_inr: number;
  gym_source: "code" | "account" | "owner" | null;
};

type SourceRow = { gym_id: string | null; source: string; referral_code: string | null; installs: number; installs_30d: number; pro_now: number };

const SOURCE_LABEL = { code: "code", account: "via account", owner: "set by owner" } as const;

/** Installs per gym and those without a code (ads / organic), so each gym's members are easy to count. */
function SourceSummary() {
  const { data, error, loading } = useLoad(async () => must(await supabase.from("installs_by_source").select("*")) as SourceRow[]);
  const rows = (data ?? []).filter((r) => r.installs > 0 || r.gym_id === null).sort((a, b) => b.installs - a.installs);
  return (
    <div className="card stack">
      <h2>Installs by source</h2>
      <Status error={error} loading={loading} />
      <div className="table-wrap">
        <table>
          <thead><tr><th>Source</th><th>Code</th><th className="num">Installs</th><th className="num">Last 30 days</th><th className="num">Pro now</th></tr></thead>
          <tbody>
            {rows.map((r) => (
              <tr key={r.gym_id ?? "none"}>
                <td>{r.gym_id ? <a href={`#/gym/${r.gym_id}`}>🏋 {r.source}</a> : <span className="muted">{r.source}</span>}</td>
                <td>{r.referral_code ?? "—"}</td>
                <td className="num">{r.installs}</td>
                <td className="num">{r.installs_30d}</td>
                <td className="num">{r.pro_now}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <p className="small muted">Members are linked to a gym only by its referral code (in the app's setup or Settings, within the code window), carried to new phones through their account. Everyone else counts as ads / organic, with no commission.</p>
    </div>
  );
}

export default function Installs() {
  const [q, setQ] = useState("");
  const [filter, setFilter] = useState("all");
  const { filter: gymFilter } = useGymFilter();
  const [open, setOpen] = useState<Device | null>(null);
  const { data, error, loading, reload } = useLoad(async () => {
    let req = byGym(supabase.from("device_overview").select("*"), gymFilter).order("last_seen", { ascending: false }).limit(1000);
    if (filter === "pro") req = req.eq("is_pro", true);
    if (filter === "referred") req = req.not("gym_id", "is", null);
    if (filter === "direct") req = req.is("gym_id", null);
    if (filter === "signed") req = req.not("user_id", "is", null);
    if (filter === "blocked") req = req.eq("blocked", true);
    return must(await req) as Device[];
  }, [filter, gymFilter]);
  const s = q.trim().toLowerCase();
  const rows = (data ?? []).filter((d) => !s || [d.email, d.id, d.device_model, d.gym_name, d.app_version].some((v) => v?.toLowerCase().includes(s)));

  return (
    <Page title="Users" help={{ what: "Every phone that has installed FitDecoded, newest activity first. “Free”, “Pro”, “trial” and “tester” show what each person has.", steps: ["Click a person to give them Pro for free, link them to a gym, limit their AI use or block them.", "Use the search box for an email, phone model or gym name.", "“Tester” phones get a fake checkout while Test payments is on (see Settings)."] }} actions={<button className="ghost" onClick={() => downloadCsv("installs.csv", rows)}>Export CSV</button>}>
      <div className="toolbar">
        <input placeholder="Search email, install ID, phone, gym…" value={q} onChange={(e) => setQ(e.target.value)} style={{ minWidth: 280 }} />
        <select value={filter} onChange={(e) => setFilter(e.target.value)} aria-label="Filter">
          <option value="all">All installs</option><option value="pro">Pro</option><option value="referred">From a gym</option><option value="direct">No code (ads / organic)</option>
          <option value="signed">Signed in</option><option value="blocked">Blocked</option>
        </select>
        <span className="muted">{rows.length} shown</span>
      </div>
      <SourceSummary />
      <Status error={error} loading={loading} />
      <div className="table-wrap">
        <table>
          <thead><tr><th>User</th><th>Status</th><th>Source</th><th>App</th><th>Phone</th><th className="num">AI (30d)</th><th className="num">Paid</th><th>First seen</th><th>Last seen</th></tr></thead>
          <tbody>
            {rows.map((d) => (
              <tr key={d.id} className="click" onClick={() => setOpen(d)}>
                <td>{d.email ?? <span className="muted">Anonymous · {d.id.slice(0, 8)}</span>}</td>
                <td className="row">
                  {d.is_pro ? <Badge tone="good">Pro{d.plan ? " · " + d.plan.replace("_", " ") : ""}</Badge> : <Badge>Free</Badge>}
                  {d.granted_pro_until && new Date(d.granted_pro_until) > new Date() && <Badge tone="info">granted</Badge>}
                  {d.blocked && <Badge tone="bad">blocked</Badge>}
                  {d.payments_tester && <Badge tone="info">tester</Badge>}
                  {d.trial_until && new Date(d.trial_until) > new Date() && <Badge tone="info">trial</Badge>}
                </td>
                <td>{d.gym_name ? <Badge tone="info">🏋 {d.gym_name}{d.gym_source && d.gym_source !== "code" ? ` · ${SOURCE_LABEL[d.gym_source]}` : ""}</Badge> : <Badge>No code</Badge>}</td>
                <td>{d.app_version ?? "—"}</td>
                <td>{d.device_model ?? "—"}</td>
                <td className="num">{d.ai_requests_30d}</td>
                <td className="num">{inr(d.paid_inr)}</td>
                <td>{date(d.first_seen)}</td>
                <td>{dateTime(d.last_seen)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      {open && <DeviceEditor d={open} onClose={() => setOpen(null)} onSaved={() => { setOpen(null); reload(); }} />}
    </Page>
  );
}

function DeviceEditor({ d, onClose, onSaved }: { d: Device; onClose: () => void; onSaved: () => void }) {
  const [grant, setGrant] = useState(d.granted_pro_until?.slice(0, 10) ?? "");
  const [blocked, setBlocked] = useState(d.blocked);
  const [tester, setTester] = useState(d.payments_tester);
  const [limit, setLimit] = useState(d.ai_limit_override?.toString() ?? "");
  const [notes, setNotes] = useState(d.notes ?? "");
  const [gym, setGym] = useState(d.gym_id ?? "");
  const gyms = useLoad(async () => must(await supabase.from("gyms").select("id,name,referral_code").order("name")) as { id: string; name: string; referral_code: string }[]);
  const pays = useLoad(async () => must(await supabase.from("payments").select("paid_at,provider,plan,amount_inr,status,is_test").eq("device_id", d.id).order("paid_at", { ascending: false })) as Record<string, string>[]);
  const { busy, run } = useAction();
  const plusMonths = (m: number) => { const t = new Date(); t.setMonth(t.getMonth() + m); setGrant(t.toISOString().slice(0, 10)); };

  const save = () => run(async () => {
    must(await supabase.from("devices").update({
      granted_pro_until: grant ? new Date(grant + "T23:59:59").toISOString() : null,
      blocked, payments_tester: tester, ai_limit_override: limit === "" ? null : Number(limit), notes: notes || null,
      gym_id: gym || null, referred_at: gym && gym !== d.gym_id ? new Date().toISOString() : d.referred_at,
      ...(gym !== (d.gym_id ?? "") ? { gym_source: gym ? "owner" : null } : {}),
    }).eq("id", d.id));
    // Keep the member's account on the same gym, so a reinstall doesn't bring the old one back.
    if (d.user_id && gym !== (d.gym_id ?? "")) {
      if (gym) must(await supabase.from("account_gyms").upsert({ user_id: d.user_id, gym_id: gym, device_id: d.id, linked_at: new Date().toISOString() }, { onConflict: "user_id" }));
      else must(await supabase.from("account_gyms").delete().eq("user_id", d.user_id));
    }
    onSaved();
  });

  return (
    <Modal title={d.email ?? "Anonymous install"} onClose={onClose}>
      <div className="muted small">Install {d.id}<br />{d.device_model ?? "?"} · Android SDK {d.android_sdk ?? "?"} · {d.locale ?? "?"} · app {d.app_version ?? "?"} ({d.version_code ?? "?"})<br />
        Paid Pro until {date(d.pro_until)} · AI cost so far {inr(d.ai_cost_inr, 2)}</div>
      <Field label="Give Pro free until" hint="Overrides payments; the app unlocks Pro on its next sync. Clear to remove.">
        <div className="row">
          <input type="date" value={grant} onChange={(e) => setGrant(e.target.value)} style={{ width: 170 }} />
          <button className="ghost small" onClick={() => plusMonths(1)}>+1 month</button>
          <button className="ghost small" onClick={() => plusMonths(12)}>+1 year</button>
          <button className="ghost small" onClick={() => setGrant("")}>Remove</button>
        </div>
      </Field>
      <Field label="Gym (referral)">
        <select value={gym} onChange={(e) => setGym(e.target.value)}>
          <option value="">No gym</option>
          {(gyms.data ?? []).map((g) => <option key={g.id} value={g.id}>{g.name} ({g.referral_code})</option>)}
        </select>
      </Field>
      <Field label="Daily AI limit for this install" hint="Empty = use the default from AI settings. 0 = no AI.">
        <input type="number" min={0} value={limit} onChange={(e) => setLimit(e.target.value)} />
      </Field>
      <label className="row"><input type="checkbox" checked={blocked} onChange={(e) => setBlocked(e.target.checked)} /> Block this install (no AI, flagged in console)</label>
      <label className="row"><input type="checkbox" checked={tester} onChange={(e) => setTester(e.target.checked)} /> Payment tester (while "Test payments" is on, this install uses the fake checkout; everyone else always gets real Google Play)</label>
      <Field label="Notes"><textarea rows={2} value={notes} onChange={(e) => setNotes(e.target.value)} /></Field>
      {(pays.data ?? []).length > 0 && (
        <div className="table-wrap"><table><thead><tr><th>Date</th><th>Plan</th><th>Via</th><th className="num">Amount</th><th>Status</th></tr></thead>
          <tbody>{pays.data!.map((p, i) => <tr key={i}><td>{date(p.paid_at)}</td><td>{p.plan}</td><td>{p.provider}{p.is_test ? " (test)" : ""}</td><td className="num">{inr(p.amount_inr)}</td><td>{p.status}</td></tr>)}</tbody></table></div>
      )}
      <div className="row"><button onClick={save} disabled={busy}>Save</button><button className="ghost" onClick={onClose}>Cancel</button></div>
    </Modal>
  );
}
