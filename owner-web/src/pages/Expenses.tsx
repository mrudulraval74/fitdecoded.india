import { useState } from "react";
import { must, supabase } from "../supabase";
import { daysAgo, date, downloadCsv, Field, inr, Modal, Page, Stat, Status, useAction, useLoad } from "../ui";

type Expense = { id?: string; category: string; description: string | null; vendor: string | null; amount_inr: number; spent_on: string; recurring: string };
const CATEGORIES = ["hosting", "supabase", "ai", "play_console", "domain", "marketing", "design", "salary", "software", "tax", "other"];

export default function Expenses() {
  const [from, setFrom] = useState(daysAgo(89));
  const [to, setTo] = useState(new Date().toISOString().slice(0, 10));
  const [edit, setEdit] = useState<Expense | null>(null);
  const { data, error, loading, reload } = useLoad(async () =>
    must(await supabase.from("expenses").select("*").gte("spent_on", from).lte("spent_on", to).order("spent_on", { ascending: false })) as Expense[], [from, to]);
  const ai = useLoad(async () => {
    // Added up by the server: a busy month has far more than the 1,000 rows one request may return.
    const r = must(await supabase.rpc("admin_dashboard", { p_from: from, p_to: to, p_include_test: false })) as { ai_cost: number };
    return Number(r.ai_cost);
  }, [from, to]);
  const total = (data ?? []).reduce((s, e) => s + Number(e.amount_inr), 0);
  const byCat = Object.entries((data ?? []).reduce<Record<string, number>>((m, e) => { m[e.category] = (m[e.category] ?? 0) + Number(e.amount_inr); return m; }, {})).sort((a, b) => b[1] - a[1]);

  return (
    <Page title="Money out" help={{ what: "Your business costs, such as hosting, Play Console and marketing. The AI cost is added automatically.", steps: ["Add each bill with “Add expense” so profit on Home is correct."] }} actions={<>
      <button className="ghost" onClick={() => downloadCsv("expenses.csv", data ?? [])}>Export CSV</button>
      <button onClick={() => setEdit({ category: "hosting", description: null, vendor: null, amount_inr: 0, spent_on: new Date().toISOString().slice(0, 10), recurring: "none" })}>Add expense</button>
    </>}>
      <div className="toolbar">
        <input type="date" value={from} onChange={(e) => setFrom(e.target.value)} aria-label="From" /><span className="muted">to</span>
        <input type="date" value={to} onChange={(e) => setTo(e.target.value)} aria-label="To" />
      </div>
      <div className="stats">
        <Stat label="Expenses entered" value={inr(total)} sub={`${data?.length ?? 0} entries`} />
        <Stat label="AI cost (automatic)" value={inr(ai.data ?? 0, 2)} sub="Estimated from Gemini token use" />
        <Stat label="Total spend" value={inr(total + (ai.data ?? 0))} />
        {byCat.slice(0, 3).map(([c, v]) => <Stat key={c} label={c.replace("_", " ")} value={inr(v)} />)}
      </div>
      <p className="muted small">Repeating bills aren't added by themselves: Home reminds you when one is due, then press “Repeat now” here once you've paid it.</p>
      <Status error={error} loading={loading} />
      <div className="table-wrap"><table>
        <thead><tr><th>Date</th><th>Category</th><th>Description</th><th>Vendor</th><th>Repeats</th><th className="num">Amount</th><th></th></tr></thead>
        <tbody>{(data ?? []).map((e) => (
          <tr key={e.id}><td>{date(e.spent_on)}</td><td>{e.category.replace("_", " ")}</td><td>{e.description ?? ""}</td><td>{e.vendor ?? ""}</td>
            <td>{e.recurring === "none" ? "—" : e.recurring}</td><td className="num">{inr(e.amount_inr, 2)}</td>
            <td className="row"><button className="ghost small" onClick={() => setEdit(e)}>Edit</button>
              {e.recurring !== "none" && <button className="ghost small" onClick={() => setEdit({ ...e, id: undefined, spent_on: new Date().toISOString().slice(0, 10) })}>Repeat now</button>}</td></tr>
        ))}</tbody>
      </table></div>
      {edit && <ExpenseEditor e={edit} onClose={() => setEdit(null)} onSaved={() => { setEdit(null); reload(); }} />}
    </Page>
  );
}

function ExpenseEditor({ e, onClose, onSaved }: { e: Expense; onClose: () => void; onSaved: () => void }) {
  const [x, setX] = useState(e);
  const { busy, run } = useAction();
  const save = () => run(async () => {
    const row = { ...x, amount_inr: Number(x.amount_inr) };
    if (row.id) must(await supabase.from("expenses").update(row).eq("id", row.id)); else must(await supabase.from("expenses").insert(row));
    onSaved();
  });
  const del = () => confirm("Delete this expense?") && run(async () => { must(await supabase.from("expenses").delete().eq("id", x.id!)); onSaved(); });
  return (
    <Modal title={x.id ? "Edit expense" : "Add expense"} onClose={onClose}>
      <div className="grid2">
        <Field label="Category"><select value={x.category} onChange={(ev) => setX({ ...x, category: ev.target.value })}>{CATEGORIES.map((c) => <option key={c} value={c}>{c.replace("_", " ")}</option>)}</select></Field>
        <Field label="Amount (₹)"><input type="number" min={0} step="0.01" value={x.amount_inr} onChange={(ev) => setX({ ...x, amount_inr: Number(ev.target.value) })} /></Field>
        <Field label="Date"><input type="date" value={x.spent_on} onChange={(ev) => setX({ ...x, spent_on: ev.target.value })} /></Field>
        <Field label="Repeats"><select value={x.recurring} onChange={(ev) => setX({ ...x, recurring: ev.target.value })}><option value="none">No</option><option value="monthly">Monthly</option><option value="yearly">Yearly</option></select></Field>
        <Field label="Vendor"><input value={x.vendor ?? ""} onChange={(ev) => setX({ ...x, vendor: ev.target.value || null })} /></Field>
      </div>
      <Field label="Description"><input value={x.description ?? ""} onChange={(ev) => setX({ ...x, description: ev.target.value || null })} /></Field>
      <div className="row"><button onClick={save} disabled={busy}>Save</button><button className="ghost" onClick={onClose}>Cancel</button>
        {x.id && <button className="danger" style={{ marginLeft: "auto" }} onClick={del} disabled={busy}>Delete</button>}</div>
    </Modal>
  );
}
