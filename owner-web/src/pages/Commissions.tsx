import { useState } from "react";
import { must, supabase } from "../supabase";
import { useGymFilter } from "../gymFilter";
import { Badge, date, downloadCsv, Field, inr, Modal, Page, Status, useAction, useLoad } from "../ui";
import { planText } from "./Gyms";

type Plan = { id?: string; name: string; kind: string; value: number; applies_to: string; months: number | null; on_net: boolean; active: boolean; notes: string | null };
type Commission = { id: string; amount_inr: number; status: string; is_test: boolean; created_at: string; gym_id: string;
  gyms: { name: string } | null; payments: { plan: string | null; amount_inr: number; provider: string } | null };
type Payout = { id: string; amount_inr: number; method: string | null; reference: string | null; paid_on: string; notes: string | null; gyms: { name: string } | null };

export default function Commissions() {
  const [status, setStatus] = useState("open");
  const { filter: gymFilter } = useGymFilter();
  const [plan, setPlan] = useState<Plan | null>(null);
  const [payGym, setPayGym] = useState<{ id: string; name: string; due: number; upi: string | null } | null>(null);
  const plans = useLoad(async () => must(await supabase.from("commission_plans").select("*").order("created_at")) as Plan[]);
  const list = useLoad(async () => {
    let q = supabase.from("commissions").select("id,amount_inr,status,is_test,created_at,gym_id,gyms(name),payments(plan,amount_inr,provider)").order("created_at", { ascending: false }).limit(500);
    if (gymFilter !== "all" && gymFilter !== "direct") q = q.eq("gym_id", gymFilter);
    if (status === "open") q = q.in("status", ["pending", "approved"]);
    else if (status !== "all") q = q.eq("status", status);
    return must(await q) as unknown as Commission[];
  }, [status, gymFilter]);
  const payouts = useLoad(async () => must(await supabase.from("payouts").select("id,amount_inr,method,reference,paid_on,notes,gyms(name)").order("paid_on", { ascending: false }).limit(200)) as unknown as Payout[]);
  const due = useLoad(async () => must(await supabase.from("gym_stats").select("id,name,commission_due_inr").gt("commission_due_inr", 0).order("commission_due_inr", { ascending: false })) as { id: string; name: string; commission_due_inr: number }[]);
  const { busy, run } = useAction();
  const reloadAll = () => { list.reload(); payouts.reload(); due.reload(); };

  const setOne = (id: string, s: string) => run(async () => { must(await supabase.from("commissions").update({ status: s }).eq("id", id)); reloadAll(); });

  return (
    <Page title="Commission rules" help={{ what: "The rules for how much gyms earn (for example 20% of each payment), and the full history of every commission and payout.", steps: ["Most months you only need “Pay gyms” in the menu. Use this page to change the rules or fix an entry."] }}>
      <section className="stack">
        <div className="page-head"><h2>Commission plans</h2><button onClick={() => setPlan({ name: "", kind: "percent", value: 20, applies_to: "all_payments", months: null, on_net: true, active: true, notes: null })}>New plan</button></div>
        <Status error={plans.error} loading={plans.loading} />
        <div className="table-wrap"><table>
          <thead><tr><th>Plan</th><th>Rule</th><th>Base</th><th>Status</th><th></th></tr></thead>
          <tbody>{(plans.data ?? []).map((p) => (
            <tr key={p.id}><td>{p.name}</td><td>{planText(p as never)}</td><td>{p.kind === "percent" ? (p.on_net ? "after Play fee" : "full price") : "fixed"}</td>
              <td>{p.active ? <Badge tone="good">active</Badge> : <Badge>off</Badge>}</td>
              <td><button className="ghost small" onClick={() => setPlan(p)}>Edit</button></td></tr>
          ))}</tbody>
        </table></div>
      </section>

      <section className="stack">
        <h2>Owed to gyms</h2>
        {(due.data ?? []).length === 0 ? <p className="muted">Nothing owed right now.</p> : (
          <div className="table-wrap"><table><thead><tr><th>Gym</th><th className="num">Due</th><th></th></tr></thead>
            <tbody>{due.data!.map((g) => <tr key={g.id}><td>{g.name}</td><td className="num">{inr(g.commission_due_inr)}</td>
              <td><button className="small" onClick={async () => {
                const gym = must(await supabase.from("gyms").select("upi_id").eq("id", g.id).single()) as { upi_id: string | null };
                setPayGym({ id: g.id, name: g.name, due: Number(g.commission_due_inr), upi: gym.upi_id });
              }}>Record payout</button></td></tr>)}</tbody></table></div>
        )}
      </section>

      <section className="stack">
        <div className="page-head"><h2>Commission entries</h2>
          <div className="row">
            <select value={status} onChange={(e) => setStatus(e.target.value)} aria-label="Status">
              <option value="open">Pending & approved</option><option value="paid">Paid</option><option value="void">Void</option><option value="all">All</option>
            </select>
            <button className="ghost" onClick={() => downloadCsv("commissions.csv", (list.data ?? []).map((c) => ({ date: c.created_at, gym: c.gyms?.name, amount: c.amount_inr, status: c.status, test: c.is_test })))}>Export CSV</button>
          </div></div>
        <Status error={list.error} loading={list.loading} />
        <div className="table-wrap"><table>
          <thead><tr><th>Date</th><th>Gym</th><th>Payment</th><th className="num">Commission</th><th>Status</th><th></th></tr></thead>
          <tbody>{(list.data ?? []).map((c) => (
            <tr key={c.id}><td>{date(c.created_at)}</td><td>{c.gyms?.name}</td>
              <td>{c.payments ? `${c.payments.plan ?? "?"} · ${inr(c.payments.amount_inr)} · ${c.payments.provider}` : "—"}</td>
              <td className="num">{inr(c.amount_inr, 2)}</td>
              <td className="row">{c.status === "paid" ? <Badge tone="good">paid</Badge> : c.status === "void" ? <Badge>void</Badge> : c.status === "approved" ? <Badge tone="info">approved</Badge> : <Badge tone="warn">pending</Badge>}{c.is_test && <Badge>test</Badge>}</td>
              <td className="row">
                {c.status === "pending" && <button className="ghost small" disabled={busy} onClick={() => setOne(c.id, "approved")}>Approve</button>}
                {(c.status === "pending" || c.status === "approved") && <button className="ghost small" disabled={busy} onClick={() => setOne(c.id, "void")}>Void</button>}
              </td></tr>
          ))}</tbody>
        </table></div>
      </section>

      <section className="stack">
        <h2>Payout history</h2>
        <div className="table-wrap"><table><thead><tr><th>Date</th><th>Gym</th><th className="num">Amount</th><th>Method</th><th>Reference</th><th>Notes</th></tr></thead>
          <tbody>{(payouts.data ?? []).map((p) => <tr key={p.id}><td>{date(p.paid_on)}</td><td>{p.gyms?.name}</td><td className="num">{inr(p.amount_inr, 2)}</td><td>{p.method ?? "—"}</td><td>{p.reference ?? "—"}</td><td>{p.notes ?? ""}</td></tr>)}</tbody>
        </table></div>
      </section>

      {plan && <PlanEditor plan={plan} onClose={() => setPlan(null)} onSaved={() => { setPlan(null); plans.reload(); }} />}
      {payGym && <PayoutDialog gym={payGym} onClose={() => setPayGym(null)} onSaved={() => { setPayGym(null); reloadAll(); }} />}
    </Page>
  );
}

