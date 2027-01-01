import { useEffect, useState } from "react";
import QRCode from "qrcode";
import { fetchAll, must, supabase } from "../supabase";
import { useGymFilter } from "../gymFilter";
import { Badge, Field, inr, Modal, Page, Segmented, Stat, Status, useAction, useLoad } from "../ui";

type Gym = { id: string; name: string; upi_id: string | null; active: boolean };
type Com = { id: string; gym_id: string; amount_inr: number; status: string; is_test: boolean; created_at: string; payments: { paid_at: string; amount_inr: number } | null };
export type Row = { gym: Gym; payments: number; revenue: number; earned: number; unpaid: number; unpaidIds: string[]; paid: number; members: number };

const monthKey = (iso: string) => iso.slice(0, 7);
const monthName = (key: string) => new Date(key + "-01T00:00:00").toLocaleDateString("en-IN", { month: "long", year: "numeric" });
const lastMonths = (n: number) => [...Array(n)].map((_, i) => { const d = new Date(); d.setDate(1); d.setMonth(d.getMonth() - i); return d.toISOString().slice(0, 7); });

/** One row per gym for the chosen month: what it earned, what's still unpaid, and a one-click UPI payout. */
export default function Payouts() {
  const months = lastMonths(12);
  // Default to last month: that's the one you usually settle at the start of a month.
  const [month, setMonth] = useState(months[1]);
  const [view, setView] = useState<"due" | "all">("due");
  const [pay, setPay] = useState<Row | null>(null);
  const { data, error, loading, reload } = useLoad(async () => {
    const start = month + "-01", end = new Date(new Date(start).setMonth(new Date(start).getMonth() + 1)).toISOString().slice(0, 10);
    const [gyms, coms, members] = await Promise.all([
      supabase.from("gyms").select("id,name,upi_id,active").order("name"),
      fetchAll<Com>((a, b) => supabase.from("commissions").select("id,gym_id,amount_inr,status,is_test,created_at,payments(paid_at,amount_inr)")
        .neq("status", "void").eq("is_test", false).gte("created_at", start).lt("created_at", end).order("id").range(a, b)),
      fetchAll<{ gym_id: string }>((a, b) => supabase.from("devices").select("gym_id").not("gym_id", "is", null).gte("referred_at", start).lt("referred_at", end).order("id").range(a, b)),
    ]);
    const g = must(gyms) as Gym[], c = coms, m = members;
    return g.map((gym): Row => {
      const mine = c.filter((x) => x.gym_id === gym.id);
      const unpaid = mine.filter((x) => x.status === "pending" || x.status === "approved");
      return {
        gym, payments: mine.length, revenue: mine.reduce((a, x) => a + Number(x.payments?.amount_inr ?? 0), 0),
        earned: mine.reduce((a, x) => a + Number(x.amount_inr), 0),
        unpaid: unpaid.reduce((a, x) => a + Number(x.amount_inr), 0), unpaidIds: unpaid.map((x) => x.id),
        paid: mine.filter((x) => x.status === "paid").reduce((a, x) => a + Number(x.amount_inr), 0),
        members: m.filter((x) => x.gym_id === gym.id).length,
      };
    }).sort((a, b) => b.unpaid - a.unpaid || b.earned - a.earned);
  }, [month]);

  const { filter: gymFilter } = useGymFilter();
  const all = (data ?? []).filter((r) => gymFilter === "all" || gymFilter === "direct" || r.gym.id === gymFilter);
  const rows = view === "due" ? all.filter((r) => r.unpaid > 0) : all;
  const totalDue = all.reduce((a, r) => a + r.unpaid, 0);
  const totalEarned = all.reduce((a, r) => a + r.earned, 0);

  return (
    <Page title="Pay gyms" help={{ what: "What each gym earned from its members in the chosen month, and how much you still owe it.", steps: ["Pick the month at the top right (it starts on last month).", "Click “Pay ₹…” next to a gym: scan the UPI QR code with your phone and pay, then confirm here.", "Change how much gyms earn under “More (advanced) › Commission rules”."] }} sub={`Commission each gym earned in ${monthName(month)}, and one-click UPI payouts`} actions={
      <select value={month} onChange={(e) => setMonth(e.target.value)} aria-label="Month">
        {months.map((m) => <option key={m} value={m}>{monthName(m)}</option>)}
      </select>}>
      <Status error={error} loading={loading && !data} />
      {data && <>
        <div className="stats">
          <Stat icon="wallet" iconTone={totalDue > 0 ? "warn" : "good"} label={`Still to pay · ${monthName(month)}`} value={inr(totalDue, 2)} sub={`${all.filter((r) => r.unpaid > 0).length} gyms waiting`} />
          <Stat icon="handshake" label="Commission earned" value={inr(totalEarned, 2)} sub={`${all.reduce((a, r) => a + r.payments, 0)} member payments`} />
          <Stat icon="income" iconTone="good" label="Already paid" value={inr(all.reduce((a, r) => a + r.paid, 0), 2)} />
          <Stat icon="users" label="New gym members" value={all.reduce((a, r) => a + r.members, 0)} sub="joined with a gym code this month" />
        </div>
        <div className="toolbar">
          <Segmented label="Show" value={view} onChange={setView} options={[{ value: "due", label: "To pay" }, { value: "all", label: "All gyms" }]} />
          <span className="muted small">Test payments are never included.</span>
        </div>
        {rows.length === 0 ? <div className="card muted">{view === "due" ? `Nothing left to pay for ${monthName(month)}. 🎉` : "No gyms yet."}</div> : (
          <div className="table-wrap"><table className="stacked">
            <thead><tr><th>Gym</th><th className="num">New members</th><th className="num">Payments</th><th className="num">Revenue</th><th className="num">Earned</th><th>Status</th><th className="num">To pay</th><th></th></tr></thead>
            <tbody>{rows.map((r) => (
              <tr key={r.gym.id}>
                <td><b>{r.gym.name}</b>{!r.gym.active && <> <Badge tone="warn">inactive</Badge></>}<div className="small muted">{r.gym.upi_id ? `UPI ${r.gym.upi_id}` : "No UPI ID saved"}</div></td>
                <td data-label="New members" className="num">{r.members}</td>
                <td data-label="Payments" className="num">{r.payments}</td>
                <td data-label="Revenue" className="num">{inr(r.revenue)}</td>
                <td data-label="Earned" className="num">{inr(r.earned, 2)}</td>
                <td data-label="Status">{r.earned === 0 ? <Badge>no earnings</Badge> : r.unpaid === 0 ? <Badge tone="good">✓ paid</Badge> : r.paid > 0 ? <Badge tone="info">part paid</Badge> : <Badge tone="warn">due</Badge>}</td>
                <td data-label="To pay" className="num"><b>{inr(r.unpaid, 2)}</b></td>
                <td className="act">{r.unpaid > 0 && <button className="small" onClick={() => setPay(r)}>Pay {inr(r.unpaid, Number.isInteger(r.unpaid) ? 0 : 2)}</button>}</td>
              </tr>
            ))}</tbody>
          </table></div>
        )}
      </>}
      {pay && <PayDialog row={pay} month={month} onClose={() => setPay(null)} onDone={() => { setPay(null); reload(); }} />}
    </Page>
  );
}

