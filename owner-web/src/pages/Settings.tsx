import { useState } from "react";
import { must, supabase } from "../supabase";
import { ConfigRow, loadConfig, saveConfig } from "../config";
import { Badge, dateTime, Field, Page, Status, useAction, useLoad } from "../ui";

type Announcement = { enabled: boolean; title: string; message: string; url: string };

export default function Settings() {
  const cfg = useLoad(loadConfig);
  return (
    <Page title="Settings" help={{
      what: "Switches that change how the app behaves for everyone. Phones pick up changes the next time the app is opened.",
      steps: ["After you publish a new version on Google Play, use “Tell users about a new version”.",
        "Use the banner to show a short message on everyone's home screen.",
        "Before launch, make sure Test payments is OFF."],
    }}>
      <Status error={cfg.error} loading={cfg.loading} />
      {cfg.data && <>
        <Versions cfg={cfg.data} onSaved={cfg.reload} />
        <Payments cfg={cfg.data} onSaved={cfg.reload} />
        <AnnouncementCard cfg={cfg.data} onSaved={cfg.reload} />
        <details className="advanced card">
          <summary>Advanced (for developers): every raw setting and who can open this console</summary>
          <div className="stack" style={{ paddingTop: 10 }}>
            <RawConfig cfg={cfg.data} onSaved={cfg.reload} />
            <Admins />
          </div>
        </details>
      </>}
    </Page>
  );
}

function Payments({ cfg, onSaved }: { cfg: Record<string, ConfigRow>; onSaved: () => void }) {
  const [mode, setMode] = useState(String(cfg["payments.mode"]?.value ?? "play"));
  const [fee, setFee] = useState(Number(cfg["payments.store_fee_percent"]?.value ?? 15));
  const [referrals, setReferrals] = useState(cfg["referrals.enabled"]?.value !== false);
  const [windowDays, setWindowDays] = useState(Number(cfg["referrals.window_days"]?.value ?? 30));
  const { busy, run } = useAction();
  const save = () => run(async () => {
    const was = String(cfg["payments.mode"]?.value ?? "play");
    if (mode === "test" && was !== "test" && !confirm("Turn test payments ON? Every phone gets a fake checkout and anyone can unlock Pro for free until you turn it off.")) return;
    await saveConfig({ "payments.mode": mode, "payments.store_fee_percent": fee, "referrals.enabled": referrals, "referrals.window_days": Math.max(0, Math.round(windowDays)) }); onSaved();
  });
  return (
    <div className="card stack">
      <h2>Payments</h2>
      <p className="small muted" style={{ margin: 0 }}>Keep Test payments OFF for real customers. Turn it on only while you test buying Pro yourself.</p>
      <div className="grid2">
        <div className={"pay-mode " + (mode === "test" ? "test" : "live")}>
          <div>
            <b>Test payments</b>
            <div className="small muted">{mode === "test"
              ? "ON: phones marked as Payment tester (Users › click a person) get a fake checkout and nothing is charged. Everyone else still gets real Google Play."
              : "OFF: the app uses real Google Play payments (UPI, Google Pay, cards)."}</div>
          </div>
          <label className="switch" aria-label="Test payments">
            <input type="checkbox" checked={mode === "test"} onChange={(e) => setMode(e.target.checked ? "test" : "play")} />
            <span />
          </label>
        </div>
        <Field label="Google Play fee %" hint="15% for subscriptions; used to work out net income"><input type="number" min={0} max={50} value={fee} onChange={(e) => setFee(Number(e.target.value))} /></Field>
      </div>
      <p className="small muted">Add, reprice, hide or delete plans on the <a href="#/plans">Pro prices</a> page.</p>
      <label className="row"><input type="checkbox" checked={referrals} onChange={(e) => setReferrals(e.target.checked)} /> Gym referral codes enabled in the app</label>
      <Field label="Days a new user has to enter a gym code" hint="How long after installing a member can still enter a gym code. 0 = no limit.">
        <input type="number" min={0} max={365} value={windowDays} onChange={(e) => setWindowDays(Number(e.target.value))} style={{ maxWidth: 120 }} />
      </Field>
      <div><button onClick={save} disabled={busy}>Save payments</button></div>
    </div>
  );
}

function AnnouncementCard({ cfg, onSaved }: { cfg: Record<string, ConfigRow>; onSaved: () => void }) {
  const [a, setA] = useState<Announcement>({ ...{ enabled: false, title: "", message: "", url: "" }, ...(cfg["announcement"]?.value as Partial<Announcement> | undefined) });
  const { busy, run } = useAction();
  return (
    <div className="card stack">
      <h2>Message on everyone's home screen</h2>
      <p className="small muted" style={{ margin: 0 }}>For news like “New: Hindi language” or “Diwali offer”. Untick “Show” to remove it.</p>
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
  // The newest version any phone has reported: after a Play release, this is usually the one to announce.
  const newest = useLoad(async () => {
    const r = must(await supabase.from("device_overview").select("version_code,app_version").not("version_code", "is", null)
      .order("version_code", { ascending: false }).limit(1)) as { version_code: number; app_version: string | null }[];
    return r[0] ?? null;
  });
  const n = newest.data;
  const save = (l: number, m: number) => run(async () => { await saveConfig({ "app.min_version_code": m, "app.latest_version_code": l }); onSaved(); });
  return (
    <div className="card stack">
      <h2>Tell users about a new version</h2>
      <p className="small muted" style={{ margin: 0 }}>Google Play updates phones on its own schedule. This makes the app itself show “Update available” to anyone on an older version, so they update sooner.</p>
      {n && (n.version_code > latest
        ? <div className="pay-mode test"><div><b>Version {n.app_version ?? n.version_code} (number {n.version_code}) is out</b>
            <div className="small muted">Phones are already running it, but the notice still points to number {latest}. If it's live on Google Play, tell everyone else to update.</div></div>
            <button disabled={busy} onClick={() => { setLatest(n.version_code); save(n.version_code, min); }}>Show “Update available” for {n.version_code}</button></div>
        : <div className="small" style={{ color: "var(--good)" }}>✓ The notice is up to date: newest version seen on phones is {n.app_version ?? n.version_code} (number {n.version_code}).</div>)}
      <div className="grid2">
        <Field label="Newest version number" hint="Phones on an older number see a gentle “Update available” message. Use the version code from Play Console (e.g. 48)."><input type="number" min={1} value={latest} onChange={(e) => setLatest(Number(e.target.value))} /></Field>
        <Field label="Force update below number" hint="Phones older than this can't use the app until they update. Only for serious bugs; leave at 1 normally."><input type="number" min={1} value={min} onChange={(e) => setMin(Number(e.target.value))} /></Field>
      </div>
      <div><button disabled={busy} onClick={() => {
        if (min > Number(cfg["app.min_version_code"]?.value ?? 1) && !confirm(`Force everyone below version ${min} to update before they can use the app?`)) return;
        save(latest, min);
      }}>Save</button></div>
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
