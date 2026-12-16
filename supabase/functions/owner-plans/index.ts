// Owner console › Plans: add, reprice, hide and delete subscription plans.
//
// Plans live in two places that this function keeps in step:
//   - Google Play: base plans of the one subscription (what real buyers are charged), when GOOGLE_SERVICE_ACCOUNT_JSON is set
//   - app_config "plans": label, shown/hidden and the test-mode price, keyed by base plan ID with "-" as "_"
//
// POST { action: "list" }
// POST { action: "save", key?, label, period, price_inr, shown, move_existing? }   no key = new plan
// POST { action: "delete", key }      deletes a never-used plan in Play, otherwise switches it off there; hidden in the app
// POST { action: "restore", key }     switches a plan back on
import { admin, cors, fail, isAdminRequest, isPlanKey, json, loadConfig, withRequestLog } from "../_shared/util.ts";
import {
  activateBasePlan, createBasePlan, deactivateBasePlan, deleteBasePlan, getSubscriptionProduct, moneyToNumber,
  playConfigured, setBasePlanPrice,
} from "../_shared/googlePlay.ts";

type CfgPlan = { price_inr?: number; months?: number; period?: string; label?: string; enabled?: boolean };
const PERIODS: Record<string, { id: string; label: string; months: number }> = {
  P1W: { id: "weekly", label: "Weekly", months: 12 / 52 },
  P1M: { id: "monthly", label: "Monthly", months: 1 },
  P2M: { id: "2-months", label: "2 months", months: 2 },
  P3M: { id: "quarterly", label: "3 months", months: 3 },
  P4M: { id: "4-months", label: "4 months", months: 4 },
  P6M: { id: "half-yearly", label: "6 months", months: 6 },
  P1Y: { id: "yearly", label: "Yearly", months: 12 },
};
const keyOf = (basePlanId: string) => basePlanId.replace(/-/g, "_");
const idOf = (key: string) => key.replace(/_/g, "-");
const periodOf = (p: CfgPlan) => p.period ?? `P${Math.max(1, Math.round(p.months ?? 1))}M`;

Deno.serve(withRequestLog("owner-plans", async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return fail("POST only", 405);
  if (!(await isAdminRequest(req))) return fail("Only the console owner can do this.", 403);
  let b: Record<string, unknown>;
  try { b = await req.json(); } catch { return fail("bad json"); }
  const db = admin();

  try {
    const cfg = await loadConfig(db);
    const plans = { ...((cfg["plans"] ?? {}) as Record<string, CfgPlan>) };
    const play = playConfigured();
    const product = play ? await getSubscriptionProduct() : null;
    const playPlans = new Map((product?.basePlans ?? []).map((p) => [keyOf(p.basePlanId), p]));
    const savePlans = async () => {
      const { error } = await db.from("app_config").upsert({ key: "plans", value: plans }, { onConflict: "key" });
      if (error) throw error;
    };

    if (b.action === "list") {
      const keys = new Set([...Object.keys(plans), ...playPlans.keys()]);
      const rows = [...keys].map((key) => {
        const c = plans[key];
        const p = playPlans.get(key);
        const period = p?.autoRenewingBasePlanType?.billingPeriodDuration ?? (c ? periodOf(c) : "P1M");
        return {
          key, base_plan_id: p?.basePlanId ?? idOf(key), period,
          label: c?.label ?? PERIODS[period]?.label ?? key.replace(/_/g, " "),
          price_inr: c?.price_inr ?? null,
          play_price_inr: moneyToNumber(p?.regionalConfigs?.find((r) => r.regionCode === "IN")?.price) ,
          play_state: p?.state ?? null,
          in_app: !!c,
          shown: !!c && c.enabled !== false,
          months: PERIODS[period]?.months ?? c?.months ?? 1,
        };
      }).sort((x, y) => x.months - y.months);
      return json({ play, product_exists: !!product, plans: rows, periods: PERIODS });
    }

    if (b.action === "save") {
      const label = typeof b.label === "string" ? b.label.trim().slice(0, 40) : "";
      const price = typeof b.price_inr === "number" && isFinite(b.price_inr) ? Math.round(b.price_inr * 100) / 100 : NaN;
      if (!(price >= 10 && price <= 100000)) return fail("Enter a price between ₹10 and ₹1,00,000.");
      const shown = b.shown !== false;
      let key = isPlanKey(b.key) ? b.key : null;
      const msgs: string[] = [];

      if (!key) {
        const period = typeof b.period === "string" && PERIODS[b.period] ? b.period : null;
        if (!period) return fail("Pick how long the plan lasts.");
        // Base plan IDs can never be reused in Play, so pick one that isn't taken in Play or the app.
        let id = PERIODS[period].id, n = 2;
        while (plans[keyOf(id)] || playPlans.has(keyOf(id))) id = `${PERIODS[period].id}-${n++}`;
        key = keyOf(id);
        if (play) { await createBasePlan(id, period, price); msgs.push("Created and switched on in Google Play."); }
        plans[key] = { label: label || PERIODS[period].label, period, months: PERIODS[period].months, price_inr: price, enabled: shown };
      } else {
        const c = plans[key] ?? {};
        const p = playPlans.get(key);
        const period = p?.autoRenewingBasePlanType?.billingPeriodDuration ?? periodOf(c);
        if (play && p) {
          const now = moneyToNumber(p.regionalConfigs?.find((r) => r.regionCode === "IN")?.price);
          if (now !== price) {
            await setBasePlanPrice(p.basePlanId, price, b.move_existing === true);
            msgs.push(b.move_existing === true ? "New price set in Google Play; current subscribers are being moved to it." : "New price set in Google Play for new buyers; current subscribers keep their price.");
          }
        } else if (play && product) {
          await createBasePlan(idOf(key), period, price);
          msgs.push("Created and switched on in Google Play.");
        }
        plans[key] = { ...c, label: label || c.label || PERIODS[period]?.label, period, months: PERIODS[period]?.months ?? c.months ?? 1, price_inr: price, enabled: shown };
      }
      await savePlans();
      if (!play) msgs.push("Google Play isn't connected, so this changes the app and test mode only.");
      return json({ ok: true, key, message: msgs.join(" ") || "Saved." });
    }

    if (b.action === "delete" || b.action === "restore") {
      if (!isPlanKey(b.key)) return fail("key required");
      const key = b.key;
      const p = playPlans.get(key);
      let message: string;
      if (b.action === "delete") {
        if (p?.state === "DRAFT") { await deleteBasePlan(p.basePlanId); message = "Deleted from Google Play."; }
        else if (p?.state === "ACTIVE") { await deactivateBasePlan(p.basePlanId); message = "Switched off in Google Play: nobody new can buy it; current subscribers keep it until they cancel. Google never deletes a plan that has been on sale."; }
        else message = "Removed from the app.";
        delete plans[key];
      } else {
        if (p && p.state !== "ACTIVE") await activateBasePlan(p.basePlanId);
        const period = p?.autoRenewingBasePlanType?.billingPeriodDuration ?? "P1M";
        plans[key] = { label: PERIODS[period]?.label ?? key, period, months: PERIODS[period]?.months ?? 1,
          price_inr: moneyToNumber(p?.regionalConfigs?.find((r) => r.regionCode === "IN")?.price) ?? 0, enabled: true, ...plans[key] };
        message = p ? "Switched back on in Google Play and shown in the app." : "Shown in the app.";
      }
      await savePlans();
      return json({ ok: true, message });
    }
    return fail("unknown action");
  } catch (e) {
    console.error("owner-plans", e);
    return fail(e instanceof Error ? e.message : "server error", 500);
  }
}));
