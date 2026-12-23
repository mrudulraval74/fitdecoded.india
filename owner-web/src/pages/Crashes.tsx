import { useState } from "react";
import { must, supabase } from "../supabase";
import { Badge, dateTime, Modal, Page, Status, useLoad } from "../ui";

type Crash = {
  id: number; device_id: string | null; app_version: string | null; version_code: number | null;
  device_model: string | null; android_sdk: number | null; report: string; created_at: string;
};

/** The first "Caused by" line (or the exception line) is the best one-line summary of a crash. */
function headline(report: string) {
  const lines = report.split("\n").map((l) => l.trim());
  const cause = [...lines].reverse().find((l) => l.startsWith("Caused by:"));
  const first = lines.find((l, i) => i > 5 && l && !l.startsWith("at ")) ?? "";
  return (cause ?? first).replace(/^Caused by:\s*/, "").slice(0, 160);
}

export default function Crashes() {
  const [open, setOpen] = useState<Crash | null>(null);
  const [version, setVersion] = useState("all");
  const { data, error, loading, reload } = useLoad(async () =>
    must(await supabase.from("crash_reports").select("*").order("created_at", { ascending: false }).limit(500)) as Crash[], []);
  const all = data ?? [];
  const versions = [...new Set(all.map((c) => c.app_version ?? "?"))];
  const rows = all.filter((c) => version === "all" || (c.app_version ?? "?") === version);
  // Group identical crashes so the most common problem is obvious.
  const groups = Object.entries(rows.reduce<Record<string, Crash[]>>((m, c) => { (m[headline(c.report)] ??= []).push(c); return m; }, {}))
    .sort((a, b) => b[1].length - a[1].length);

  return (
    <Page title="App crashes" help={{ what: "Each time the app closed by itself on someone's phone. The first line is the reason, written for a developer.", steps: ["If one crash keeps repeating, send its details to your developer (or ask Claude).", "Filter by app version to check whether a new version fixed it."] }} actions={<button className="ghost" onClick={reload}>Refresh</button>}>
      <p className="muted">Sent by users who tapped “Send report” after the app closed unexpectedly. Contains no health data.</p>
      <div className="toolbar">
        <select value={version} onChange={(e) => setVersion(e.target.value)} aria-label="App version">
          <option value="all">All versions</option>
          {versions.map((v) => <option key={v} value={v}>{v}</option>)}
        </select>
        <span className="muted">{rows.length} reports · {groups.length} distinct problems</span>
      </div>
      <Status error={error} loading={loading} />
      {!loading && !error && rows.length === 0 && <div className="card">No crash reports yet. 🎉</div>}
      <div className="table-wrap">
        <table>
          <thead><tr><th>Problem</th><th className="num">Reports</th><th>Versions</th><th>Phones</th><th>Latest</th></tr></thead>
          <tbody>
            {groups.map(([h, list]) => (
              <tr key={h} className="click" onClick={() => setOpen(list[0])}>
                <td><code>{h || "Unknown error"}</code></td>
                <td className="num">{list.length > 1 ? <Badge tone="bad">{list.length}</Badge> : 1}</td>
                <td>{[...new Set(list.map((c) => c.app_version ?? "?"))].join(", ")}</td>
                <td>{[...new Set(list.map((c) => c.device_model ?? "?"))].slice(0, 3).join(", ")}</td>
                <td>{dateTime(list[0].created_at)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      {open && (
        <Modal title={`Crash · ${open.app_version ?? "?"} · ${open.device_model ?? "?"}`} onClose={() => setOpen(null)}>
          <p className="muted small">{dateTime(open.created_at)} · Android API {open.android_sdk ?? "?"} · install {open.device_id?.slice(0, 8) ?? "unknown"}</p>
          <button className="ghost small" onClick={() => navigator.clipboard.writeText(open.report)}>Copy report</button>
          <pre style={{ whiteSpace: "pre-wrap", fontSize: 12, maxHeight: "60vh", overflow: "auto" }}>{open.report}</pre>
        </Modal>
      )}
    </Page>
  );
}
