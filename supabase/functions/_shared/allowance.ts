// AI allowance in rupees, per account (not per install). Pure functions, no Deno or database access, so they can
// be unit-tested with plain Node (see allowance.test.ts).
//
//   trial  : ₹3 for the whole trial
//   free   : ₹5 a calendar month
//   weekly : ₹10 a calendar week (Monday to Sunday) for the Weekly plan
//   paid   : ₹40 a calendar month for every other paid plan (yearly users get ₹40 each month, not ₹480 at once)
//
// Months and weeks follow India time (UTC+5:30). Every amount is an owner-console setting ("ai.allowance_inr").
// When a paid account runs out it is moved to the cheap model; trial and free accounts stop until the reset.

export type Tier = "trial" | "free" | "weekly" | "paid";
export type Period = "trial" | "week" | "month";

export interface Amounts { trial: number; free: number; weekly: number; paid: number }
export const DEFAULT_AMOUNTS: Amounts = { trial: 3, free: 5, weekly: 10, paid: 40 };

const IST_MS = 330 * 60_000;
const DAY_MS = 86_400_000;

/** Allowance amounts from the console's "ai.allowance_inr" setting; anything missing or invalid uses the default. */
export function amountsFrom(v: unknown): Amounts {
  const o = (v && typeof v === "object" ? v : {}) as Record<string, unknown>;
  const pick = (k: keyof Amounts) => {
    const n = o[k];
    return typeof n === "number" && isFinite(n) && n >= 0 ? n : DEFAULT_AMOUNTS[k];
  };
  return { trial: pick("trial"), free: pick("free"), weekly: pick("weekly"), paid: pick("paid") };
}

export interface AccountState {
  /** Latest end of a purchase (verified Play or tester) or an owner grant on any of the account's installs. */
  paidUntil: number | null;
  /** Plan key of the paid install ("weekly", "monthly", ...). Owner grants count as a monthly-style plan. */
  paidPlan: string | null;
  /** End of the account's free trial, if it has one (running or ended). */
  trialUntil: number | null;
  /** Trial length in days, to find when the trial began. */
  trialDays: number;
}

export interface PaymentRow { device_id: string | null; provider: string }

/**
 * Whether an install's running Pro came only from the test checkout and test payments no longer apply to it (test mode
 * is off, or it isn't a tester any more). The app has already dropped that Pro, so it must not bring paid AI credit.
 * [running] are the install's paid, unexpired payments. Pro without any payment row is left alone.
 */
export function isLeftoverTestPro(deviceId: string, running: PaymentRow[], testMode: boolean, tester: boolean): boolean {
  if (testMode && tester) return false;
  const own = running.filter((p) => p.device_id === deviceId);
  return own.length > 0 && own.every((p) => p.provider === "test");
}

/** Which allowance applies right now. Paid beats trial beats free. */
export function tierOf(s: AccountState, now: number): Tier {
  if (s.paidUntil != null && s.paidUntil > now) return s.paidPlan === "weekly" ? "weekly" : "paid";
  if (s.trialUntil != null && s.trialUntil > now) return "trial";
  return "free";
}

/** Start of the India-time calendar month containing [now]. */
export function monthStart(now: number): number {
  const ist = new Date(now + IST_MS);
  return Date.UTC(ist.getUTCFullYear(), ist.getUTCMonth(), 1) - IST_MS;
}

/** Start of the next India-time calendar month. */
export function nextMonthStart(now: number): number {
  const ist = new Date(now + IST_MS);
  return Date.UTC(ist.getUTCFullYear(), ist.getUTCMonth() + 1, 1) - IST_MS;
}

/** Start of the India-time week (Monday 00:00) containing [now]. */
export function weekStart(now: number): number {
  const ist = new Date(now + IST_MS);
  const dayStart = Date.UTC(ist.getUTCFullYear(), ist.getUTCMonth(), ist.getUTCDate());
  const sinceMonday = (ist.getUTCDay() + 6) % 7; // Sunday=0 -> 6, Monday=1 -> 0
  return dayStart - sinceMonday * DAY_MS - IST_MS;
}

