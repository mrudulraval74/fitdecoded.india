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
const FEATURES: Record<string, string> = { food_photo: "Meal photo recognition", food_text: "Typed food estimates", coach: "AI coach chat", recipes: "AI recipes", body_photo: "Body photo analysis", workout_plan: "Workout plans", scale_read: "Scale photo reading", document_scan: "Report scan", summary: "Summaries" };

const PRIVATE_KEYS = ["ai.hard_stop_at_budget", "ai.over_budget_economy", "ai.budget_alert_levels", "ai.alert_email", "ai.premium_model",
  "ai.premium_features", "ai.thinking_level", "ai.free_monthly_ceiling_inr", "ai.cache_features", "ai.cache_ttl_hours",
  "ai.burst_per_minute", "ai.burst_per_hour", "ai.max_output_tokens"];

type Allowance = { trial: number; free: number; weekly: number; paid: number };

type Alert = { id: number; level: number; period: string; message: string; emailed: boolean; read_at: string | null; created_at: string };

/** 70 / 90 / 100% budget alerts. AI keeps working; these say when to look at usage and model choice. */
function BudgetAlerts() {
  const list = useLoad(async () => must(await supabase.from("owner_alerts").select("*").eq("kind", "ai_budget").order("created_at", { ascending: false }).limit(12)) as Alert[]);
  const { busy, run } = useAction();
  const unread = (list.data ?? []).filter((a) => !a.read_at);
  if (!list.data?.length) return null;
  return (
    <div className="card stack" style={unread.length ? { borderColor: "var(--warning, #f5a524)" } : undefined}>
      <h3>Budget alerts {unread.length > 0 && <span className="muted small">({unread.length} new)</span>}</h3>
      {list.data.map((a) => (
        <div key={a.id} className="row" style={{ justifyContent: "space-between", opacity: a.read_at ? 0.6 : 1 }}>
          <span><b>{a.level}%</b> · {a.period} · {a.message}{a.emailed ? " (emailed)" : ""}</span>
          {!a.read_at && <button className="ghost" disabled={busy} onClick={() => run(async () => { must(await supabase.from("owner_alerts").update({ read_at: new Date().toISOString() }).eq("id", a.id)); list.reload(); })}>Mark read</button>}
        </div>
      ))}
    </div>
  );
}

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
  const cache = useLoad(async () => (must(await supabase.from("ai_usage").select("cached").gte("created_at", new Date(Date.now() - 30 * 86400000).toISOString()).eq("cached", true)) as unknown[]).length);
  const errors = useLoad(async () => must(await supabase.from("ai_usage").select("created_at,feature,model,error").eq("ok", false).order("created_at", { ascending: false }).limit(10)) as { created_at: string; feature: string; model: string; error: string | null }[]);
  const s = sum.data;

  return (
    <Page title="AI usage & configuration" sub="Monitor requests, token spend and safety controls across the app." heroImage="/heroes/hero_coach_ai.webp" heroLabel="AI CONTROL ROOM" actions={
      <select value={range} onChange={(e) => setRange(Number(e.target.value))} aria-label="Date range">
        <option value={7}>Last 7 days</option><option value={30}>Last 30 days</option><option value={90}>Last 90 days</option>
      </select>}>
      <Status error={sum.error ?? cfg.error} loading={sum.loading && !s} />
      {s && <div className="stats">
        <Stat label="Requests today" value={s.today_total} sub={`limit ${String(cfg.data?.["ai.daily_global_limit"]?.value ?? "—")} per day`} icon="ai" iconTone="good" />
        <Stat label="AI cost this month" value={inr(s.month_cost_inr, 2)} sub={`budget ${inr(Number(cfg.data?.["ai.monthly_budget_inr"]?.value ?? 0))}`} icon="income" iconTone="warn" />
        <Stat label="Requests in range" value={s.by_feature.reduce((a, b) => a + Number(b.requests), 0)} icon="activity" />
        <Stat label="Cost in range" value={inr(s.by_feature.reduce((a, b) => a + Number(b.cost_inr), 0), 2)} icon="wallet" />
        <Stat label="Answered from cache (30 days)" value={cache.data ?? "—"} sub="cost ₹0" icon="dashboard" iconTone="good" />
      </div>}
      <BudgetAlerts />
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
  const [model, setModel] = useState(String(v("ai.model") ?? "gemini-3.1-flash-lite"));
  const [fallbacks, setFallbacks] = useState(((v("ai.fallback_models") as string[]) ?? []).join(", "));
  const [free, setFree] = useState(Number(v("ai.daily_limit_free") ?? 10));
  const [allowance, setAllowance] = useState<Allowance>({ trial: 3, free: 5, weekly: 10, paid: 40, ...((v("ai.allowance_inr") as Partial<Allowance>) ?? {}) });
  const [ceiling, setCeiling] = useState(Number(v("ai.free_monthly_ceiling_inr") ?? 500));
  const [global, setGlobal] = useState(Number(v("ai.daily_global_limit") ?? 5000));
  const [budget, setBudget] = useState(Number(v("ai.monthly_budget_inr") ?? 0));
  const [features, setFeatures] = useState<Record<string, boolean>>((v("ai.features") as Record<string, boolean>) ?? {});
  const [hardStop, setHardStop] = useState(v("ai.hard_stop_at_budget") === true);
  const [overEconomy, setOverEconomy] = useState(v("ai.over_budget_economy") !== false);
  const [levels, setLevels] = useState(((v("ai.budget_alert_levels") as number[]) ?? [70, 90, 100]).join(", "));
  const [alertEmail, setAlertEmail] = useState(String(v("ai.alert_email") ?? ""));
  const [premiumModel, setPremiumModel] = useState(String(v("ai.premium_model") ?? "gemini-3.5-flash"));
  const [premiumFeatures, setPremiumFeatures] = useState(((v("ai.premium_features") as string[]) ?? ["food_photo", "workout_plan"]).join(", "));
  const [thinking, setThinking] = useState(JSON.stringify(v("ai.thinking_level") ?? { default: "low" }, null, 1));
  const [cacheFeatures, setCacheFeatures] = useState(((v("ai.cache_features") as string[]) ?? []).join(", "));
  const [cacheTtl, setCacheTtl] = useState(Number(v("ai.cache_ttl_hours") ?? 720));
  const [perMinute, setPerMinute] = useState(Number(v("ai.burst_per_minute") ?? 6));
  const [perHour, setPerHour] = useState(Number(v("ai.burst_per_hour") ?? 40));
  const [caps, setCaps] = useState(JSON.stringify(v("ai.max_output_tokens") ?? { default: 2048 }, null, 1));
  const [prices, setPrices] = useState(JSON.stringify(v("ai.prices_usd_per_million") ?? {}, null, 1));
  const [fx, setFx] = useState(Number(v("fx.usd_inr") ?? 84));
  const { busy, run } = useAction();
  const [saved, setSaved] = useState(false);
  useEffect(() => { if (saved) { const t = setTimeout(() => setSaved(false), 2500); return () => clearTimeout(t); } }, [saved]);

  const save = () => run(async () => {
    let p: unknown;
    try { p = JSON.parse(prices); } catch { throw new Error("Prices must be valid JSON"); }
    let c: unknown;
    try { c = JSON.parse(caps); } catch { throw new Error("Output token caps must be valid JSON"); }
    let t: unknown;
    try { t = JSON.parse(thinking); } catch { throw new Error("Thinking levels must be valid JSON"); }
    if (Object.values(allowance).some((n) => !(n >= 0))) throw new Error("AI allowances must be 0 or more");
    const list = (s: string) => s.split(",").map((x) => x.trim()).filter(Boolean);
    await saveConfig({
      "ai.enabled": enabled, "ai.model": model.trim(), "ai.fallback_models": fallbacks.split(",").map((s) => s.trim()).filter(Boolean),
      "ai.daily_limit_free": free, "ai.daily_global_limit": global, "ai.monthly_budget_inr": budget,
      "ai.allowance_inr": allowance, "ai.free_monthly_ceiling_inr": ceiling, "ai.thinking_level": t,
      "ai.features": features, "ai.prices_usd_per_million": p, "fx.usd_inr": fx,
      "ai.hard_stop_at_budget": hardStop, "ai.over_budget_economy": overEconomy,
      "ai.budget_alert_levels": list(levels).map(Number).filter((n) => n > 0), "ai.alert_email": alertEmail.trim(),
      "ai.premium_model": premiumModel.trim(), "ai.premium_features": list(premiumFeatures),
      "ai.cache_features": list(cacheFeatures), "ai.cache_ttl_hours": cacheTtl,
      "ai.burst_per_minute": perMinute, "ai.burst_per_hour": perHour, "ai.max_output_tokens": c,
    }, PRIVATE_KEYS);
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
        <Field label="Default model (text, chat, tips)" hint="e.g. gemini-3.1-flash-lite"><input value={model} onChange={(e) => setModel(e.target.value)} /></Field>
        <Field label="Fallback models (comma separated)" hint="Tried in order if the model above fails; keep them cheap"><input value={fallbacks} onChange={(e) => setFallbacks(e.target.value)} /></Field>
        <Field label="Daily requests per free user" hint="On top of the free ₹ allowance"><input type="number" min={0} value={free} onChange={(e) => setFree(Number(e.target.value))} /></Field>
        <Field label="Daily requests, trial and free together" hint="0 = no limit. Paid users are never held back"><input type="number" min={0} value={global} onChange={(e) => setGlobal(Number(e.target.value))} /></Field>
        <Field label="Monthly AI budget (₹)" hint="Alerts at the levels below. AI keeps working unless Hard stop is on. 0 = no budget"><input type="number" min={0} value={budget} onChange={(e) => setBudget(Number(e.target.value))} /></Field>
        <Field label="USD → INR rate"><input type="number" min={1} step="0.1" value={fx} onChange={(e) => setFx(Number(e.target.value))} /></Field>
      </div>
      <h3>AI allowance per account (₹)</h3>
      <p className="muted small">The real cost of each AI call is deducted. Paid users who run out move to the cheap model; trial and free users stop until the reset. Months and weeks follow India time.</p>
      <div className="grid2">
        <Field label="Trial (whole trial)"><input type="number" min={0} step="0.5" value={allowance.trial} onChange={(e) => setAllowance({ ...allowance, trial: Number(e.target.value) })} /></Field>
        <Field label="Free (per month)"><input type="number" min={0} step="0.5" value={allowance.free} onChange={(e) => setAllowance({ ...allowance, free: Number(e.target.value) })} /></Field>
        <Field label="Weekly plan (per week)"><input type="number" min={0} step="0.5" value={allowance.weekly} onChange={(e) => setAllowance({ ...allowance, weekly: Number(e.target.value) })} /></Field>
        <Field label="Other paid plans (per month)" hint="Yearly users get this every month"><input type="number" min={0} step="0.5" value={allowance.paid} onChange={(e) => setAllowance({ ...allowance, paid: Number(e.target.value) })} /></Field>
        <Field label="Ceiling: trial + free AI per month (₹)" hint="All trial and free users together. 0 = no ceiling. Paid users are never affected"><input type="number" min={0} value={ceiling} onChange={(e) => setCeiling(Number(e.target.value))} /></Field>
      </div>
      <h3>Budget and fair use</h3>
      <div className="grid2">
        <Field label="Alert at % of budget" hint="e.g. 70, 90, 100"><input value={levels} onChange={(e) => setLevels(e.target.value)} /></Field>
        <Field label="Alert email" hint="Needs the BREVO_API_KEY secret; alerts always show on this page"><input type="email" value={alertEmail} onChange={(e) => setAlertEmail(e.target.value)} /></Field>
        <Field label="Requests per user per minute" hint="Short cool-down when exceeded. 0 = off"><input type="number" min={0} value={perMinute} onChange={(e) => setPerMinute(Number(e.target.value))} /></Field>
        <Field label="Requests per user per hour" hint="15-minute break when exceeded. 0 = off"><input type="number" min={0} value={perHour} onChange={(e) => setPerHour(Number(e.target.value))} /></Field>
      </div>
      <label className="row"><input type="checkbox" checked={overEconomy} onChange={(e) => setOverEconomy(e.target.checked)} />Over budget: turn the better model off (everyone uses the default model; AI stays on)</label>
      <label className="row"><input type="checkbox" checked={hardStop} onChange={(e) => setHardStop(e.target.checked)} /><b>Hard stop at budget</b> (emergency only: pauses trial and free AI until next month; paid users keep the default model)</label>
      <h3>Model choice and caching</h3>
      <div className="grid2">
        <Field label="Better model (paid users only)" hint="Only while they have allowance left. Empty = never"><input value={premiumModel} onChange={(e) => setPremiumModel(e.target.value)} /></Field>
        <Field label="Features that use the better model" hint={Object.keys(FEATURES).join(", ")}><input value={premiumFeatures} onChange={(e) => setPremiumFeatures(e.target.value)} /></Field>
        <Field label="Cached features" hint="Only answers that are the same for everyone, e.g. food_text"><input value={cacheFeatures} onChange={(e) => setCacheFeatures(e.target.value)} /></Field>
        <Field label="Keep cached answers (hours)"><input type="number" min={1} value={cacheTtl} onChange={(e) => setCacheTtl(Number(e.target.value))} /></Field>
      </div>
      <Field label="Max output tokens per feature, or 'default'" hint='{"default":2048,"workout_plan":8192}'>
        <textarea rows={3} value={caps} onChange={(e) => setCaps(e.target.value)} />
      </Field>
      <Field label="Thinking level per model, or 'default'" hint='minimal, low, medium or high. Thinking is billed as output. {"default":"low","gemini-3.1-flash-lite":"minimal"}'>
        <textarea rows={3} value={thinking} onChange={(e) => setThinking(e.target.value)} />
      </Field>
      <Field label="Prices per 1M tokens (USD), per model or 'default'" hint='Paid Standard tier, output includes thinking. Check ai.google.dev/pricing. {"gemini-3.1-flash-lite":{"input":0.25,"output":1.50}}'>
        <textarea rows={4} value={prices} onChange={(e) => setPrices(e.target.value)} />
      </Field>
      <p className="muted small">The Gemini API key is stored as a Supabase secret (GEMINI_API_KEY), never on this page or in the app. Change it with <code>supabase secrets set GEMINI_API_KEY=…</code>.</p>
      <div className="row"><button onClick={save} disabled={busy}>Save AI settings</button>{saved && <span className="muted">Saved ✓</span>}</div>
    </div>
  );
}
