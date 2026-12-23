import { useState } from "react";
import { must, supabase } from "../supabase";
import { Badge, dateTime, downloadCsv, Page, Segmented, Stat, Status, useLoad } from "../ui";

type Log = {
  id: number; created_at: string; function_name: string; action: string | null; device_id: string | null;
  app_version: string | null; status: number; duration_ms: number; request_id: string | null; error: string | null;
};

const tone = (s: number) => (s < 400 ? "good" : s < 500 ? "warn" : "bad") as "good" | "warn" | "bad";

/**
 * Server logs: every call to the edge functions (app-sync, ai-proxy, billing, owner tools) with its status, time
 * taken and error. The request body is never logged, so there is no health data here. Kept 30 days.
 */
export default function Logs() {
  const [onlyErrors, setOnlyErrors] = useState(false);
  const [fn, setFn] = useState("all");
  const [q, setQ] = useState("");
  const { data, error, loading, reload } = useLoad(async () => {
    let query = supabase.from("api_request_logs").select("*").order("created_at", { ascending: false }).limit(500);
    if (onlyErrors) query = query.gte("status", 400);
    if (fn !== "all") query = query.eq("function_name", fn);
    return must(await query) as Log[];
  }, [onlyErrors, fn]);
  const all = data ?? [];
  const needle = q.trim().toLowerCase();
  const rows = needle ? all.filter((r) => [r.action, r.device_id, r.request_id, r.error, r.app_version].some((v) => v?.toLowerCase().includes(needle))) : all;
  const errors = all.filter((r) => r.status >= 400).length;
  const sorted = [...all].map((r) => r.duration_ms).sort((a, b) => a - b);
  const p95 = sorted.length ? sorted[Math.min(sorted.length - 1, Math.floor(sorted.length * 0.95))] : 0;
  const ms = (n: number) => (n >= 1000 ? `${(n / 1000).toFixed(1)} s` : `${n} ms`);

  return (
    <Page title="Server logs" sub="Technical: every call to the server, how long it took and what failed" help={{ what: "A technical record for developers. You don't need this page day to day.", steps: ["If something in the app isn't working, red “error” rows here help a developer find out why."] }}
      actions={<>
        <Segmented label="Show" value={onlyErrors ? "err" : "all"} onChange={(v) => setOnlyErrors(v === "err")} options={[{ value: "all", label: "All requests" }, { value: "err", label: "Errors only" }]} />
        <button className="ghost" onClick={() => downloadCsv("server-logs.csv", rows)}>Export CSV</button>
        <button className="ghost" onClick={reload}>Refresh</button>
      </>}>
      <p className="muted">The request body is never stored, so no health data, photos or questions appear here. Kept for 30 days. The app shows the request ID to users on errors, so you can find their call.</p>
      <Status error={error} loading={loading && !data} />
      <div className="stats">
        <Stat icon="activity" label="Requests shown" value={all.length.toLocaleString("en-IN")} sub="Latest 500" />
        <Stat icon="bug" iconTone={errors ? "bad" : "good"} label="Errors" value={errors} tone={errors ? "bad" : "good"} sub={all.length ? `${Math.round((errors / all.length) * 100)}% of requests` : "–"} />
        <Stat icon="income" label="95% finish within" value={ms(p95)} sub="Time taken (p95)" />
      </div>
      <div className="toolbar">
        <select value={fn} onChange={(e) => setFn(e.target.value)} aria-label="Function">
          <option value="all">All functions</option>
          {["app-sync", "ai-proxy", "billing-webhook-google-rtdn", "owner-plans", "owner-refund"].map((f) => <option key={f} value={f}>{f}</option>)}
        </select>
        <input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Search action, install ID, request ID or error" aria-label="Search logs" style={{ minWidth: 280 }} />
        <span className="muted">{rows.length} shown</span>
      </div>
      <div className="table-wrap">
        <table>
          <thead><tr><th>Time</th><th>Status</th><th>Function · action</th><th className="num">Took</th><th>Error</th><th>Install</th><th>Version</th><th>Request ID</th></tr></thead>
          <tbody>
            {rows.map((r) => (
              <tr key={r.id}>
                <td>{dateTime(r.created_at)}</td>
                <td><Badge tone={tone(r.status)}>{r.status}</Badge></td>
                <td><code>{r.function_name}{r.action ? ` · ${r.action}` : ""}</code></td>
                <td className="num">{ms(r.duration_ms)}</td>
                <td className="small">{r.error ?? ""}</td>
                <td className="small">{r.device_id?.slice(0, 8) ?? "–"}</td>
                <td className="small">{r.app_version ?? "–"}</td>
                <td><code className="small">{r.request_id ?? ""}</code></td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      {!loading && !error && rows.length === 0 && <div className="card">{onlyErrors ? "No errors. 🎉" : "No requests logged yet."}</div>}
    </Page>
  );
}
