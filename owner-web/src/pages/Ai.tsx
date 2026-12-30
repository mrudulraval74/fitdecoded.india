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
const FEATURES: Record<string, string> = { food_photo: "Meal photo recognition", food_text: "Typed food estimates", food_web: "Internet search for foods not in the list", coach: "AI coach chat", recipes: "AI recipes", body_photo: "Body photo analysis", workout_plan: "Workout plans", scale_read: "Scale photo reading", document_scan: "Report scan", summary: "Summaries" };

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
    <Page title="AI coach" sub="How much the AI coach is used, what it costs you, and its limits." heroImage="/heroes/hero_coach_ai.webp" heroLabel="AI coach" help={{
      what: "The AI coach answers questions, reads food photos and builds plans. Each answer costs you a few paise, paid to Google.",
      steps: ["Check “AI cost this month” against your budget.", "Warnings appear here when spending gets close to the budget.", "Change limits in AI settings below. Most people only need sections 1 to 3."],
    }} actions={
      <select value={range} onChange={(e) => setRange(Number(e.target.value))} aria-label="Date range">
        <option value={7}>Last 7 days</option><option value={30}>Last 30 days</option><option value={90}>Last 90 days</option>
      </select>}>
      <Status error={sum.error ?? cfg.error} loading={sum.loading && !s} />
      {s && <div className="stats">
        <Stat label="AI questions today" value={s.today_total} sub={`limit ${String(cfg.data?.["ai.daily_global_limit"]?.value ?? "—")} per day`} icon="ai" iconTone="good" />
        <Stat label="AI cost this month" value={inr(s.month_cost_inr, 2)} sub={`budget ${inr(Number(cfg.data?.["ai.monthly_budget_inr"]?.value ?? 0))}`} icon="income" iconTone="warn" />
        <Stat label="AI questions in this period" value={s.by_feature.reduce((a, b) => a + Number(b.requests), 0)} icon="activity" />
        <Stat label="AI cost in this period" value={inr(s.by_feature.reduce((a, b) => a + Number(b.cost_inr), 0), 2)} icon="wallet" />
        <Stat label="Free repeat answers (30 days)" value={cache.data ?? "—"} sub="Answered from memory, cost ₹0" icon="dashboard" iconTone="good" />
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
      {s && <details className="advanced"><summary>Detailed AI numbers (by feature, model and phone)</summary><div className="grid2">
        <div className="card"><h3>By feature</h3><table><thead><tr><th>Feature</th><th className="num">Requests</th><th className="num">Tokens in/out</th><th className="num">Cost</th><th className="num">Errors</th><th className="num">Avg time</th></tr></thead>
          <tbody>{s.by_feature.map((f) => <tr key={f.feature}><td>{FEATURES[f.feature] ?? f.feature}</td><td className="num">{f.requests}</td>
            <td className="num">{Number(f.input_tokens).toLocaleString("en-IN")} / {Number(f.output_tokens).toLocaleString("en-IN")}</td><td className="num">{inr(f.cost_inr, 2)}</td>
            <td className="num">{f.errors}</td><td className="num">{f.avg_ms ? (f.avg_ms / 1000).toFixed(1) + " s" : "—"}</td></tr>)}</tbody></table></div>
        <div className="card"><h3>By model</h3><table><tbody>{s.by_model.map((m) => <tr key={m.model}><td>{m.model}</td><td className="num">{m.requests}</td><td className="num">{inr(m.cost_inr, 2)}</td></tr>)}</tbody></table>
          <h3 style={{ marginTop: 16 }}>Heaviest installs</h3>
          <table><tbody>{s.top_devices.map((d) => <tr key={d.device_id ?? "none"}><td className="small">{d.device_id?.slice(0, 8) ?? "deleted"}</td><td className="num">{d.requests}</td><td className="num">{inr(d.cost_inr, 2)}</td></tr>)}</tbody></table>
          <p className="muted small">Set a per-install limit or block an install from Users.</p></div>
      </div></details>}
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

  const field = (label: string, hint: string, value: number, set: (n: number) => void, step = 1) =>
    <Field label={label} hint={hint}><input type="number" min={0} step={step} value={value} onChange={(e) => set(Number(e.target.value))} /></Field>;
  return (
    <div className="card stack">
      <div className="page-head"><h2>AI settings</h2><span className="muted small">Saved changes apply straight away.</span></div>

      <h3>1 · On or off</h3>
      <label className="row"><input type="checkbox" checked={enabled} onChange={(e) => setEnabled(e.target.checked)} /><b>AI coach is on</b> &nbsp;<span className="muted small">Turn off to pause every AI feature in the app.</span></label>
      <div className="small muted">Which AI features are switched on:</div>
      <div className="row">{Object.entries(FEATURES).map(([k, label]) => (
        <label key={k} className="row small" style={{ marginRight: 12 }}><input type="checkbox" checked={features[k] !== false} onChange={(e) => setFeatures({ ...features, [k]: e.target.checked })} />{label}</label>
      ))}</div>

      <h3>2 · Your monthly spending limit</h3>
      <div className="grid2">
        {field("Monthly AI budget (₹)", "You get a warning as spending nears this. 0 = no budget.", budget, setBudget)}
        <Field label="Send warnings to (email)" hint="Warnings also always show at the top of this page."><input type="email" value={alertEmail} onChange={(e) => setAlertEmail(e.target.value)} /></Field>
        <Field label="Warn me at these % of the budget" hint="For example: 70, 90, 100"><input value={levels} onChange={(e) => setLevels(e.target.value)} /></Field>
      </div>
      <label className="row"><input type="checkbox" checked={overEconomy} onChange={(e) => setOverEconomy(e.target.checked)} />When over budget, switch everyone to the cheaper AI (AI keeps working)</label>
      <label className="row"><input type="checkbox" checked={hardStop} onChange={(e) => setHardStop(e.target.checked)} /><b>Emergency stop at budget</b> &nbsp;<span className="muted small">Pauses AI for free and trial users until next month. Paying users keep it.</span></label>

      <h3>3 · How much AI each person gets (₹ of AI cost)</h3>
      <p className="muted small">Each AI answer costs a few paise. This is how much each person can use before they're limited. Paying users who run out switch to the cheaper AI; free and trial users wait until it resets.</p>
      <div className="grid2">
        {field("Free users, per month (₹)", "", allowance.free, (n) => setAllowance({ ...allowance, free: n }), 0.5)}
        {field("Trial users, whole trial (₹)", "", allowance.trial, (n) => setAllowance({ ...allowance, trial: n }), 0.5)}
        {field("Weekly plan, per week (₹)", "", allowance.weekly, (n) => setAllowance({ ...allowance, weekly: n }), 0.5)}
        {field("Other paid plans, per month (₹)", "Yearly users get this every month.", allowance.paid, (n) => setAllowance({ ...allowance, paid: n }), 0.5)}
        {field("Free user questions per day", "Extra daily cap for free users.", free, setFree)}
        {field("Total for all free + trial users, per month (₹)", "A safety cap across everyone. 0 = no cap. Paying users aren't affected.", ceiling, setCeiling)}
      </div>

      <details className="advanced">
        <summary>Technical settings (AI models, prices, caching): only change these if you know why</summary>
        <div className="stack" style={{ paddingTop: 8 }}>
          <div className="grid2">
            <Field label="Main AI model" hint="e.g. gemini-3.1-flash-lite"><input value={model} onChange={(e) => setModel(e.target.value)} /></Field>
            <Field label="Backup models (comma separated)" hint="Used if the main model fails; keep them cheap"><input value={fallbacks} onChange={(e) => setFallbacks(e.target.value)} /></Field>
            <Field label="Better model for paying users" hint="Used while they have allowance left. Empty = never"><input value={premiumModel} onChange={(e) => setPremiumModel(e.target.value)} /></Field>
            <Field label="Features that use the better model" hint={Object.keys(FEATURES).join(", ")}><input value={premiumFeatures} onChange={(e) => setPremiumFeatures(e.target.value)} /></Field>
            {field("Questions per user per minute", "Short pause when exceeded. 0 = off", perMinute, setPerMinute)}
            {field("Questions per user per hour", "15-minute pause when exceeded. 0 = off", perHour, setPerHour)}
            {field("Total questions per day (free + trial)", "0 = no limit. Paying users are never held back", global, setGlobal)}
            {field("US dollar to rupee rate", "Used to turn Google's dollar prices into ₹", fx, setFx, 0.1)}
            <Field label="Remembered answers for" hint="Answers that are the same for everyone, e.g. food_text"><input value={cacheFeatures} onChange={(e) => setCacheFeatures(e.target.value)} /></Field>
            {field("Remember answers for (hours)", "", cacheTtl, setCacheTtl)}
          </div>
          <Field label="Max answer length per feature (tokens)" hint='{"default":2048,"workout_plan":8192}'>
            <textarea rows={3} value={caps} onChange={(e) => setCaps(e.target.value)} />
          </Field>
          <Field label="Thinking level per model" hint='minimal, low, medium or high. {"default":"low"}'>
            <textarea rows={3} value={thinking} onChange={(e) => setThinking(e.target.value)} />
          </Field>
          <Field label="Google's prices per 1M tokens (USD)" hint='See ai.google.dev/pricing. {"gemini-3.1-flash-lite":{"input":0.25,"output":1.50}}'>
            <textarea rows={4} value={prices} onChange={(e) => setPrices(e.target.value)} />
          </Field>
          <p className="muted small">The Gemini API key is kept secret on the server (GEMINI_API_KEY), never on this page or in the app.</p>
        </div>
      </details>
      <div className="row"><button onClick={save} disabled={busy}>Save AI settings</button>{saved && <span className="muted">Saved ✓</span>}</div>
    </div>
  );
}
