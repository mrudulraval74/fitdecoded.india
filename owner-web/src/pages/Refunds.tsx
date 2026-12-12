import { useState } from "react";
import { must, supabase } from "../supabase";
import { Badge, date, dateTime, Field, inr, Modal, Page, Segmented, Status, useAction, useLoad } from "../ui";

export type RefundPayment = { id: string; provider: string; plan: string | null; amount_inr: number; is_test: boolean; order_id: string | null; paid_at: string };

/** Calls the owner-refund function and turns its error body into a readable message. */
async function callRefund(body: Record<string, unknown>) {
  const { data, error } = await supabase.functions.invoke("owner-refund", { body });
  if (error) {
    let msg = error.message;
    const ctx = (error as { context?: Response }).context;
    if (ctx && typeof ctx.json === "function") { try { msg = (await ctx.json())?.error ?? msg; } catch { /* keep message */ } }
    throw new Error(msg);
  }
  return data as { via_google?: boolean };
}

/** Refund one payment. Real Google Play payments are refunded through Google; others only change your records. */
export function RefundDialog({ payment, requestId, onClose, onDone }: { payment: RefundPayment; requestId?: number; onClose: () => void; onDone: () => void }) {
  const [revoke, setRevoke] = useState(true);
  const { busy, run } = useAction();
  const viaGoogle = payment.provider === "google_play" && !payment.is_test;
  const go = () => run(async () => {
    const r = await callRefund({ payment_id: payment.id, revoke, ...(requestId ? { request_id: requestId } : {}) });
    alert(r.via_google ? `Refunded ${inr(payment.amount_inr)} through Google Play. The user gets the money back on the method they paid with.` : "Marked as refunded.");
    onDone();
  });
  return (
    <Modal title={`Refund ${inr(payment.amount_inr, Number.isInteger(Number(payment.amount_inr)) ? 0 : 2)}`} onClose={onClose}>
      <p className="muted">
        {payment.plan?.replace("_", " ") ?? "Payment"} · paid {date(payment.paid_at)} · {payment.provider.replace("_", " ")}
        {payment.order_id && <><br /><span className="small">{payment.order_id}</span></>}
      </p>
      {viaGoogle
        ? <p>Google Play sends the full amount back to the user's UPI, card or Google Pay. It is taken from your next Google payout, and Google returns its fee too. <b>This can't be undone.</b></p>
        : <p>{payment.is_test ? "Test payment: nothing is charged, so this only updates your records." : "This payment wasn't made through Google Play, so this only updates your records. Return the money yourself."}</p>}
      <label className="row"><input type="checkbox" checked={revoke} onChange={(e) => setRevoke(e.target.checked)} />End Pro on their phone now</label>
      <p className="small muted">{revoke ? "The subscription stops straight away." : "They keep Pro until the paid period ends; it won't renew."} Any unpaid gym commission for this payment is cancelled.</p>
      <div className="row"><button onClick={go} disabled={busy}>{busy ? "Refunding…" : viaGoogle ? "Refund through Google Play" : "Mark refunded"}</button><button className="ghost" onClick={onClose}>Cancel</button></div>
    </Modal>
  );
}

type Request = {
  id: number; device_id: string; reason: string | null; status: string; owner_note: string | null; created_at: string; decided_at: string | null;
  payments: RefundPayment | null; devices: { email: string | null; device_model: string | null } | null;
};

export default function Refunds() {
  const [show, setShow] = useState<"pending" | "all">("pending");
  const [refunding, setRefunding] = useState<Request | null>(null);
  const [declining, setDeclining] = useState<Request | null>(null);
  const { data, error, loading, reload } = useLoad(async () => {
    let q = supabase.from("refund_requests")
      .select("id,device_id,reason,status,owner_note,created_at,decided_at,payments(id,provider,plan,amount_inr,is_test,order_id,paid_at),devices(email,device_model)")
      .order("created_at", { ascending: false }).limit(500);
    if (show === "pending") q = q.eq("status", "pending");
    return must(await q) as unknown as Request[];
  }, [show]);

  return (
    <Page title="Refund requests" sub="Users ask for a refund from the app (Pro › Request a refund). Refund or decline them here.">
      <div className="toolbar">
        <Segmented value={show} onChange={setShow} options={[{ value: "pending", label: "Waiting" }, { value: "all", label: "All" }]} label="Show" />
        <span className="small muted">Within 48 hours of paying, users can also get a refund straight from Google Play; those show up in Income as refunded.</span>
      </div>
      <Status error={error} loading={loading} />
      <div className="table-wrap"><table className="stack">
        <thead><tr><th>Asked</th><th>User</th><th>Payment</th><th>Reason</th><th>Status</th><th></th></tr></thead>
        <tbody>{(data ?? []).map((r) => (
          <tr key={r.id}>
            <td data-label="Asked">{dateTime(r.created_at)}</td>
            <td data-label="User">{r.devices?.email ?? <span className="muted">{r.devices?.device_model ?? "install"} · {r.device_id.slice(0, 8)}</span>}</td>
            <td data-label="Payment">{r.payments ? <>{inr(r.payments.amount_inr)} {r.payments.plan?.replace("_", " ")} · {date(r.payments.paid_at)}{r.payments.is_test && <> <Badge>test</Badge></>}</> : "—"}</td>
            <td data-label="Reason" style={{ whiteSpace: "normal", maxWidth: 340 }}>{r.reason ?? <span className="muted">No reason given</span>}</td>
            <td data-label="Status">{r.status === "pending" ? <Badge tone="warn">waiting</Badge> : r.status === "refunded" ? <Badge tone="good">refunded</Badge> : <Badge>declined</Badge>}</td>
            <td className="act">{r.status === "pending" && <div className="row">
              {r.payments && <button className="small" onClick={() => setRefunding(r)}>Refund</button>}
              <button className="ghost small" onClick={() => setDeclining(r)}>Decline</button>
            </div>}</td>
          </tr>
        ))}</tbody>
      </table></div>
      {refunding?.payments && <RefundDialog payment={refunding.payments} requestId={refunding.id} onClose={() => setRefunding(null)} onDone={() => { setRefunding(null); reload(); }} />}
      {declining && <DeclineDialog req={declining} onClose={() => setDeclining(null)} onDone={() => { setDeclining(null); reload(); }} />}
    </Page>
  );
}

function DeclineDialog({ req, onClose, onDone }: { req: Request; onClose: () => void; onDone: () => void }) {
  const [note, setNote] = useState("");
  const { busy, run } = useAction();
  const go = () => run(async () => { await callRefund({ request_id: req.id, decline: true, note }); onDone(); });
  return (
    <Modal title="Decline refund request" onClose={onClose}>
      <Field label="Message to the user (shown in the app)" hint="Optional. For example: you've used Pro for most of the period.">
        <textarea rows={3} value={note} onChange={(e) => setNote(e.target.value)} style={{ fontFamily: "inherit", fontSize: 14 }} />
      </Field>
      <div className="row"><button onClick={go} disabled={busy}>Decline</button><button className="ghost" onClick={onClose}>Cancel</button></div>
    </Modal>
  );
}
