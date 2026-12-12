import { useState } from "react";
import { must, supabase } from "../supabase";
import { ConfigRow, loadConfig, saveConfig } from "../config";
import { Badge, dateTime, Field, Page, Status, useAction, useLoad } from "../ui";

type Plans = Record<string, { price_inr: number; months: number; enabled: boolean }>;
type Announcement = { enabled: boolean; title: string; message: string; url: string };

export default function Settings() {
  const cfg = useLoad(loadConfig);
  return (
    <Page title="App settings">
      <p className="muted">Everything here is sent to the app the next time it opens or comes back to the foreground.</p>
      <Status error={cfg.error} loading={cfg.loading} />
      {cfg.data && <>
        <Payments cfg={cfg.data} onSaved={cfg.reload} />
        <AnnouncementCard cfg={cfg.data} onSaved={cfg.reload} />
        <Versions cfg={cfg.data} onSaved={cfg.reload} />
        <RawConfig cfg={cfg.data} onSaved={cfg.reload} />
      </>}
      <Admins />
    </Page>
  );
}

function Payments({ cfg, onSaved }: { cfg: Record<string, ConfigRow>; onSaved: () => void }) {
  const [mode, setMode] = useState(String(cfg["payments.mode"]?.value ?? "play"));
  const [fee, setFee] = useState(Number(cfg["payments.store_fee_percent"]?.value ?? 15));
  const [plans, setPlans] = useState<Plans>((cfg["plans"]?.value as Plans) ?? {});
  const [referrals, setReferrals] = useState(cfg["referrals.enabled"]?.value !== false);
  const { busy, run } = useAction();
  const save = () => run(async () => {
    const was = String(cfg["payments.mode"]?.value ?? "play");
    if (mode === "test" && was !== "test" && !confirm("Turn test payments ON? Every phone gets a fake checkout and anyone can unlock Pro for free until you turn it off.")) return;
    await saveConfig({ "payments.mode": mode, "payments.store_fee_percent": fee, plans, "referrals.enabled": referrals }); onSaved();
  });
  const setPlan = (k: string, f: string, v: unknown) => setPlans({ ...plans, [k]: { ...plans[k], [f]: v } });
  return (
    <div className="card stack">
      <h2>Payments & plans</h2>
      <div className="grid2">
        <div className={"pay-mode " + (mode === "test" ? "test" : "live")}>
          <div>
            <b>Test payments</b>
            <div className="small muted">{mode === "test"
              ? "ON: the app shows a fake checkout. Nothing is charged and anyone can unlock Pro for free."
              : "OFF: the app uses real Google Play payments (UPI, Google Pay, cards)."}</div>
          </div>
          <label className="switch" aria-label="Test payments">
            <input type="checkbox" checked={mode === "test"} onChange={(e) => setMode(e.target.checked ? "test" : "play")} />
            <span />
          </label>
        </div>
        <Field label="Google Play fee %" hint="15% for subscriptions; used to work out net income"><input type="number" min={0} max={50} value={fee} onChange={(e) => setFee(Number(e.target.value))} /></Field>
      </div>
      <table><thead><tr><th>Plan</th><th>Shown</th><th className="num">Price (₹)</th><th className="num">Months</th></tr></thead>
        <tbody>{Object.entries(plans).map(([k, p]) => (
          <tr key={k}><td>{k.replace("_", " ")}</td>
            <td><input type="checkbox" checked={p.enabled !== false} onChange={(e) => setPlan(k, "enabled", e.target.checked)} aria-label={`Show ${k}`} /></td>
            <td className="num"><input type="number" min={0} value={p.price_inr} onChange={(e) => setPlan(k, "price_inr", Number(e.target.value))} style={{ width: 100 }} aria-label={`${k} price`} /></td>
            <td className="num">{p.months}</td></tr>
        ))}</tbody></table>
      <p className="muted small">In test mode the app shows these prices. With Google Play, the price comes from Play Console (change it there too); hiding a plan here hides it in the app either way.</p>
      <label className="row"><input type="checkbox" checked={referrals} onChange={(e) => setReferrals(e.target.checked)} /> Gym referral codes enabled in the app</label>
      <div><button onClick={save} disabled={busy}>Save payments</button></div>
    </div>
  );
}