export interface Window { tier: Tier; period: Period; limitInr: number; since: number; resetsAt: number | null }

/** The spending window for an account: what it may spend, counted from when, and when it starts again. */
export function windowFor(s: AccountState, amounts: Amounts, now: number): Window {
  const tier = tierOf(s, now);
  switch (tier) {
    case "trial":
      // The whole trial shares one allowance; it doesn't reset (the trial simply ends).
      return { tier, period: "trial", limitInr: amounts.trial, since: s.trialUntil! - s.trialDays * DAY_MS, resetsAt: null };
    case "weekly": {
      const since = weekStart(now);
      return { tier, period: "week", limitInr: amounts.weekly, since, resetsAt: since + 7 * DAY_MS };
    }
    case "paid":
      return { tier, period: "month", limitInr: amounts.paid, since: monthStart(now), resetsAt: nextMonthStart(now) };
    default:
      return { tier, period: "month", limitInr: amounts.free, since: monthStart(now), resetsAt: nextMonthStart(now) };
  }
}

export type Action = "full" | "cheap" | "stop";

export interface Decision { action: Action; leftInr: number; spentInr?: number }

/** What the account's AI calls in its window added up to, for the app's "used so far" line. */
export interface Usage { requests: number; inputTokens: number; outputTokens: number }

/**
 * What to do with the next AI call, given what the account has spent in its window:
 *   full  - serve normally (paid accounts may use the better model for photos and plans);
 *   cheap - a paid account that has run out: serve with the cheap model only, never block a paying user;
 *   stop  - a trial or free account that has run out: no AI until the reset.
 */
export function decide(w: Window, spentInr: number): Decision {
  const leftInr = Math.max(0, round2(w.limitInr - spentInr));
  const spent = round2(Math.max(0, spentInr));
  if (leftInr > 0) return { action: "full", leftInr, spentInr: spent };
  return { action: w.tier === "paid" || w.tier === "weekly" ? "cheap" : "stop", leftInr: 0, spentInr: spent };
}

/** Paid accounts get the premium model for the listed features while they have allowance left. */
export function usePremium(w: Window, d: Decision, feature: string, premiumFeatures: string[], overBudget: boolean): boolean {
  return (w.tier === "paid" || w.tier === "weekly") && d.action === "full" && !overBudget && premiumFeatures.includes(feature);
}

/** Free and trial accounts share one monthly spending ceiling across all users; paid accounts are never held back. */
export function underFreeCeiling(tier: Tier, freeSpentThisMonth: number, ceilingInr: number): boolean {
  if (tier === "paid" || tier === "weekly") return true;
  return ceilingInr <= 0 || freeSpentThisMonth < ceilingInr;
}

/** The message a trial or free account sees when its allowance is used up. */
export function stopMessage(w: Window): string {
  if (w.tier === "trial") return "You've used the AI included in your free trial. Pick a plan to keep using AI.";
  const when = w.resetsAt ? new Date(w.resetsAt + IST_MS).toLocaleDateString("en-IN", { day: "numeric", month: "short", timeZone: "UTC" }) : "next month";
  return `You've used this month's free AI. It's back on ${when}. Go Pro for more AI every month.`;
}

/** The allowance as sent to the app: shown as "₹X AI left this month" in Pro and Settings. */
export function summary(w: Window, d: Decision, usage?: Usage | null) {
  return {
    ...(d.spentInr != null ? { spent_inr: d.spentInr } : {}),
    ...(usage ? { requests: usage.requests, input_tokens: usage.inputTokens, output_tokens: usage.outputTokens } : {}),
    tier: w.tier,
    period: w.period,
    limit_inr: w.limitInr,
    left_inr: d.leftInr,
    resets_at: w.resetsAt ? new Date(w.resetsAt).toISOString() : null,
    cheap_mode: d.action === "cheap",
  };
}

function round2(n: number): number { return Math.round(n * 100) / 100; }
