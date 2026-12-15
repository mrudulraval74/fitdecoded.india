import { useEffect, useState } from "react";
import { must, supabase } from "../supabase";
import { loadConfig, saveConfig } from "../config";
import { daysAgo, Field, inr, Page, Stat, Status, useAction, useLoad } from "../ui";
import { BarChart } from "../Chart";

type Summary = {
  by_feature: { feature: string; requests: number; input_tokens: number; output_tokens: number; cost_inr: number; errors: number; avg_ms: number }[];
  by_model: { model: string; requests: number; cost_inr: number }[];
  top_devices: { device_id: string; requests: number; cost_inr: number }[];
  today_total: number; month_cost_inr: number;
};
const FEATURES: Record<string, string> = { food_photo: "Meal photo recognition", food_text: "Typed food estimates", coach: "AI coach chat", recipes: "AI recipes", body_photo: "Body photo analysis" };

type Report = { id: number; created_at: string; device_id: string | null; feature: string; reason: string; note: string | null; ai_text: string | null; app_version: string | null; status: string };
const REASONS: Record<string, string> = { offensive: "Offensive", unsafe: "Unsafe advice", wrong: "Wrong / misleading", other: "Other" };

/** AI answers users flagged in the app (Play AI-generated content policy). Review, then mark as reviewed. */
function AiReports() {
  const [all, setAll] = useState(false);
  const list = useLoad(async () => {
    let q = supabase.from("ai_reports").select("*").order("created_at", { ascending: false }).limit(100);
    if (!all) q = q.eq("status", "open");
    return must(await q) as Report[];
  }, [all]);
  const { busy, run } = useAction();
  const rows = list.data ?? [];
  return (
    <div className="card stack">
      <div className="page-head"><h2>Reported AI answers</h2>
        <label className="row small"><input type="checkbox" checked={all} onChange={(e) => setAll(e.target.checked)} /> Show reviewed too</label></div>
      <Status error={list.error} loading={list.loading} />
      {rows.length === 0 && !list.loading && <p className="muted small">No {all ? "" : "open "}reports.</p>}
      {rows.map((r) => (
        <div key={r.id} className="card" style={{ margin: 0 }}>
          <div className="row small">
            <b>{REASONS[r.reason] ?? r.reason}</b><span className="muted">· {FEATURES[r.feature] ?? r.feature} · {new Date(r.created_at).toLocaleString("en-IN")} · app {r.app_version ?? "?"} · install {r.device_id?.slice(0, 8) ?? "—"}</span>
          </div>
          {r.note && <p className="small">“{r.note}”</p>}
          {r.ai_text && <pre className="small" style={{ whiteSpace: "pre-wrap", maxHeight: 200, overflow: "auto" }}>{r.ai_text}</pre>}
          {r.status === "open" && <button className="ghost" disabled={busy} onClick={() => run(async () => { must(await supabase.from("ai_reports").update({ status: "reviewed" }).eq("id", r.id)); list.reload(); })}>Mark reviewed</button>}
        </div>
      ))}
      <p className="muted small">If an answer is harmful, adjust the AI model or switch the feature off in AI settings below.</p>
    </div>
  );
}

