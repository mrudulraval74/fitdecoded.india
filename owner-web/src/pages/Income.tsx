import { useState } from "react";
import { fetchAll, must, supabase } from "../supabase";
import { byGym, useGymFilter } from "../gymFilter";
import { RefundDialog } from "./Refunds";
import { Badge, date, daysAgo, downloadCsv, Field, inr, Modal, Page, Stat, Status, useAction, useLoad } from "../ui";

type Payment = { id: string; paid_at: string; provider: string; plan: string | null; amount_inr: number; store_fee_inr: number; net_inr: number;
  status: string; is_test: boolean; verified: boolean; order_id: string | null; device_id: string | null; notes: string | null; gyms: { name: string } | null };

export default function Income() {
  const [from, setFrom] = useState(daysAgo(29));
  const [to, setTo] = useState(new Date().toISOString().slice(0, 10));
  const [test, setTest] = useState(false);
  const [adding, setAdding] = useState(false);
  const { filter: gymFilter } = useGymFilter();
  const { data, error, loading, reload } = useLoad(async () => {
    return fetchAll<Payment>((a, b) => {
      let q = byGym(supabase.from("payments").select("id,paid_at,provider,plan,amount_inr,store_fee_inr,net_inr,status,is_test,verified,order_id,device_id,notes,gyms(name)")
      , gymFilter).gte("paid_at", from).lte("paid_at", to + "T23:59:59").order("paid_at", { ascending: false }).order("id").range(a, b);
      if (!test) q = q.eq("is_test", false);
      return q;
    });
  }, [from, to, test, gymFilter]);
  const { busy, run } = useAction();
  const paid = (data ?? []).filter((p) => p.status === "paid");
  const sum = (k: "amount_inr" | "store_fee_inr" | "net_inr") => paid.reduce((s, p) => s + Number(p[k]), 0);

  const [refunding, setRefunding] = useState<Payment | null>(null);

  return (
    <Page title="Money in" help={{ what: "Every payment people made for Pro. “Net” is what you keep after Google's fee.", steps: ["Test payments are left out unless you tick “Show test payments”.", "Use “Add manual income” for money received outside the app."] }} actions={<>
      <button className="ghost" onClick={() => downloadCsv("income.csv", (data ?? []).map(({ gyms, ...p }) => ({ ...p, gym: gyms?.name })))}>Export CSV</button>
      <button onClick={() => setAdding(true)}>Add manual income</button>
    </>}>
      <div className="toolbar">
        <input type="date" value={from} onChange={(e) => setFrom(e.target.value)} aria-label="From" />
        <span className="muted">to</span>
        <input type="date" value={to} onChange={(e) => setTo(e.target.value)} aria-label="To" />
        <label className="row small"><input type="checkbox" checked={test} onChange={(e) => setTest(e.target.checked)} />Show test payments</label>
      </div>
      <div className="stats">
        <Stat label="Customers paid" value={inr(sum("amount_inr"))} sub={`${paid.length} payments`} />
        <Stat label="Google Play fees" value={inr(sum("store_fee_inr"))} />
        <Stat label="Net income" value={inr(sum("net_inr"))} tone="good" />
      </div>
      <Status error={error} loading={loading} />
      <div className="table-wrap"><table>
        <thead><tr><th>Date</th><th>Plan</th><th>Via</th><th>Gym</th><th className="num">Paid</th><th className="num">Fee</th><th className="num">Net</th><th>Status</th><th>Order</th><th></th></tr></thead>
        <tbody>{(data ?? []).map((p) => (
          <tr key={p.id}>
            <td>{date(p.paid_at)}</td><td>{p.plan?.replace("_", " ") ?? "—"}</td>
            <td className="row">{p.provider.replace("_", " ")}{p.is_test && <Badge>test</Badge>}{p.provider === "google_play" && !p.verified && <Badge tone="warn">unverified</Badge>}</td>
            <td>{p.gyms?.name ?? "—"}</td>
            <td className="num">{inr(p.amount_inr)}</td><td className="num">{inr(p.store_fee_inr, 2)}</td><td className="num">{inr(p.net_inr, 2)}</td>
            <td>{p.status === "paid" ? <Badge tone="good">paid</Badge> : <Badge tone="warn">{p.status}</Badge>}</td>
            <td className="muted small">{p.order_id?.slice(0, 22) ?? ""}</td>
            <td>{p.status === "paid" && <button className="ghost small" disabled={busy} onClick={() => setRefunding(p)}>Refund</button>}</td>
          </tr>
        ))}</tbody>
      </table></div>
      {refunding && <RefundDialog payment={refunding} onClose={() => setRefunding(null)} onDone={() => { setRefunding(null); reload(); }} />}
      {adding && <ManualIncome onClose={() => setAdding(false)} onSaved={() => { setAdding(false); reload(); }} />}
    </Page>
  );
}

function ManualIncome({ onClose, onSaved }: { onClose: () => void; onSaved: () => void }) {
  const [amount, setAmount] = useState(0);
  const [day, setDay] = useState(new Date().toISOString().slice(0, 10));
  const [plan, setPlan] = useState("");
  const [notes, setNotes] = useState("");
  const { busy, run } = useAction();
  const save = () => run(async () => {
    must(await supabase.from("payments").insert({ provider: "manual", amount_inr: amount, plan: plan || null, paid_at: new Date(day + "T12:00:00").toISOString(), notes: notes || null, order_id: "manual-" + crypto.randomUUID() }));
    onSaved();
  });
  return (
    <Modal title="Add manual income" onClose={onClose}>
      <p className="muted">For money received outside the app (sponsorship, a gym deal paid in cash, etc.).</p>
      <div className="grid2">
        <Field label="Amount (₹)"><input type="number" min={0} value={amount} onChange={(e) => setAmount(Number(e.target.value))} /></Field>
        <Field label="Date"><input type="date" value={day} onChange={(e) => setDay(e.target.value)} /></Field>
        <Field label="Plan (optional)"><select value={plan} onChange={(e) => setPlan(e.target.value)}><option value="">—</option><option value="monthly">monthly</option><option value="quarterly">quarterly</option><option value="half_yearly">half yearly</option><option value="yearly">yearly</option></select></Field>
      </div>
      <Field label="Notes"><input value={notes} onChange={(e) => setNotes(e.target.value)} /></Field>
      <div className="row"><button onClick={save} disabled={busy || amount <= 0}>Save</button><button className="ghost" onClick={onClose}>Cancel</button></div>
    </Modal>
  );
}