function AnnouncementCard({ cfg, onSaved }: { cfg: Record<string, ConfigRow>; onSaved: () => void }) {
  const [a, setA] = useState<Announcement>({ ...{ enabled: false, title: "", message: "", url: "" }, ...(cfg["announcement"]?.value as Partial<Announcement> | undefined) });
  const { busy, run } = useAction();
  return (
    <div className="card stack">
      <h2>Announcement banner</h2>
      <label className="row"><input type="checkbox" checked={a.enabled} onChange={(e) => setA({ ...a, enabled: e.target.checked })} /> Show on the app's home screen</label>
      <Field label="Title"><input value={a.title} onChange={(e) => setA({ ...a, title: e.target.value })} maxLength={80} /></Field>
      <Field label="Message"><textarea rows={2} value={a.message} onChange={(e) => setA({ ...a, message: e.target.value })} maxLength={400} style={{ fontFamily: "inherit", fontSize: 14 }} /></Field>
      <Field label="Link (optional, https://)"><input value={a.url} onChange={(e) => setA({ ...a, url: e.target.value })} /></Field>
      <div><button disabled={busy} onClick={() => run(async () => { await saveConfig({ announcement: a }); onSaved(); })}>Save announcement</button></div>
    </div>
  );
}

function Versions({ cfg, onSaved }: { cfg: Record<string, ConfigRow>; onSaved: () => void }) {
  const [min, setMin] = useState(Number(cfg["app.min_version_code"]?.value ?? 1));
  const [latest, setLatest] = useState(Number(cfg["app.latest_version_code"]?.value ?? 1));
  const { busy, run } = useAction();
  return (
    <div className="card stack">
      <h2>App versions</h2>
      <div className="grid2">
        <Field label="Minimum version code" hint="Older installs must update before using the app"><input type="number" min={1} value={min} onChange={(e) => setMin(Number(e.target.value))} /></Field>
        <Field label="Latest version code" hint="Older installs see a gentle 'update available' hint"><input type="number" min={1} value={latest} onChange={(e) => setLatest(Number(e.target.value))} /></Field>
      </div>
      <div><button disabled={busy} onClick={() => run(async () => { await saveConfig({ "app.min_version_code": min, "app.latest_version_code": latest }); onSaved(); })}>Save versions</button></div>
    </div>
  );
}

function RawConfig({ cfg, onSaved }: { cfg: Record<string, ConfigRow>; onSaved: () => void }) {
  const [open, setOpen] = useState<string | null>(null);
  const [text, setText] = useState("");
  const [newKey, setNewKey] = useState("");
  const { busy, run } = useAction();
  const edit = (k: string) => { setOpen(k); setText(JSON.stringify(cfg[k]?.value ?? null, null, 2)); };
  return (
    <div className="card stack">
      <h2>All settings (advanced)</h2>
      <p className="muted small">Raw JSON for every key. "app" keys are sent to the phone; "server" keys stay on the server.</p>
      <table><thead><tr><th>Key</th><th>Value</th><th>Seen by</th><th>Changed</th><th></th></tr></thead>
        <tbody>{Object.values(cfg).map((r) => (
          <tr key={r.key}><td><code>{r.key}</code><div className="muted small">{r.description}</div></td>
            <td className="small" style={{ maxWidth: 320, overflow: "hidden", textOverflow: "ellipsis" }}>{JSON.stringify(r.value)}</td>
            <td>{r.is_public ? <Badge tone="info">app</Badge> : <Badge>server</Badge>}</td><td className="small">{dateTime(r.updated_at)}</td>
            <td><button className="ghost small" onClick={() => edit(r.key)}>Edit</button></td></tr>
        ))}</tbody></table>
      <div className="row"><input placeholder="new.key (sent to the app)" value={newKey} onChange={(e) => setNewKey(e.target.value)} style={{ width: 240 }} />
        <button className="ghost" disabled={!newKey.trim()} onClick={() => { setOpen(newKey.trim()); setText("true"); }}>Add key</button></div>
      {open && (
        <div className="stack">
          <b><code>{open}</code></b>
          <textarea rows={8} value={text} onChange={(e) => setText(e.target.value)} />
          <div className="row">
            <button disabled={busy} onClick={() => run(async () => {
              let v: unknown; try { v = JSON.parse(text); } catch { throw new Error("Not valid JSON"); }
              if (cfg[open]) await saveConfig({ [open]: v });
              else must(await supabase.from("app_config").insert({ key: open, value: v, is_public: true }));
              setOpen(null); setNewKey(""); onSaved();
            })}>Save</button>
            <button className="ghost" onClick={() => setOpen(null)}>Cancel</button>
          </div>
        </div>
      )}
    </div>
  );
}

function Admins() {
  const { data, error } = useLoad(async () => must(await supabase.from("admins").select("user_id,email,created_at")) as { user_id: string; email: string; created_at: string }[]);
  return (
    <div className="card stack">
      <h2>Console access</h2>
      <Status error={error} loading={false} />
      <p className="muted small">Only these accounts can open this console. To add someone, insert their user ID into <code>public.admins</code> in the Supabase SQL editor.</p>
      <table><tbody>{(data ?? []).map((a) => <tr key={a.user_id}><td>{a.email}</td><td className="muted small">since {dateTime(a.created_at)}</td></tr>)}</tbody></table>
    </div>
  );
}