function PlanEditor({ plan, onClose, onSaved }: { plan: Plan; onClose: () => void; onSaved: () => void }) {
  const [p, setP] = useState(plan);
  const { busy, run } = useAction();
  const save = () => run(async () => {
    if (!p.name.trim()) throw new Error("Name is required");
    const row = { ...p, value: Number(p.value), months: p.applies_to === "first_months" ? Number(p.months || 12) : null };
    if (row.id) must(await supabase.from("commission_plans").update(row).eq("id", row.id));
    else must(await supabase.from("commission_plans").insert(row));
    onSaved();
  });
  return (
    <Modal title={p.id ? "Edit commission plan" : "New commission plan"} onClose={onClose}>
      <Field label="Name"><input value={p.name} onChange={(e) => setP({ ...p, name: e.target.value })} placeholder="e.g. Standard 20%" /></Field>
      <div className="grid2">
        <Field label="Type"><select value={p.kind} onChange={(e) => setP({ ...p, kind: e.target.value })}><option value="percent">Percent of payment</option><option value="flat">Fixed ₹ per payment</option></select></Field>
        <Field label={p.kind === "percent" ? "Percent" : "Amount (₹)"}><input type="number" min={0} step="0.5" value={p.value} onChange={(e) => setP({ ...p, value: Number(e.target.value) })} /></Field>
        <Field label="Applies to">
          <select value={p.applies_to} onChange={(e) => setP({ ...p, applies_to: e.target.value })}>
            <option value="all_payments">Every payment (lifetime)</option><option value="first_payment">First payment only</option><option value="first_months">Payments in the first N months</option>
          </select>
        </Field>
        {p.applies_to === "first_months" && <Field label="Months"><input type="number" min={1} value={p.months ?? 12} onChange={(e) => setP({ ...p, months: Number(e.target.value) })} /></Field>}
      </div>
      {p.kind === "percent" && <label className="row"><input type="checkbox" checked={p.on_net} onChange={(e) => setP({ ...p, on_net: e.target.checked })} /> Calculate after Google Play's fee (recommended)</label>}
      <label className="row"><input type="checkbox" checked={p.active} onChange={(e) => setP({ ...p, active: e.target.checked })} /> Active</label>
      <Field label="Notes"><textarea rows={2} value={p.notes ?? ""} onChange={(e) => setP({ ...p, notes: e.target.value || null })} /></Field>
      <p className="muted small">Changes apply to new payments. Existing commission entries keep their amounts.</p>
      <div className="row"><button onClick={save} disabled={busy}>Save</button><button className="ghost" onClick={onClose}>Cancel</button></div>
    </Modal>
  );
}

function PayoutDialog({ gym, onClose, onSaved }: { gym: { id: string; name: string; due: number; upi: string | null }; onClose: () => void; onSaved: () => void }) {
  const [amount, setAmount] = useState(gym.due);
  const [method, setMethod] = useState("UPI");
  const [ref, setRef] = useState("");
  const [day, setDay] = useState(new Date().toISOString().slice(0, 10));
  const [notes, setNotes] = useState("");
  const { busy, run } = useAction();
  const save = () => run(async () => {
    must(await supabase.rpc("record_payout", { p_gym: gym.id, p_amount: amount, p_method: method, p_reference: ref || null, p_paid_on: day, p_notes: notes || null }));
    onSaved();
  });
  return (
    <Modal title={`Pay ${gym.name}`} onClose={onClose}>
      <p className="muted">Owed: {inr(gym.due, 2)}{gym.upi && <> · UPI <code>{gym.upi}</code></>}. Send the money yourself (UPI/bank), then record it here. Commissions are marked paid oldest first, up to this amount.</p>
      <div className="grid2">
        <Field label="Amount (₹)"><input type="number" min={0} step="0.01" value={amount} onChange={(e) => setAmount(Number(e.target.value))} /></Field>
        <Field label="Paid on"><input type="date" value={day} onChange={(e) => setDay(e.target.value)} /></Field>
        <Field label="Method"><select value={method} onChange={(e) => setMethod(e.target.value)}><option>UPI</option><option>Bank transfer</option><option>Cash</option><option>Other</option></select></Field>
        <Field label="Reference (UTR)"><input value={ref} onChange={(e) => setRef(e.target.value)} /></Field>
      </div>
      <Field label="Notes"><input value={notes} onChange={(e) => setNotes(e.target.value)} /></Field>
      <p className="muted small">The dashboard already counts gym commissions as a cost, so don't add payouts under Expenses too.</p>
      <div className="row"><button onClick={save} disabled={busy || amount <= 0}>Record payout</button><button className="ghost" onClick={onClose}>Cancel</button></div>
    </Modal>
  );
}
