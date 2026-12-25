import { useEffect, useRef, useState } from "react";
import { must, supabase } from "./supabase";
import { loadConfig, saveConfig } from "./config";
import { date, Field, inr, isoDay, Status, useAction, useLoad } from "./ui";

/**
 * The balance the owner last copied from Google AI Studio. Google has no way for a program to read it, so what is
 * left now is worked out: that balance minus the AI cost logged since. [day] and [spent_before_inr] mark the moment
 * it was saved (that day's cost up to then), because the cost report works in whole days.
 */
type Credit = { balance_inr: number; day: string; spent_before_inr: number };
const CREDIT_KEY = "ai.credit";
const BILLING_URL = "https://aistudio.google.com/billing";
/** Before the first AI call was ever logged, so "Total" covers everything on record. */
const EVER = "2026-01-01";

type Feature = { requests: number; input_tokens: number; output_tokens: number; cost_inr: number };
type Used = { cost: number; tokens: number; questions: number };

async function usedBetween(from: string, to: string): Promise<Used> {
  const s = must(await supabase.rpc("admin_ai_summary", { p_from: from, p_to: to })) as { by_feature: Feature[] };
  return s.by_feature.reduce((a, f) => ({
    cost: a.cost + Number(f.cost_inr),
    tokens: a.tokens + Number(f.input_tokens) + Number(f.output_tokens),
    questions: a.questions + Number(f.requests),
  }), { cost: 0, tokens: 0, questions: 0 });
}

function parseCredit(v: unknown): Credit | null {
  const c = v as Partial<Credit> | null | undefined;
  return c && typeof c.balance_inr === "number" && typeof c.day === "string"
    ? { balance_inr: c.balance_inr, day: c.day, spent_before_inr: Number(c.spent_before_inr ?? 0) } : null;
}

async function loadCredit() {
  const today = isoDay(new Date());
  const cfg = await loadConfig();
  const credit = parseCredit(cfg[CREDIT_KEY]?.value);
  const [day, month, total, since] = await Promise.all([
    usedBetween(today, today), usedBetween(today.slice(0, 8) + "01", today), usedBetween(EVER, today),
    credit ? usedBetween(credit.day, today) : null,
  ]);
  const spent = credit && since ? Math.max(0, since.cost - credit.spent_before_inr) : 0;
  const left = credit ? Math.max(0, credit.balance_inr - spent) : null;
  // How far the money goes at the average price paid per token so far.
  const tokensLeft = left !== null && total.cost > 0 ? Math.floor(left / (total.cost / total.tokens)) : null;
  return { day, month, total, credit, spent, left, tokensLeft, budget: Number(cfg["ai.monthly_budget_inr"]?.value ?? 0) };
}

const compact = (n: number) => n.toLocaleString("en-IN", { notation: "compact", maximumFractionDigits: 1 });

