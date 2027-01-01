import { supabase } from "./supabase";
import { loadConfig } from "./config";
import { daysAgo, inr, isoDay } from "./ui";

export type Bill = { category: string; vendor: string | null; description: string | null; spent_on: string; recurring: string };

/** Repeating bills whose next date has come and that haven't been entered again. `today` is YYYY-MM-DD. */
export function dueBills(bills: Bill[], today: string): string[] {
  const latest = new Map<string, Bill>();
  for (const b of bills) {
    const k = [b.category, b.vendor ?? "", b.description ?? ""].join("|").toLowerCase();
    const seen = latest.get(k);
    if (!seen || b.spent_on > seen.spent_on) latest.set(k, b);
  }
  return [...latest.values()].filter((b) => b.recurring !== "none" && nextDate(b.spent_on, b.recurring) <= today)
    .map((b) => b.vendor || b.description || b.category.replace("_", " "));
}

/** One month or year later, on the last day of the month when that day doesn't exist (31 Jan, then 28 Feb). */
function nextDate(day: string, recurring: string): string {
  const [y, m, d] = day.split("-").map(Number);
  const months = recurring === "yearly" ? 12 : 1;
  const last = new Date(Date.UTC(y, m - 1 + months + 1, 0));
  return isoDay(new Date(Date.UTC(last.getUTCFullYear(), last.getUTCMonth(), Math.min(d, last.getUTCDate()))));
}

/** One thing the owner should look at, in plain words, with where to go to deal with it. */
export type Todo = { id: string; tone: "bad" | "warn" | "info"; text: string; action: string; href: string; count?: number };

/** Counts shown as small badges next to menu items. */
export type Badges = Partial<Record<string, number>>;

const count = async (q: PromiseLike<{ count: number | null; error: unknown }>) => {
  const r = await q;
  return r.error ? 0 : r.count ?? 0;
};

/**
 * Everything that needs the owner, worked out in one go. Each check fails quietly (shows nothing) so one
 * missing table never hides the rest.
 */
export async function loadAttention(): Promise<{ todos: Todo[]; badges: Badges }> {
  const since7 = daysAgo(6);
  const [refunds, issues, crashes, alerts, due, cfg, newest, bills] = await Promise.all([
    count(supabase.from("refund_requests").select("id", { count: "exact", head: true }).eq("status", "pending")),
    count(supabase.from("issue_reports").select("id", { count: "exact", head: true }).eq("status", "open")),
    count(supabase.from("crash_reports").select("id", { count: "exact", head: true }).gte("created_at", since7)),
    count(supabase.from("owner_alerts").select("id", { count: "exact", head: true }).is("read_at", null)),
    supabase.from("gym_stats").select("commission_due_inr").gt("commission_due_inr", 0).then((r) =>
      r.error ? [] : (r.data as { commission_due_inr: number }[])),
    loadConfig().catch(() => ({} as Awaited<ReturnType<typeof loadConfig>>)),
    supabase.from("device_overview").select("version_code,app_version").not("version_code", "is", null)
      .order("version_code", { ascending: false }).limit(1).then((r) =>
        r.error || !r.data?.length ? null : (r.data[0] as { version_code: number; app_version: string | null })),
    supabase.from("expenses").select("category,vendor,description,spent_on,recurring").neq("recurring", "none")
      .order("spent_on", { ascending: false }).limit(1000).then((r) => r.error ? [] : dueBills(r.data as Bill[], isoDay(new Date()))),
  ]);

  const todos: Todo[] = [];
  const s = (n: number, one: string, many: string) => `${n} ${n === 1 ? one : many}`;

  if (String(cfg["payments.mode"]?.value ?? "play") === "test") todos.push({
    id: "test", tone: "warn", href: "#/settings", action: "Open settings",
    text: "Test payments are still on for old app versions. Open Settings and press “Save payments” to switch them off.",
  });
  if (refunds) todos.push({
    id: "refunds", tone: "bad", count: refunds, href: "#/refunds", action: "Review",
    text: `${s(refunds, "person is", "people are")} waiting for an answer to a refund request.`,
  });
  const dueTotal = due.reduce((a, g) => a + Number(g.commission_due_inr), 0);
  if (due.length) todos.push({
    id: "pay", tone: "warn", count: due.length, href: "#/payouts", action: "Pay gyms",
    text: `${s(due.length, "gym is", "gyms are")} owed ${inr(dueTotal, 2)} in commission.`,
  });
  if (bills.length) todos.push({
    id: "bills", tone: "info", count: bills.length, href: "#/expenses", action: "Money out",
    text: `${s(bills.length, "repeating bill is", "repeating bills are")} due: ${bills.slice(0, 3).join(", ")}${bills.length > 3 ? "…" : ""}. Press “Repeat now” once it's paid, so profit stays right.`,
  });
  if (issues) todos.push({
    id: "issues", tone: "warn", count: issues, href: "#/issues", action: "Read them",
    text: `${s(issues, "problem report from users hasn't", "problem reports from users haven't")} been looked at yet.`,
  });
  if (crashes) todos.push({
    id: "crashes", tone: "bad", count: crashes, href: "#/crashes", action: "See crashes",
    text: `The app crashed ${s(crashes, "time", "times")} in the last 7 days.`,
  });
  if (alerts) todos.push({
    id: "alerts", tone: "warn", count: alerts, href: "#/ai", action: "Check AI",
    text: `${s(alerts, "AI spending alert is", "AI spending alerts are")} unread.`,
  });
  const latest = Number(cfg["app.latest_version_code"]?.value ?? 0);
  if (newest && latest && newest.version_code > latest) todos.push({
    id: "version", tone: "info", href: "#/settings", action: "Update notice",
    text: `Some phones already run a newer app version (${newest.app_version ?? newest.version_code}), but the "update available" notice still points to version ${latest}. If that version is live on Play, update the notice so everyone else is told to update.`,
  });

  return {
    todos,
    badges: { refunds, payouts: due.length, issues, crashes, ai: alerts },
  };
}
