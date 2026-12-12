// Owner console: refunds a payment, or declines a refund request from the app. Only console admins may call it.
//
// POST { payment_id, revoke?: boolean, request_id?: number }   refund (Google Play orders are refunded through Google)
// POST { request_id, decline: true, note?: string }           decline a request; the note is shown in the app
import { createClient } from "npm:@supabase/supabase-js@2";
import { admin, cors, fail, json } from "../_shared/util.ts";
import { playConfigured, refundOrder } from "../_shared/googlePlay.ts";

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return fail("POST only", 405);

  // The caller's own session decides whether they are an admin.
  const asUser = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_ANON_KEY")!, {
    global: { headers: { Authorization: req.headers.get("Authorization") ?? "" } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data: isAdmin } = await asUser.rpc("is_admin");
  if (isAdmin !== true) return fail("Only the console owner can do this.", 403);

  let b: Record<string, unknown>;
  try { b = await req.json(); } catch { return fail("bad json"); }
  const db = admin();
  const requestId = typeof b.request_id === "number" ? b.request_id : null;
  const now = new Date().toISOString();

  try {
    if (b.decline === true) {
      if (!requestId) return fail("request_id required");
      const note = typeof b.note === "string" ? b.note.trim().slice(0, 500) || null : null;
      const { error } = await db.from("refund_requests").update({ status: "declined", owner_note: note, decided_at: now })
        .eq("id", requestId).eq("status", "pending");
      if (error) throw error;
      return json({ ok: true, declined: requestId });
    }

    if (typeof b.payment_id !== "string") return fail("payment_id required");
    const revoke = b.revoke !== false;
    const { data: p, error: pErr } = await db.from("payments")
      .select("id,device_id,provider,status,order_id,is_test").eq("id", b.payment_id).maybeSingle();
    if (pErr) throw pErr;
    if (!p) return fail("Payment not found", 404);
    if (p.status !== "paid") return fail(`This payment is already ${p.status}.`, 409);

    // Real Play money goes back through Google. Test, manual and license-tester payments only change records.
    let viaGoogle = false;
    if (p.provider === "google_play" && !p.is_test) {
      if (!playConfigured()) return fail("Connect Google Play first (GOOGLE_SERVICE_ACCOUNT_JSON secret), or refund it in Play Console › Order management.", 412, { code: "play_not_configured" });
      if (!p.order_id?.startsWith("GPA.")) return fail("This payment has no Google order ID. Refund it in Play Console › Order management.", 409);
      await refundOrder(p.order_id, revoke);
      viaGoogle = true;
    }

    // Marking it refunded also voids any unpaid gym commission (database trigger).
    const { error: uErr } = await db.from("payments").update({ status: "refunded" }).eq("id", p.id);
    if (uErr) throw uErr;

    if (revoke && p.device_id) {
      const { data: other } = await db.from("payments").select("period_end").eq("device_id", p.device_id)
        .eq("status", "paid").gt("period_end", now).order("period_end", { ascending: false }).limit(1);
      await db.from("devices").update({ pro_until: other?.[0]?.period_end ?? null, ...(other?.length ? {} : { plan: null }) })
        .eq("id", p.device_id);
    }

    await db.from("refund_requests").update({ status: "refunded", decided_at: now, payment_id: p.id })
      .eq("status", "pending").or(requestId ? `id.eq.${requestId}` : `payment_id.eq.${p.id}`);
    return json({ ok: true, via_google: viaGoogle, revoked: revoke });
  } catch (e) {
    console.error("owner-refund", e);
    return fail(e instanceof Error ? e.message : "server error", 500);
  }
});