export default function Ai() {
  const [range, setRange] = useState(30);
  const sum = useLoad(async () => must(await supabase.rpc("admin_ai_summary", { p_from: daysAgo(range - 1), p_to: new Date().toISOString().slice(0, 10) })) as Summary, [range]);
  const daily = useLoad(async () => (must(await supabase.rpc("admin_dashboard", { p_from: daysAgo(range - 1), p_to: new Date().toISOString().slice(0, 10), p_include_test: true })) as { daily: { day: string; ai_requests: number; ai_cost: number }[] }).daily, [range]);
  const cfg = useLoad(loadConfig);
  const errors = useLoad(async () => must(await supabase.from("ai_usage").select("created_at,feature,model,error").eq("ok", false).order("created_at", { ascending: false }).limit(10)) as { created_at: string; feature: string; model: string; error: string | null }[]);
  const s = sum.data;

  return (
    <Page title="AI usage & configuration" actions={
      <select value={range} onChange={(e) => setRange(Number(e.target.value))} aria-label="Date range">
        <option value={7}>Last 7 days</option><option value={30}>Last 30 days</option><option value={90}>Last 90 days</option>
      </select>}>
      <Status error={sum.error ?? cfg.error} loading={sum.loading && !s} />
      {s && <div className="stats">
        <Stat label="Requests today" value={s.today_total} sub={`limit ${String(cfg.data?.["ai.daily_global_limit"]?.value ?? "—")} per day`} />
        <Stat label="AI cost this month" value={inr(s.month_cost_inr, 2)} sub={`budget ${inr(Number(cfg.data?.["ai.monthly_budget_inr"]?.value ?? 0))}`} />
        <Stat label="Requests in range" value={s.by_feature.reduce((a, b) => a + Number(b.requests), 0)} />
        <Stat label="Cost in range" value={inr(s.by_feature.reduce((a, b) => a + Number(b.cost_inr), 0), 2)} />
      </div>}
      {daily.data && <BarChart title="AI requests per day" data={daily.data} series={[{ key: "ai_requests", label: "Requests", color: "var(--series-1)" }]} height={170} />}
      {(errors.data ?? []).length > 0 && (
        <div className="card"><h3>Recent AI errors</h3>
          <table><tbody>{errors.data!.map((e, i) => <tr key={i}><td className="small">{new Date(e.created_at).toLocaleString("en-IN")}</td><td>{e.feature}</td><td className="small">{e.model}</td><td style={{ whiteSpace: "normal" }}>{e.error}</td></tr>)}</tbody></table>
        </div>
      )}
      <AiReports />
      {cfg.data && <AiSettings cfg={cfg.data} onSaved={cfg.reload} />}
      {s && <div className="grid2">
        <div className="card"><h3>By feature</h3><table><thead><tr><th>Feature</th><th className="num">Requests</th><th className="num">Tokens in/out</th><th className="num">Cost</th><th className="num">Errors</th><th className="num">Avg time</th></tr></thead>
          <tbody>{s.by_feature.map((f) => <tr key={f.feature}><td>{FEATURES[f.feature] ?? f.feature}</td><td className="num">{f.requests}</td>
            <td className="num">{Number(f.input_tokens).toLocaleString("en-IN")} / {Number(f.output_tokens).toLocaleString("en-IN")}</td><td className="num">{inr(f.cost_inr, 2)}</td>
            <td className="num">{f.errors}</td><td className="num">{f.avg_ms ? (f.avg_ms / 1000).toFixed(1) + " s" : "—"}</td></tr>)}</tbody></table></div>
        <div className="card"><h3>By model</h3><table><tbody>{s.by_model.map((m) => <tr key={m.model}><td>{m.model}</td><td className="num">{m.requests}</td><td className="num">{inr(m.cost_inr, 2)}</td></tr>)}</tbody></table>
          <h3 style={{ marginTop: 16 }}>Heaviest installs</h3>
          <table><tbody>{s.top_devices.map((d) => <tr key={d.device_id ?? "none"}><td className="small">{d.device_id?.slice(0, 8) ?? "deleted"}</td><td className="num">{d.requests}</td><td className="num">{inr(d.cost_inr, 2)}</td></tr>)}</tbody></table>
          <p className="muted small">Set a per-install limit or block an install from Users & installs.</p></div>
      </div>}
    </Page>
  );
}

