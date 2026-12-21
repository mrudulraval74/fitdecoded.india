// billing-webhook-google-rtdn: Google Play Real-time developer notifications (through a Pub/Sub push subscription).
//
// Google calls this when a subscription renews, is cancelled, goes on hold, expires or is refunded, even if
// the user never opens the app. It keeps the owner database right:
//   renewal          -> a new payment row (the payments trigger adds the gym commission) and a later pro_until
//   expiry / hold    -> pro_until moves back to Google's expiry
//   cancel           -> Pro ends at once (no use of the rest of the paid period)
//   refund / revoke  -> the payment is marked refunded (its unpaid commission is voided) and Pro ends
//
// Setup (docs/SUBSCRIPTIONS.md): Pub/Sub topic + push subscription to
//   https://<project>.supabase.co/functions/v1/billing-webhook-google-rtdn?secret=<RTDN_SECRET>
// and the same RTDN_SECRET as a Supabase secret. Requests without it are refused.
import { admin, cors, fail, json, loadConfig, num, withRequestLog } from "../_shared/util.ts";
import { getSubscription, packageName, playConfigured, PRODUCT_ID } from "../_shared/googlePlay.ts";

// https://developer.android.com/google/play/billing/rtdn-reference
const RECOVERED = 1, RENEWED = 2, CANCELED = 3, PURCHASED = 4, ON_HOLD = 5, IN_GRACE = 6, RESTARTED = 7,
  PAUSED = 10, REVOKED = 12, EXPIRED = 13;

Deno.serve(withRequestLog("billing-webhook-google-rtdn", async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return fail("POST only", 405);
  const secret = Deno.env.get("RTDN_SECRET");
  if (!secret || new URL(req.url).searchParams.get("secret") !== secret) return fail("forbidden", 403);
  if (!playConfigured()) return fail("GOOGLE_SERVICE_ACCOUNT_JSON not set", 503);

  let note: Record<string, any>;
  try {
    const body = await req.json();
    note = JSON.parse(atob(body?.message?.data ?? ""));
  } catch { return json({ ok: true, ignored: "bad message" }); } // 2xx so Pub/Sub doesn't retry garbage forever
  if (note.packageName && note.packageName !== packageName()) return json({ ok: true, ignored: "other app" });
  if (note.testNotification) return json({ ok: true, test: true });

  const db = admin();
  try {
    // Refunds and chargebacks arrive as voided purchases.
    if (note.voidedPurchaseNotification) {
      const v = note.voidedPurchaseNotification;
      await db.from("payments").update({ status: "refunded" }).eq("order_id", v.orderId);
      await endProFor(db, v.purchaseToken);
      return json({ ok: true, voided: v.orderId });
    }
    const n = note.subscriptionNotification;
    if (!n?.purchaseToken) return json({ ok: true, ignored: "not a subscription notification" });
    const sub = await getSubscription(n.purchaseToken);
    if (!sub || sub.productId !== PRODUCT_ID) return json({ ok: true, ignored: "unknown token" });

    // Which install owns this subscription: the last payment with this token (or the one it replaced on upgrade).
    const tokens = [n.purchaseToken, sub.linkedPurchaseToken].filter(Boolean);
    const { data: prev } = await db.from("payments").select("device_id,gym_id,plan").in("purchase_token", tokens)
      .not("device_id", "is", null).order("paid_at", { ascending: false }).limit(1).maybeSingle();
    const deviceId: string | null = prev?.device_id ?? null;

    const type = Number(n.notificationType);
    if ([RENEWED, RECOVERED, RESTARTED, PURCHASED].includes(type) && sub.orderId) {
      const { data: have } = await db.from("payments").select("id").eq("order_id", sub.orderId).maybeSingle();
      if (!have && deviceId) {
        const cfg = await loadConfig(db);
        const plans = (cfg["plans"] ?? {}) as Record<string, { price_inr?: number }>;
        const amount = sub.priceInr ?? num(plans[sub.planKey ?? ""]?.price_inr, 0);
        const fee = num(cfg["payments.store_fee_percent"], 15);
        const { error } = await db.from("payments").insert({
          device_id: deviceId, gym_id: prev?.gym_id ?? null, provider: "google_play", plan: sub.planKey ?? prev?.plan ?? null,
          amount_inr: amount, store_fee_inr: Math.round(amount * fee) / 100, order_id: sub.orderId, purchase_token: n.purchaseToken,
          status: "paid", verified: true, is_test: sub.isTest, period_end: sub.expiry, notes: type === RENEWED ? "renewal" : null,
        });
        if (error) throw error;
      }
    }
    if (type === REVOKED) await db.from("payments").update({ status: "refunded" }).eq("order_id", sub.orderId ?? "");

    // pro_until follows Google's answer for this subscription; once it is cancelled, revoked or expired, Pro ends now.
    if (deviceId) {
      const until = sub.active ? sub.expiry : new Date().toISOString();
      await db.from("devices").update({ pro_until: until, plan: sub.active ? sub.planKey : null }).eq("id", deviceId);
    }
    return json({ ok: true, type, state: sub.state, device: deviceId ? deviceId.slice(0, 8) : null,
      handled: [RECOVERED, RENEWED, CANCELED, PURCHASED, ON_HOLD, IN_GRACE, RESTARTED, PAUSED, REVOKED, EXPIRED].includes(type) });
  } catch (e) {
    console.error("rtdn", e);
    return fail("server error", 500); // Pub/Sub retries later
  }
}));

async function endProFor(db: ReturnType<typeof admin>, token: string | undefined) {
  if (!token) return;
  const { data } = await db.from("payments").select("device_id").eq("purchase_token", token).not("device_id", "is", null).limit(1).maybeSingle();
  if (data?.device_id) await db.from("devices").update({ pro_until: new Date().toISOString(), plan: null }).eq("id", data.device_id);
}
