import { useState } from "react";
import { must, supabase } from "../supabase";
import { Badge, BarList, downloadCsv, Page, Segmented, Stat, Status, useLoad } from "../ui";

type Row = { tool: string; users: number; opens: number; logs: number; sharing_installs: number };

/** Every feature the app has, so features nobody opened still show up (as 0). Keep in step with Tools.kt. */
const ALL_TOOLS: Record<string, string> = {
  food_search: "Search & log food", snap: "Snap a meal", barcode: "Barcode scanner", combos: "Saved combos", meal_plan: "7-day meal plan",
  grocery: "Grocery list", recipes: "Recipe library", my_recipes: "My recipes", ai_recipe: "AI recipe creator", insights: "Nutrition insights",
  targets: "Calorie & macro targets", train: "Train", coach_workout: "Coach pick", exercises: "Exercise library", plans: "Workout plans",
  plan_builder: "AI plan builder", history: "Workout history", records: "Personal records", hyrox: "HYROX race sim", activity: "Steps & cardio",
  weight: "Weight", measurements: "Body measurements", photos: "Progress photos", compare: "Before & after", reports: "Reports", goals: "Fitness goals",
  water: "Water", sleep: "Sleep", supplements: "Supplements", medications: "Medicines", recovery: "Recovery & readiness", fasting: "Fasting",
  biomarkers: "Vitals & blood tests", medical_id: "Medical ID", breathwork: "Breathing & stretching", cycle: "Cycle tracker",
  watch: "Watch & Health Connect", coach_chat: "AI coach", challenges: "Challenges & habits", care: "Health & first aid",
  activity_log: "Activity log", guide: "How to use the app", profile: "Profile", settings: "Settings", reminders: "Reminders",
  account: "Account & sync", pro: "FITDECODED Pro", ai_settings: "AI features", backup: "Backup & restore", privacy: "Privacy & delete data", about: "About",
};
const label = (t: string) => ALL_TOOLS[t] ?? t.replace(/_/g, " ");

/**
 * Feature usage: which features people open and log with, and which they never find. Only installs whose user
 * turned on "Share usage analytics" in the app send these counts (feature names and counts, no health data).
 */
export default function Usage() {
  const [days, setDays] = useState(7);
  const { data, error, loading, reload } = useLoad(async () =>
    must(await supabase.rpc("feature_usage_report", { p_days: days })) as Row[], [days]);
  const rows = data ?? [];
  const installs = rows[0]?.sharing_installs ?? 0;
  const byTool = new Map(rows.map((r) => [r.tool, r]));
  const all = [...new Set([...Object.keys(ALL_TOOLS), ...rows.map((r) => r.tool)])]
    .map((t) => byTool.get(t) ?? { tool: t, users: 0, opens: 0, logs: 0, sharing_installs: installs })
    .sort((a, b) => b.users - a.users || b.opens - a.opens);
  const pct = (n: number) => (installs ? Math.round((n / installs) * 100) : 0);
  const hidden = all.filter((r) => pct(r.users) < 10 && !["about", "privacy", "backup", "account", "guide", "pro", "ai_settings"].includes(r.tool));
  const totalOpens = rows.reduce((a, r) => a + Number(r.opens), 0);
  const totalLogs = rows.reduce((a, r) => a + Number(r.logs), 0);
  const tried = installs ? Math.round(rows.reduce((a, r) => a + Number(r.users), 0) / installs) : 0;

  return (
    <Page title="Popular features" sub="Which features people find and use, and which stay hidden" help={{ what: "Only from people who agreed to share usage. Shows what people actually use, so you know what to improve or make easier to find.", steps: ["“Hardly anyone finds these” lists features to promote or simplify."] }}
      actions={<>
        <Segmented label="Period" value={days} onChange={setDays} options={[{ value: 1, label: "Today" }, { value: 7, label: "7 days" }, { value: 30, label: "30 days" }]} />
        <button className="ghost" onClick={() => downloadCsv(`feature-usage-${days}d.csv`, all.map((r) => ({ feature: label(r.tool), id: r.tool, users: r.users, users_pct: pct(r.users), opens: r.opens, one_tap_logs: r.logs })))}>Export CSV</button>
        <button className="ghost" onClick={reload}>Refresh</button>
      </>}>
      <p className="muted">Only from installs whose user turned on <b>Share usage analytics</b> in the app (off by default). Feature names and counts only, never health data.</p>
      <Status error={error} loading={loading && !data} />
      <div className="stats">
        <Stat icon="users" label="Installs sharing usage" value={installs.toLocaleString("en-IN")} sub={`Active in the last ${days === 1 ? "day" : `${days} days`}`} />
        <Stat icon="activity" label="Page opens" value={totalOpens.toLocaleString("en-IN")} sub={installs ? `${(totalOpens / installs).toFixed(1)} per install` : "–"} />
        <Stat icon="star" label="One-tap logs" value={totalLogs.toLocaleString("en-IN")} sub="Logged from the + button" />
        <Stat icon="dashboard" iconTone="warn" label="Features tried per install" value={`${tried} of ${Object.keys(ALL_TOOLS).length}`} sub={`${hidden.length} features used by under 10%`} />
      </div>

      <div className="grid2">
        <section className="card">
          <h2>Most used</h2>
          {rows.length === 0 ? <p className="muted">No usage shared in this period yet.</p>
            : <BarList rows={all.filter((r) => r.users > 0).slice(0, 15).map((r) => [label(r.tool), Number(r.users)] as [string, number])} fmt={(n) => `${n} installs`} />}
        </section>
        <section className="card">
          <h2>Hardly anyone finds these</h2>
          <p className="muted small">Used by under 10% of sharing installs. The app's Discover card and “New to you” list suggest them.</p>
          <div className="table-wrap">
            <table>
              <tbody>
                {hidden.slice(0, 12).map((r) => (
                  <tr key={r.tool}><td>{label(r.tool)}</td><td className="num"><Badge tone={r.users === 0 ? "bad" : "warn"}>{pct(r.users)}%</Badge></td></tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      </div>

      <section className="card">
        <h2>Every feature</h2>
        <div className="table-wrap">
          <table>
            <thead><tr><th>Feature</th><th className="num">Installs</th><th className="num">% of sharing</th><th className="num">Opens</th><th className="num">One-tap logs</th></tr></thead>
            <tbody>
              {all.map((r) => (
                <tr key={r.tool}>
                  <td>{label(r.tool)} <span className="muted small">{r.tool}</span></td>
                  <td className="num">{r.users}</td>
                  <td className="num">{pct(r.users)}%</td>
                  <td className="num">{Number(r.opens).toLocaleString("en-IN")}</td>
                  <td className="num">{Number(r.logs).toLocaleString("en-IN")}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>
    </Page>
  );
}
