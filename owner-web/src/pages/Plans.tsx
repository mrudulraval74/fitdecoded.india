import { useState } from "react";
import { callFunction } from "../fn";
import { Badge, Field, inr, Modal, Page, Status, useAction, useLoad } from "../ui";

type Plan = {
  key: string; base_plan_id: string; period: string; label: string; price_inr: number | null; play_price_inr: number | null;
  play_state: string | null; in_app: boolean; shown: boolean; months: number;
};
type ListResult = { play: boolean; product_exists: boolean; plans: Plan[]; periods: Record<string, { id: string; label: string; months: number }> };

const LENGTHS: [string, string][] = [["P1W", "1 week"], ["P1M", "1 month"], ["P2M", "2 months"], ["P3M", "3 months"], ["P4M", "4 months"], ["P6M", "6 months"], ["P1Y", "1 year"]];
const lengthLabel = (p: string) => LENGTHS.find(([k]) => k === p)?.[1] ?? p;

export default function Plans() {
  const { data, error, loading, reload } = useLoad(() => callFunction<ListResult>("owner-plans", { action: "list" }));
  const [editing, setEditing] = useState<Plan | "new" | null>(null);
  const { busy, run } = useAction();
  const act = (action: "delete" | "restore", p: Plan, ask: string) => confirm(ask) && run(async () => {
    const r = await callFunction<{ message: string }>("owner-plans", { action, key: p.key });
    alert(r.message); reload();
  });
  const live = (data?.plans ?? []).filter((p) => p.in_app);
  const off = (data?.plans ?? []).filter((p) => !p.in_app);

  return (
    <Page title="Pro prices" sub="The Pro plans people can buy in the app." help={{ what: "The prices people see when they buy Pro. Changes here also update Google Play.", steps: ["Click “Edit” to change a price, or untick “Show” to hide a plan.", "“on sale” means Google Play is selling it right now.", "Google keeps about 15% of every payment."] }}
      actions={<button onClick={() => setEditing("new")} disabled={!data}>Add plan</button>}>
      <Status error={error} loading={loading} />
      {data && !data.play && <div className="pay-mode test"><div><b>Google Play isn't connected</b><div className="small muted">Changes here update the app only. Add the GOOGLE_SERVICE_ACCOUNT_JSON secret in Supabase so prices and plans also change in Google Play (see docs/SUBSCRIPTIONS.md).</div></div></div>}
      {data?.play && !data.product_exists && <div className="pay-mode test"><div><b>Create the subscription once in Play Console</b><div className="small muted">Play Console › Monetize › Subscriptions › Create subscription with product ID <code>fitdecoded_pro</code>. After that, every plan is managed from here.</div></div></div>}
      <div className="table-wrap"><table className="stacked">
        <thead><tr><th>Plan</th><th>Length</th><th className="num">Price</th><th>Google Play</th><th>In the app</th><th></th></tr></thead>
        <tbody>{live.map((p) => (
          <tr key={p.key}>
            <td><b>{p.label}</b><div className="small muted">ID {p.base_plan_id}</div></td>
            <td data-label="Length">{lengthLabel(p.period)}</td>
            <td data-label="Price" className="num"><b>{inr(p.play_price_inr ?? p.price_inr ?? 0)}</b>
              {p.play_price_inr != null && p.price_inr != null && p.play_price_inr !== p.price_inr && <div className="small muted">test price {inr(p.price_inr)}</div>}</td>
            <td data-label="Google Play">{playBadge(p, data?.play ?? false)}</td>
            <td data-label="In the app">{p.shown ? <Badge tone="good">shown</Badge> : <Badge>hidden</Badge>}</td>
            <td className="act"><div className="row">
              <button className="small" onClick={() => setEditing(p)}>Edit</button>
              <button className="ghost small" disabled={busy} onClick={() => act("delete", p, p.play_state === "ACTIVE"
                ? `Delete ${p.label}?\n\nGoogle never deletes a plan that has been on sale, so it is switched off: nobody new can buy it, and current subscribers keep it until they cancel. It disappears from the app.`
                : `Delete ${p.label}? It disappears from the app${p.play_state === "DRAFT" ? " and is deleted from Google Play" : ""}.`)}>Delete</button>
            </div></td>
          </tr>
        ))}</tbody>
      </table></div>
      {off.length > 0 && <>
        <h2>Switched off</h2>
        <div className="table-wrap"><table className="stacked">
          <thead><tr><th>Plan</th><th>Length</th><th className="num">Google price</th><th>Google Play</th><th></th></tr></thead>
          <tbody>{off.map((p) => (
            <tr key={p.key}>
              <td><b>{p.label}</b><div className="small muted">ID {p.base_plan_id}</div></td>
              <td data-label="Length">{lengthLabel(p.period)}</td>
              <td data-label="Google price" className="num">{p.play_price_inr != null ? inr(p.play_price_inr) : "—"}</td>
              <td data-label="Google Play">{playBadge(p, true)}</td>
              <td className="act"><button className="ghost small" disabled={busy} onClick={() => act("restore", p, `Switch ${p.label} back on? New users can buy it again.`)}>Turn back on</button></td>
            </tr>
          ))}</tbody>
        </table></div>
      </>}
      <p className="small muted">Google Play charges its fee (usually 15%) on every plan. A plan ID can never be reused in Google Play, so a deleted plan's ID stays taken.</p>
      {editing && data && <PlanDialog plan={editing === "new" ? null : editing} play={data.play && data.product_exists}
        onClose={() => setEditing(null)} onSaved={() => { setEditing(null); reload(); }} />}
    </Page>
  );
}

function playBadge(p: Plan, play: boolean) {
  if (!play) return <Badge>not connected</Badge>;
  if (p.play_state === "ACTIVE") return <Badge tone="good">on sale</Badge>;
  if (p.play_state === "INACTIVE") return <Badge tone="warn">switched off</Badge>;
  if (p.play_state === "DRAFT") return <Badge tone="info">draft</Badge>;
  return <Badge tone="warn">not in Play</Badge>;
}

function PlanDialog({ plan, play, onClose, onSaved }: { plan: Plan | null; play: boolean; onClose: () => void; onSaved: () => void }) {
  const [period, setPeriod] = useState(plan?.period ?? "P1M");
  const [label, setLabel] = useState(plan?.label ?? "");
  const startPrice = plan ? (plan.play_price_inr ?? plan.price_inr ?? 0) : 0;
  const [price, setPrice] = useState<number>(startPrice);
  const [shown, setShown] = useState(plan?.shown ?? true);
  const [move, setMove] = useState(false);
  const { busy, run } = useAction();
  const priceChanged = !!plan && price !== startPrice;
  const save = () => run(async () => {
    if (play && priceChanged && move && price > startPrice &&
      !confirm("Current subscribers will be asked by Google to accept the higher price. Anyone who doesn't accept loses the subscription at renewal. Continue?")) return;
    const r = await callFunction<{ message: string }>("owner-plans", { action: "save", key: plan?.key, label, period, price_inr: price, shown, move_existing: move });
    alert(r.message); onSaved();
  });
  return (
    <Modal title={plan ? `Edit ${plan.label}` : "Add plan"} onClose={onClose}>
      <div className="grid2">
        <Field label="Length" hint={plan ? "Google doesn't allow changing the length of a plan; add a new plan instead." : "How often the subscription renews"}>
          <select value={period} onChange={(e) => setPeriod(e.target.value)} disabled={!!plan}>
            {LENGTHS.map(([k, l]) => <option key={k} value={k}>{l}</option>)}
          </select>
        </Field>
        <Field label="Name in the app" hint="Optional, e.g. Weekly or Festive yearly"><input value={label} maxLength={40} onChange={(e) => setLabel(e.target.value)} placeholder={lengthLabel(period)} /></Field>
        <Field label="Price in India (₹, incl. tax)" hint={play ? "Google sets prices for other countries from this" : "Shown in the app until Google Play is connected"}>
          <input type="number" min={10} step={1} value={price || ""} onChange={(e) => setPrice(Number(e.target.value))} />
        </Field>
      </div>
      <label className="row"><input type="checkbox" checked={shown} onChange={(e) => setShown(e.target.checked)} />Show this plan in the app</label>
      {play && priceChanged && (
        <div className="stack" style={{ gap: 6 }}>
          <b className="small">Current subscribers</b>
          <label className="row small"><input type="radio" checked={!move} onChange={() => setMove(false)} />Keep paying their old price (new price for new buyers only)</label>
          <label className="row small"><input type="radio" checked={move} onChange={() => setMove(true)} />Move to the new price at their next renewal{price > startPrice ? " (Google asks them to accept the increase)" : ""}</label>
        </div>
      )}
      {play && !plan && <p className="small muted">The plan is created and put on sale in Google Play straight away.</p>}
      <div className="row"><button onClick={save} disabled={busy || !(price >= 10)}>{busy ? "Saving…" : plan ? "Save" : "Add plan"}</button><button className="ghost" onClick={onClose}>Cancel</button></div>
    </Modal>
  );
}