export function PayDialog({ row, month, onClose, onDone }: { row: Row; month: string; onClose: () => void; onDone: () => void }) {
  const [qr, setQr] = useState<string | null>(null);
  const [ref, setRef] = useState("");
  const { busy, run } = useAction();
  const amount = Math.round(row.unpaid * 100) / 100;
  const note = `FitDecoded commission ${monthName(month)}`;
  const upi = row.gym.upi_id
    ? `upi://pay?pa=${encodeURIComponent(row.gym.upi_id)}&pn=${encodeURIComponent(row.gym.name)}&am=${amount.toFixed(2)}&cu=INR&tn=${encodeURIComponent(note)}`
    : null;
  useEffect(() => { if (upi) QRCode.toDataURL(upi, { width: 220, margin: 1 }).then(setQr); }, [upi]);

  // Records the payout and marks exactly this month's unpaid commissions as paid. If marking fails, the payout is removed again.
  const markPaid = () => run(async () => {
    const p = must(await supabase.from("payouts").insert({
      gym_id: row.gym.id, amount_inr: amount, method: "UPI", reference: ref.trim() || null,
      paid_on: new Date().toISOString().slice(0, 10), notes: note,
    }).select("id").single()) as { id: string };
    // In groups, because the IDs travel in the web address and a busy gym has hundreds a month.
    for (let i = 0; i < row.unpaidIds.length; i += 100) {
      const upd = await supabase.from("commissions").update({ status: "paid", payout_id: p.id }).in("id", row.unpaidIds.slice(i, i + 100));
      if (upd.error) {
        await supabase.from("commissions").update({ status: "pending", payout_id: null }).eq("payout_id", p.id);
        await supabase.from("payouts").delete().eq("id", p.id);
        throw new Error(upd.error.message);
      }
    }
    await supabase.from("admin_audit").insert({ action: "payout", table_name: "payouts", row_id: p.id, detail: { gym: row.gym.id, amount, month } });
    onDone();
  });

  return (
    <Modal title={`Pay ${row.gym.name}`} onClose={onClose}>
      <div className="pay-amount">{inr(amount, 2)}<span>commission for {monthName(month)} · {row.unpaidIds.length} payments</span></div>
      {upi ? (
        <div className="pay-box">
          {qr && <img src={qr} alt={`UPI QR code to pay ${row.gym.name}`} width={180} height={180} />}
          <div className="stack">
            <b>1. Send the money</b>
            <span className="muted small">Scan with any UPI app (GPay, PhonePe, Paytm). The amount and note are filled in. On a phone, tap the button instead.</span>
            <a className="btn-link" href={upi}>Open UPI app</a>
            <span className="small">UPI ID <code>{row.gym.upi_id}</code> <button className="ghost small" onClick={() => navigator.clipboard.writeText(row.gym.upi_id!)}>Copy</button></span>
          </div>
        </div>
      ) : <div className="alert error">This gym has no UPI ID saved. Add one on the Gyms page (Edit), or pay by bank and mark it paid below.</div>}
      <b>2. Mark it as paid</b>
      <Field label="UPI reference / UTR (optional)" hint="Shown in the payout history so you can match it with your bank statement.">
        <input value={ref} onChange={(e) => setRef(e.target.value)} placeholder="e.g. 4123 5678 9012" />
      </Field>
      <div className="row">
        <button onClick={markPaid} disabled={busy}>{busy ? "Saving…" : `Mark ${inr(amount, 2)} as paid`}</button>
        <button className="ghost" onClick={onClose}>Cancel</button>
      </div>
      <p className="muted small">Only this month's commissions are marked paid. The dashboard already counts commissions as a cost, so don't add this under Expenses.</p>
    </Modal>
  );
}