/** "AI credit left" button under the logo; opens a small panel with balance, cost and token use. */
export function AiCredit({ page }: { page: string }) {
  const { data, error, loading, reload } = useLoad(loadCredit, [page]);
  const [open, setOpen] = useState(false);
  const [editing, setEditing] = useState(false);
  const box = useRef<HTMLDivElement>(null);
  const trigger = useRef<HTMLButtonElement>(null);
  const close = () => { setOpen(false); setEditing(false); };

  useEffect(close, [page]);
  useEffect(() => {
    if (!open) return;
    const outside = (e: PointerEvent) => { if (!box.current?.contains(e.target as Node)) close(); };
    const esc = (e: KeyboardEvent) => { if (e.key === "Escape") { close(); trigger.current?.focus(); } };
    addEventListener("pointerdown", outside);
    addEventListener("keydown", esc);
    return () => { removeEventListener("pointerdown", outside); removeEventListener("keydown", esc); };
  }, [open]);

  const share = data?.credit && data.left !== null && data.credit.balance_inr > 0 ? data.left / data.credit.balance_inr : 0;
  const tone = !data || data.left === null ? "" : data.left <= 0 ? "bad" : share <= 0.2 ? "warn" : "good";
  const headline = !data ? (error ? "Unavailable" : "…") : data.left !== null ? `${inr(data.left)} left` : `${inr(data.month.cost, 2)} used`;

  return (
    <div className="ai-credit" ref={box}>
      <button ref={trigger} className="ghost ai-credit-btn" aria-expanded={open} aria-controls="ai-credit-panel"
        onClick={() => { if (open) close(); else { setOpen(true); reload(); } }}>
        <span className="ai-credit-label">AI<span className="ai-credit-word"> credit</span></span>
        <b className={tone}>{headline}</b>
        <span aria-hidden="true">{open ? "▴" : "▾"}</span>
      </button>
      {open && (
        <div className="ai-pop" id="ai-credit-panel" role="region" aria-label="AI credit and cost">
          {!data && <Status error={error} loading={loading} />}
          {data && <>
            {error && <Status error={error} loading={false} />}
            {data.credit && data.left !== null ? <div className="ai-pop-block">
              <div className="ai-pop-line"><span className="muted">AI balance left</span><strong className={tone}>{inr(data.left, 2)}</strong></div>
              <div className={"ai-meter " + tone} role="img" aria-label={`${Math.round(share * 100)}% left`}><i style={{ width: `${share * 100}%` }} /></div>
              <div className="small muted">{inr(data.spent, 2)} used of {inr(data.credit.balance_inr, 2)} since {date(data.credit.day)}</div>
              {data.tokensLeft !== null && <div className="ai-pop-line small"><span className="muted">Tokens left (about)</span><b>{compact(data.tokensLeft)}</b></div>}
            </div> : <div className="ai-pop-block">
              <b>Balance not set yet</b>
              <div className="small muted">Google doesn't let this console read your balance. Enter it once and the console counts down from there.</div>
            </div>}

            <table className="ai-pop-table">
              <thead><tr><th>Used</th><th className="num">Today</th><th className="num">Month</th><th className="num">Total</th></tr></thead>
              <tbody>
                <tr><td>Cost</td>{[data.day, data.month, data.total].map((u, i) => <td key={i} className="num">{inr(u.cost, 2)}</td>)}</tr>
                <tr><td>Tokens</td>{[data.day, data.month, data.total].map((u, i) => <td key={i} className="num" title={u.tokens.toLocaleString("en-IN")}>{compact(u.tokens)}</td>)}</tr>
                <tr><td>Questions</td>{[data.day, data.month, data.total].map((u, i) => <td key={i} className="num">{u.questions.toLocaleString("en-IN")}</td>)}</tr>
              </tbody>
            </table>
            {data.budget > 0 && <div className="ai-pop-line small"><span className="muted">Monthly budget left</span><b>{inr(Math.max(0, data.budget - data.month.cost), 2)} of {inr(data.budget)}</b></div>}

            {editing ? <BalanceForm onCancel={() => setEditing(false)} onSaved={() => { setEditing(false); reload(); }} />
              : <button className="small" onClick={() => setEditing(true)}>{data.credit ? "Topped up? Update balance" : "Enter my balance"}</button>}
            <div className="ai-pop-line small">
              <a href="#/ai" onClick={close}>See AI details</a>
              <a href={BILLING_URL} target="_blank" rel="noreferrer">Google billing ↗</a>
            </div>
            <div className="small muted">Estimated from token use and the prices in AI settings. Google's bill can differ a little.</div>
          </>}
        </div>
      )}
    </div>
  );
}

function BalanceForm({ onCancel, onSaved }: { onCancel: () => void; onSaved: () => void }) {
  const [value, setValue] = useState("");
  const { busy, run } = useAction();
  const save = (e: React.FormEvent) => {
    e.preventDefault();
    run(async () => {
      const balance = Number(value);
      if (!value.trim() || !(balance >= 0)) throw new Error("Enter the balance in rupees, for example 500");
      const day = isoDay(new Date());
      const credit: Credit = { balance_inr: balance, day, spent_before_inr: (await usedBetween(day, day)).cost };
      await saveConfig({ [CREDIT_KEY]: credit }, [CREDIT_KEY]);
      onSaved();
    });
  };
  return (
    <form className="stack" onSubmit={save}>
      <Field label="Balance Google shows now (₹)" hint="Open Google billing below and copy “Available credits”. If it's in dollars, convert to rupees.">
        <input type="number" inputMode="decimal" min={0} step="0.01" value={value} onChange={(e) => setValue(e.target.value)} autoFocus required />
      </Field>
      <div className="row"><button className="small" disabled={busy}>{busy ? "Saving…" : "Save"}</button>
        <button type="button" className="ghost small" onClick={onCancel}>Cancel</button></div>
    </form>
  );
}
