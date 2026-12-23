import { useMemo, useState } from "react";
import { must, supabase } from "../supabase";
import { Badge, dateTime, Field, Modal, Page, Status, useAction, useLoad } from "../ui";

type Issue = {
  id: number; device_id: string; category: string; page: string; title: string; description: string;
  expected_behavior: string | null; reproduction_steps: string | null; app_version: string | null;
  version_code: number | null; device_model: string | null; android_sdk: number | null; locale: string | null;
  status: "open" | "in_progress" | "resolved" | "closed"; owner_note: string | null; created_at: string;
};

const statusTone = (status: Issue["status"]) => status === "resolved" ? "good" : status === "closed" ? "info" : status === "in_progress" ? "warn" : "bad";

export default function Issues() {
  const [filter, setFilter] = useState("open");
  const [selected, setSelected] = useState<Issue | null>(null);
  const [status, setStatus] = useState<Issue["status"]>("open");
  const [note, setNote] = useState("");
  const { data, error, loading, reload } = useLoad(async () =>
    must(await supabase.from("issue_reports").select("*").order("created_at", { ascending: false }).limit(500)) as Issue[], []);
  const rows = useMemo(() => (data ?? []).filter((i) => filter === "all" || i.status === filter), [data, filter]);
  const { busy, run } = useAction();

  const openIssue = (issue: Issue) => { setSelected(issue); setStatus(issue.status); setNote(issue.owner_note ?? ""); };
  const save = async () => {
    if (!selected) return;
    const ok = await run(async () => {
      must(await supabase.from("issue_reports").update({ status, owner_note: note.trim() || null, updated_at: new Date().toISOString() }).eq("id", selected.id));
      await reload();
    });
    if (ok) setSelected(null);
  };

  return (
    <Page title="User problems" sub="Bugs and feedback people sent from the app" help={{ what: "When someone taps “Report a problem” in the app, it arrives here with the screen they were on and their phone model.", steps: ["Click a report to read it, then set it to “in progress”, “resolved” or “closed” and add a note.", "“open” means nobody has looked at it yet."] }} actions={<button className="ghost" onClick={reload}>Refresh</button>}>
      <p className="muted">Reports include the page, app version, Android version, phone model and anonymous install ID. They do not include health logs or photos.</p>
      <div className="toolbar">
        <select value={filter} onChange={(e) => setFilter(e.target.value)} aria-label="Filter reports">
          <option value="open">Open</option><option value="in_progress">In progress</option><option value="resolved">Resolved</option><option value="closed">Closed</option><option value="all">All statuses</option>
        </select>
        <span className="muted">{rows.length} reports shown · latest 500 total</span>
      </div>
      <Status error={error} loading={loading && !data} />
      {!loading && !error && rows.length === 0 && <div className="card">No reports in this status.</div>}
      <div className="table-wrap"><table>
        <thead><tr><th>Issue</th><th>Type</th><th>Page</th><th>Status</th><th>Version · phone</th><th>Submitted</th></tr></thead>
        <tbody>{rows.map((issue) => (
          <tr key={issue.id} className="click" onClick={() => openIssue(issue)}>
            <td><strong>{issue.title}</strong><div className="muted small">{issue.description.slice(0, 130)}{issue.description.length > 130 ? "…" : ""}</div></td>
            <td>{issue.category}</td><td><code>{issue.page}</code></td>
            <td><Badge tone={statusTone(issue.status)}>{issue.status.replace("_", " ")}</Badge></td>
            <td>{issue.app_version ?? "?"} · {issue.device_model ?? "?"}</td><td>{dateTime(issue.created_at)}</td>
          </tr>
        ))}</tbody>
      </table></div>
      {selected && <Modal title={`Issue #${selected.id} · ${selected.title}`} onClose={() => setSelected(null)}>
        <p className="muted small">{dateTime(selected.created_at)} · {selected.category} · <code>{selected.page}</code></p>
        <p><strong>What happened</strong><br />{selected.description}</p>
        {selected.expected_behavior && <p><strong>Expected</strong><br />{selected.expected_behavior}</p>}
        {selected.reproduction_steps && <p><strong>Steps to reproduce</strong><br /><span style={{ whiteSpace: "pre-wrap" }}>{selected.reproduction_steps}</span></p>}
        <p className="muted small">App {selected.app_version ?? "?"} (build {selected.version_code ?? "?"}) · Android API {selected.android_sdk ?? "?"} · {selected.device_model ?? "?"} · {selected.locale ?? "?"} · install {selected.device_id.slice(0, 8)}</p>
        <Field label="Status"><select value={status} onChange={(e) => setStatus(e.target.value as Issue["status"])}>
          <option value="open">Open</option><option value="in_progress">In progress</option><option value="resolved">Resolved</option><option value="closed">Closed</option>
        </select></Field>
        <Field label="Internal note"><textarea rows={3} maxLength={2000} value={note} onChange={(e) => setNote(e.target.value)} /></Field>
        <button disabled={busy} onClick={save}>{busy ? "Saving…" : "Save report"}</button>
      </Modal>}
    </Page>
  );
}
