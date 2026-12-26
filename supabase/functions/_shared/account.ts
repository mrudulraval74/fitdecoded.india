// The AI allowance is per account, not per install. An "account" is:
//   * the signed-in user: every install they have signed in on;
//   * otherwise the phone: every install with the same device hash (reinstalls and cleared data on one phone);
//   * otherwise just this install.
// Spending is added up in the database (ai_account_spend) from the real cost ai-proxy logs for each call.
import type { SupabaseClient } from "npm:@supabase/supabase-js@2";
import { amountsFrom, decide, isLeftoverTestPro, windowFor, type AccountState, type Decision, type PaymentRow, type Usage, type Window } from "./allowance.ts";

export const TRIAL_DAYS = 3;
const MAX_INSTALLS = 50;

type Dev = { user_id?: string | null; device_hash?: string | null };
type Row = { id: string; pro_until: string | null; granted_pro_until: string | null; trial_until: string | null; plan: string | null; payments_tester?: boolean | null };

const ms = (s: string | null | undefined) => (s ? new Date(s).getTime() : 0);

/** Every install of the account this install belongs to (always includes [deviceId]). */
export async function accountRows(db: SupabaseClient, deviceId: string, dev: Dev): Promise<Row[]> {
  const cols = "id,pro_until,granted_pro_until,trial_until,plan,payments_tester";
  let q = db.from("devices").select(cols).limit(MAX_INSTALLS);
  if (dev.user_id) q = q.eq("user_id", dev.user_id);
  else if (dev.device_hash) q = q.eq("device_hash", dev.device_hash);
  else q = q.eq("id", deviceId);
  const { data } = await q;
  const rows = (data ?? []) as Row[];
  if (!rows.some((r) => r.id === deviceId)) {
    const { data: self } = await db.from("devices").select(cols).eq("id", deviceId).maybeSingle();
    if (self) rows.push(self as Row);
  }
  return rows;
}

/** Paid, trial and plan state across the account's installs. */
export async function accountState(db: SupabaseClient, rows: Row[], dev: Dev, testMode: boolean, now = Date.now()): Promise<AccountState> {
  // Where the running Pro came from. If this can't be read, it counts as bought: never take credit from a payer.
  const active = rows.filter((r) => ms(r.pro_until) > now).map((r) => r.id);
  let running: PaymentRow[] = [];
  if (active.length) {
    const { data } = await db.from("payments").select("device_id,provider").in("device_id", active)
      .eq("status", "paid").gt("period_end", new Date(now).toISOString());
    running = (data ?? []) as PaymentRow[];
  }
  let paidUntil = 0, paidPlan: string | null = null, trialUntil = 0;
  for (const r of rows) {
    const leftover = isLeftoverTestPro(r.id, running, testMode, !!r.payments_tester);
    const bought = leftover ? 0 : ms(r.pro_until), granted = ms(r.granted_pro_until);
    if (bought > paidUntil) { paidUntil = bought; paidPlan = r.plan; }
    // An owner grant is treated like a monthly-style paid plan.
    if (granted > paidUntil) { paidUntil = granted; paidPlan = null; }
    trialUntil = Math.max(trialUntil, ms(r.trial_until));
  }
  // The trial record itself, in case this install hasn't picked it up yet.
  if (dev.user_id || dev.device_hash) {
    const or = [dev.device_hash ? `device_hash.eq.${dev.device_hash}` : null, dev.user_id ? `user_id.eq.${dev.user_id}` : null].filter(Boolean).join(",");
    const { data } = await db.from("free_trials").select("ends_at").or(or).order("ends_at", { ascending: false }).limit(1).maybeSingle();
    trialUntil = Math.max(trialUntil, ms((data as { ends_at?: string } | null)?.ends_at));
  }
  return { paidUntil: paidUntil || null, paidPlan, trialUntil: trialUntil || null, trialDays: TRIAL_DAYS };
}

/** What the account has spent on AI (₹) since [since]. */
export async function accountSpend(db: SupabaseClient, rows: Row[], userId: string | null, since: number): Promise<number> {
  const ids = rows.map((r) => r.id);
  const { data, error } = await db.rpc("ai_account_spend", { p_devices: ids, p_user: userId, p_since: new Date(since).toISOString() });
  if (!error) return Number(data ?? 0);
  // Database without the function yet: add up the rows here (fine for one account's calls in one window).
  const { data: list } = await db.from("ai_usage").select("cost_inr").in("device_id", ids).gte("created_at", new Date(since).toISOString()).limit(5000);
  return (list ?? []).reduce((s, r) => s + Number((r as { cost_inr?: number }).cost_inr ?? 0), 0);
}

/** The account's AI answers and tokens since [since] (cached answers cost nothing and aren't counted). */
export async function accountUsage(db: SupabaseClient, rows: Row[], since: number): Promise<Usage | null> {
  const ids = rows.map((r) => r.id);
  if (!ids.length) return { requests: 0, inputTokens: 0, outputTokens: 0 };
  const { data, error } = await db.from("ai_usage").select("input_tokens,output_tokens")
    .in("device_id", ids).eq("ok", true).eq("cached", false).gte("created_at", new Date(since).toISOString()).limit(5000);
  if (error) return null;
  const list = (data ?? []) as { input_tokens?: number; output_tokens?: number }[];
  return {
    requests: list.length,
    inputTokens: list.reduce((s, r) => s + Number(r.input_tokens ?? 0), 0),
    outputTokens: list.reduce((s, r) => s + Number(r.output_tokens ?? 0), 0),
  };
}

export interface Allowance { window: Window; decision: Decision; state: AccountState; usage?: Usage | null }

/** The account's allowance right now: its tier, window, what's left and what to do with the next call. */
export async function allowanceFor(db: SupabaseClient, cfg: Record<string, unknown>, deviceId: string, dev: Dev, now = Date.now(), withUsage = false): Promise<Allowance> {
  const rows = await accountRows(db, deviceId, dev);
  const state = await accountState(db, rows, dev, cfg["payments.mode"] === "test", now);
  const window = windowFor(state, amountsFrom(cfg["ai.allowance_inr"]), now);
  const spent = await accountSpend(db, rows, dev.user_id ?? null, window.since);
  const usage = withUsage ? await accountUsage(db, rows, window.since).catch(() => null) : undefined;
  return { window, decision: decide(window, spent), state, usage };
}

/** This month's AI spend by all trial and free accounts together (for the shared ceiling). */
export async function freeTierSpend(db: SupabaseClient, since: number): Promise<number> {
  const { data, error } = await db.rpc("ai_tier_cost_since", { p_tiers: ["trial", "free"], p_since: new Date(since).toISOString() });
  return error ? 0 : Number(data ?? 0);
}