function AiSettings({ cfg, onSaved }: { cfg: Record<string, { value: unknown }>; onSaved: () => void }) {
  const v = (k: string) => cfg[k]?.value;
  const [enabled, setEnabled] = useState(v("ai.enabled") !== false);
  const [model, setModel] = useState(String(v("ai.model") ?? "gemini-3.5-flash"));
  const [fallbacks, setFallbacks] = useState(((v("ai.fallback_models") as string[]) ?? []).join(", "));
  const [free, setFree] = useState(Number(v("ai.daily_limit_free") ?? 10));
  const [pro, setPro] = useState(Number(v("ai.daily_limit_pro") ?? 100));
  const [global, setGlobal] = useState(Number(v("ai.daily_global_limit") ?? 5000));
  const [budget, setBudget] = useState(Number(v("ai.monthly_budget_inr") ?? 0));
  const [features, setFeatures] = useState<Record<string, boolean>>((v("ai.features") as Record<string, boolean>) ?? {});
  const [prices, setPrices] = useState(JSON.stringify(v("ai.prices_usd_per_million") ?? {}, null, 1));
  const [fx, setFx] = useState(Number(v("fx.usd_inr") ?? 84));
  const { busy, run } = useAction();
  const [saved, setSaved] = useState(false);
  useEffect(() => { if (saved) { const t = setTimeout(() => setSaved(false), 2500); return () => clearTimeout(t); } }, [saved]);

  const save = () => run(async () => {
    let p: unknown;
    try { p = JSON.parse(prices); } catch { throw new Error("Prices must be valid JSON"); }
    await saveConfig({
      "ai.enabled": enabled, "ai.model": model.trim(), "ai.fallback_models": fallbacks.split(",").map((s) => s.trim()).filter(Boolean),
      "ai.daily_limit_free": free, "ai.daily_limit_pro": pro, "ai.daily_global_limit": global, "ai.monthly_budget_inr": budget,
      "ai.features": features, "ai.prices_usd_per_million": p, "fx.usd_inr": fx,
    });
    setSaved(true); onSaved();
  });

  return (
    <div className="card stack">
      <div className="page-head"><h2>AI settings</h2><span className="muted small">Applied by the server instantly; the app picks up on/off switches on its next sync.</span></div>
      <label className="row"><input type="checkbox" checked={enabled} onChange={(e) => setEnabled(e.target.checked)} /><b>Cloud AI on</b> (off = every AI feature in the app says it's paused)</label>
      <div className="row">{Object.entries(FEATURES).map(([k, label]) => (
        <label key={k} className="row small" style={{ marginRight: 12 }}><input type="checkbox" checked={features[k] !== false} onChange={(e) => setFeatures({ ...features, [k]: e.target.checked })} />{label}</label>
      ))}</div>
      <div className="grid2">
        <Field label="Gemini model" hint="e.g. gemini-3.5-flash"><input value={model} onChange={(e) => setModel(e.target.value)} /></Field>
        <Field label="Fallback models (comma separated)"><input value={fallbacks} onChange={(e) => setFallbacks(e.target.value)} /></Field>
        <Field label="Daily requests per free user"><input type="number" min={0} value={free} onChange={(e) => setFree(Number(e.target.value))} /></Field>
        <Field label="Daily requests per Pro user"><input type="number" min={0} value={pro} onChange={(e) => setPro(Number(e.target.value))} /></Field>
        <Field label="Daily requests, everyone together" hint="0 = no limit"><input type="number" min={0} value={global} onChange={(e) => setGlobal(Number(e.target.value))} /></Field>
        <Field label="Monthly AI budget (₹)" hint="AI pauses for everyone once reached. 0 = no cap"><input type="number" min={0} value={budget} onChange={(e) => setBudget(Number(e.target.value))} /></Field>
        <Field label="USD → INR rate"><input type="number" min={1} step="0.1" value={fx} onChange={(e) => setFx(Number(e.target.value))} /></Field>
      </div>
      <Field label="Prices per 1M tokens (USD), per model or 'default'" hint='{"default":{"input":0.30,"output":2.50}}'>
        <textarea rows={4} value={prices} onChange={(e) => setPrices(e.target.value)} />
      </Field>
      <p className="muted small">The Gemini API key is stored as a Supabase secret (GEMINI_API_KEY), never on this page or in the app. Change it with <code>supabase secrets set GEMINI_API_KEY=…</code>.</p>
      <div className="row"><button onClick={save} disabled={busy}>Save AI settings</button>{saved && <span className="muted">Saved ✓</span>}</div>
    </div>
  );
}
