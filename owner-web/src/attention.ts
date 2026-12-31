import { supabase } from "./supabase";
import { loadConfig } from "./config";
import { daysAgo, inr } from "./ui";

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
  const [refunds, issues, crashes, alerts, due, cfg, newest] = await Promise.all([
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
