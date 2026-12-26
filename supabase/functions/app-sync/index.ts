// app-sync: the only door the Android app uses into the owner database.
//
// POST JSON { action, device_id, ... }
//   hello     -> registers/updates the install, returns remote config + entitlement + gym
//   referral  -> { code } attaches the install (and the signed-in account) to a gym, within the referral window
//   purchase  -> { provider, plan, amount_inr, order_id, purchase_token?, period_end?, is_test } records income
//   cancel    -> { order_id } marks a (test) subscription cancelled
//   trial_start -> { device_hash } starts the one free trial for this phone and account (refused if already used)
//   crash     -> { report, app_version, version_code, device_model, android_sdk } stores a crash report the user chose to send
//   issue_report -> { category, page, title, description, ... } stores an issue report from any app page
//   consent   -> { consents: [{ type, granted, policy_version, at }] } appends to the consent ledger (no health data)
//   ai_report -> { feature, reason, note?, ai_text? } a user flagged an AI answer (Play AI-generated content policy)
//   usage     -> { items: [{ day, tool, opens, logs }] } feature-usage counts, only from installs that opted in
//
// The install ID is random and anonymous. If the user is signed in, the app also sends their Supabase access
// token in x-user-token so the console can show their email. No health data is ever sent here.
import { addPeriod, admin, cors, fail, hashIp, isPlanKey, isUuid, json, loadConfig, num, proUntil, userFromRequest, withRequestLog } from "../_shared/util.ts";
import { getSubscription, playConfigured, PRODUCT_ID } from "../_shared/googlePlay.ts";
import { summary } from "../_shared/allowance.ts";
import { accountRows, accountState, allowanceFor, TRIAL_DAYS } from "../_shared/account.ts";

const clip = (v: unknown, n: number) => (typeof v === "string" ? v.slice(0, n) : null);

Deno.serve(withRequestLog("app-sync", async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return fail("POST only", 405);

  let body: Record<string, unknown>;
  try { body = await req.json(); } catch { return fail("bad json"); }
  const deviceId = body.device_id;
  if (!isUuid(deviceId)) return fail("device_id must be a UUID");
  const db = admin();

  try {
    switch (body.action) {
      case "hello": return await hello(db, req, deviceId, body);
      case "referral": return await referral(db, req, deviceId, body);
      case "purchase": return await purchase(db, deviceId, body);
      case "cancel": return await cancel(db, deviceId, body);
      case "trial_start": return await trialStart(db, req, deviceId, body);
      case "crash": return await crash(db, deviceId, body);
      case "issue_report": return await issueReport(db, req, deviceId, body);
      case "refund_request": return await refundRequest(db, deviceId, body);
      case "consent": return await consent(db, req, deviceId, body);
      case "ai_report": return await aiReport(db, deviceId, body);
      case "usage": return await usage(db, deviceId, body);
      default: return fail("unknown action");
    }
  } catch (e) {
    console.error("app-sync", body.action, e);
    return fail("server error", 500);
  }
}));

async function hello(db: ReturnType<typeof admin>, req: Request, deviceId: string, b: Record<string, unknown>) {
  const user = await userFromRequest(db, req);
  const now = new Date().toISOString();
  const row: Record<string, unknown> = {
    id: deviceId,
    app_version: clip(b.app_version, 32),
    version_code: typeof b.version_code === "number" ? Math.trunc(b.version_code) : null,
    android_sdk: typeof b.android_sdk === "number" ? Math.trunc(b.android_sdk) : null,
    device_model: clip(b.device_model, 80),
    locale: clip(b.locale, 16),
    plan: isPlanKey(b.plan) ? b.plan : null,
    last_seen: now,
  };
  if (user) { row.user_id = user.id; row.email = user.email; }
  // The phone's hash ties reinstalls on one phone into one account for the AI allowance and the free trial.
  const hash = deviceHash(b);
  if (hash) row.device_hash = hash;
  // Pro on the server (higher AI limits) is never taken from the phone: pro_until is set only by a purchase this
  // function verified ("purchase" below), a test purchase when test payments are on, the Play webhook, or the owner.

  const { error: upErr } = await db.from("devices").upsert(row, { onConflict: "id" });
  if (upErr) throw upErr;
  if (user) await syncAccountGym(db, user.id, deviceId);
  await db.from("device_days").upsert({ device_id: deviceId, day: now.slice(0, 10) }, { onConflict: "device_id,day", ignoreDuplicates: true });

  const { data: dev } = await db.from("devices")
    .select("pro_until,granted_pro_until,trial_until,payments_tester,blocked,gym_id,ai_limit_override,first_seen,user_id,device_hash,gyms(name,referral_code)")
    .eq("id", deviceId).single();
  const config = await loadConfig(db, true);
  const trial = await trialStatus(db, hash, user?.id ?? null);
  // A trial still running for this phone or account (reinstall, new account sign-in) carries over to this install.
  if (dev && trial?.until && new Date(trial.until).getTime() !== (dev.trial_until ? new Date(dev.trial_until).getTime() : 0)) {
    await db.from("devices").update({ trial_until: trial.until }).eq("id", deviceId);
    dev.trial_until = trial.until;
  }
  // Pro the owner gave from the console, or a purchase this server verified, counts on every install of the account
  // (same sign-in, or the same phone after a reinstall): a new install or a new phone is Pro straight away.
  // Same rule as the AI allowance: leftover test-checkout Pro (test payments now off) doesn't count.
  const acctDev = { user_id: user?.id ?? dev?.user_id ?? null, device_hash: hash ?? dev?.device_hash ?? null };
  const accountPaid = await accountRows(db, deviceId, acctDev)
    .then((rows) => accountState(db, rows, acctDev, config["payments.mode"] === "test"))
    .then((st) => st.paidUntil).catch((e) => { console.error("account pro", e); return null; });
  const accountPro = accountPaid && accountPaid > Date.now() ? new Date(accountPaid) : null;
  const own = proUntil(dev);
  const until = accountPro && (!own || accountPro > own) ? accountPro : own;
  // The AI allowance ("₹X AI left this month"), shown in Pro and Settings. Never fails the sync.
  const allowance = await allowanceFor(db, config, deviceId, { user_id: user?.id ?? dev?.user_id ?? null, device_hash: hash ?? dev?.device_hash ?? null }, Date.now(), true)
    .then((a) => summary(a.window, a.decision, a.usage)).catch((e) => { console.error("allowance", e); return null; });
  const gym = (dev as { gyms?: { name: string; referral_code: string } | null } | null)?.gyms ?? null;
  const since = new Date(Date.now() - 60 * 864e5).toISOString();
  const { data: rr } = await db.from("refund_requests").select("status,owner_note,created_at,decided_at")
    .eq("device_id", deviceId).gt("created_at", since).order("created_at", { ascending: false }).limit(1).maybeSingle();

  return json({
    config,
    entitlement: {
      pro: !!until && until.getTime() > Date.now(),
      pro_until: until?.toISOString() ?? null,
      // The app unlocks Pro from this (with pro_until as the end): an owner grant or a verified purchase on any
      // install of the account. Play purchases on this phone are also checked by the app itself.
      granted: !!accountPro,
    },
    blocked: dev?.blocked ?? false,
    // Test payments (the fake checkout) apply only to installs the owner marked as payment testers.
    payments_tester: dev?.payments_tester ?? false,
    ai_daily_limit: dev?.ai_limit_override ?? null,
    gym: gym ? { name: gym.name, code: gym.referral_code } : null,
    referral_open_until: gym ? null : (await referralOpenUntil(db, config, user?.id ?? null, dev?.first_seen ?? now))?.toISOString() ?? null,
    trial,
    allowance,
    refund_request: rr ? { status: rr.status, note: rr.owner_note, created_at: rr.created_at } : null,
    server_time: now,
  });
}

// ---------------- Free trial ----------------
// One free trial per phone and per account, no payment details. The phone sends a hash of Android's app-specific
// device ID, which survives reinstalls and clearing app data, so the trial can't be repeated that way.
function deviceHash(b: Record<string, unknown>): string | null {
  return typeof b.device_hash === "string" && /^[0-9a-f]{64}$/.test(b.device_hash) ? b.device_hash : null;
}

async function findTrial(db: ReturnType<typeof admin>, hash: string, userId: string | null) {
  const { data } = await db.from("free_trials").select("ends_at")
    .or(userId ? `device_hash.eq.${hash},user_id.eq.${userId}` : `device_hash.eq.${hash}`)
    .order("ends_at", { ascending: false }).limit(1).maybeSingle();
  // Normalised to "…Z" ISO form, which the app parses.
  return data ? { ends_at: new Date(data.ends_at as string).toISOString() } : null;
}

/** For hello: whether this phone/account can still start a trial, and when a running one ends. Null for old apps. */
async function trialStatus(db: ReturnType<typeof admin>, hash: string | null, userId: string | null) {
  if (!hash) return null;
  const t = await findTrial(db, hash, userId);
  return { available: !t, until: t && new Date(t.ends_at).getTime() > Date.now() ? t.ends_at : null };
}

async function trialStart(db: ReturnType<typeof admin>, req: Request, deviceId: string, b: Record<string, unknown>) {
  const hash = deviceHash(b);
  if (!hash) return fail("device_hash required");
  const user = await userFromRequest(db, req);
  await db.from("devices").upsert({ id: deviceId, last_seen: new Date().toISOString() }, { onConflict: "id", ignoreDuplicates: true });

  let trial = await findTrial(db, hash, user?.id ?? null);
  const ipHash = await hashIp(req);
  if (!trial && ipHash) {
    // A script could make up phone IDs for endless trials, so cap new trials per network address per day.
    // Generous, because many phones share one address on mobile networks.
    const perIp = num((await loadConfig(db))["trial.per_ip_daily"], 10);
    const { count } = await db.from("free_trials").select("id", { count: "exact", head: true })
      .eq("ip_hash", ipHash).gte("started_at", new Date(Date.now() - 864e5).toISOString());
    if (perIp > 0 && (count ?? 0) >= perIp) {
      return fail("Free trials are busy on this network today. Try again tomorrow, or on another network.", 429, { code: "trial_ip_limit" });
    }
  }
  if (!trial) {
    const endsAt = new Date(Date.now() + TRIAL_DAYS * 864e5).toISOString();
    const { error } = await db.from("free_trials").insert({ device_hash: hash, user_id: user?.id ?? null, device_id: deviceId, ends_at: endsAt, ip_hash: ipHash });
    if (error && error.code !== "23505") throw error;
    // 23505: another request started it a moment ago; treat it as already started.
    trial = error ? await findTrial(db, hash, user?.id ?? null) : { ends_at: endsAt };
    if (error && !trial) throw error;
    if (!error) {
      await db.from("devices").update({ trial_until: endsAt }).eq("id", deviceId);
      return json({ ok: true, until: endsAt });
    }
  }
  // A trial already exists for this phone or account. Still running (e.g. reinstalled mid-trial): carry it over.
  if (new Date(trial!.ends_at).getTime() > Date.now()) {
    await db.from("devices").update({ trial_until: trial!.ends_at }).eq("id", deviceId);
    return json({ ok: true, until: trial!.ends_at, resumed: true });
  }
  return fail("This phone or account has already used its free trial.", 409, { code: "trial_used" });
}

/**
 * Last moment a gym code can still be entered: "referrals.window_days" (default 30) after the member's first install.
 * For a signed-in member the earliest install on their account counts, so reinstalling doesn't reopen the window.
 */
async function referralOpenUntil(db: ReturnType<typeof admin>, cfg: Record<string, unknown>, userId: string | null, deviceFirstSeen: string): Promise<Date | null> {
  const days = num(cfg["referrals.window_days"], 30);
  if (days <= 0) return null; // 0 = no limit
  let first = new Date(deviceFirstSeen).getTime();
  if (userId) {
    const { data } = await db.from("devices").select("first_seen").eq("user_id", userId).order("first_seen", { ascending: true }).limit(1);
    const t = data?.[0]?.first_seen ? new Date(data[0].first_seen as string).getTime() : NaN;
    if (!isNaN(t)) first = Math.min(first, t);
  }
  return new Date(first + days * 864e5);
}

/**
 * Keeps the install and the account in step: an install without a gym takes the account's gym (a reinstall or new
 * phone), and an account without a gym takes the gym its install was linked to by code.
 */
async function syncAccountGym(db: ReturnType<typeof admin>, userId: string, deviceId: string) {
  const [{ data: acc }, { data: dev }] = await Promise.all([
    db.from("account_gyms").select("gym_id,linked_at").eq("user_id", userId).maybeSingle(),
    db.from("devices").select("gym_id,referred_at").eq("id", deviceId).maybeSingle(),
  ]);
  if (acc && !dev?.gym_id) {
    await db.from("devices").update({ gym_id: acc.gym_id, referred_at: acc.linked_at, gym_source: "account" }).eq("id", deviceId).is("gym_id", null);
  } else if (!acc && dev?.gym_id) {
    await db.from("account_gyms").upsert({ user_id: userId, gym_id: dev.gym_id, device_id: deviceId, linked_at: dev.referred_at ?? new Date().toISOString() },
      { onConflict: "user_id", ignoreDuplicates: true });
  }
}

async function referral(db: ReturnType<typeof admin>, req: Request, deviceId: string, b: Record<string, unknown>) {
  const cfg = await loadConfig(db, true);
  if (cfg["referrals.enabled"] === false) return fail("Referral codes are switched off right now.");
  const code = typeof b.code === "string" ? b.code.trim().toUpperCase().replace(/[^A-Z0-9]/g, "") : "";
  if (code.length < 4) return fail("Enter the code your gym gave you.");
  const user = await userFromRequest(db, req);

  // Onboarding can send the code before the first check-in, so make sure the install row exists.
  await db.from("devices").upsert({ id: deviceId, last_seen: new Date().toISOString() }, { onConflict: "id", ignoreDuplicates: true });
  if (user) await db.from("devices").update({ user_id: user.id, email: user.email }).eq("id", deviceId).is("user_id", null);
  const { data: dev } = await db.from("devices").select("gym_id,first_seen").eq("id", deviceId).maybeSingle();
  if (!dev) return fail("Open the app once with internet first, then try again.");
  const { data: gym } = await db.from("gyms").select("id,name,referral_code").eq("referral_code", code).eq("active", true).maybeSingle();
  if (!gym) return fail("That code isn't valid. Check it with your gym.", 404, { code: "invalid" });

  const { data: acc } = user ? await db.from("account_gyms").select("gym_id").eq("user_id", user.id).maybeSingle() : { data: null };
  const linkedGym = dev.gym_id ?? acc?.gym_id ?? null;
  if (linkedGym && linkedGym !== gym.id) {
    const { data: other } = await db.from("gyms").select("name").eq("id", linkedGym).maybeSingle();
    return fail(`You're already linked to ${other?.name ?? "another gym"}. Ask FitDecoded support if this is wrong.`, 409, { code: "other_gym" });
  }
  if (!linkedGym) {
    const until = await referralOpenUntil(db, cfg, user?.id ?? null, dev.first_seen as string);
    if (until && until.getTime() < Date.now()) {
      return fail(`Gym codes can only be added within ${num(cfg["referrals.window_days"], 30)} days of installing the app.`, 409, { code: "window_closed" });
    }
  }

  const now = new Date().toISOString();
  if (dev.gym_id !== gym.id) {
    const { error } = await db.from("devices").update({ gym_id: gym.id, referred_at: now, gym_source: "code" }).eq("id", deviceId);
    if (error) throw error;
  }
  if (user && !acc) {
    await db.from("account_gyms").upsert({ user_id: user.id, gym_id: gym.id, device_id: deviceId, linked_at: now }, { onConflict: "user_id", ignoreDuplicates: true });
  }
  return json({ gym: { name: gym.name, code: gym.referral_code } });
}

async function purchase(db: ReturnType<typeof admin>, deviceId: string, b: Record<string, unknown>) {
  const provider = b.provider === "google_play" ? "google_play" : b.provider === "test" ? "test" : null;
  if (!provider) return fail("provider must be test or google_play");
  let plan = isPlanKey(b.plan) ? b.plan : null;
  let orderId = clip(b.order_id, 120);
  if (!orderId) return fail("order_id required");
  const token = clip(b.purchase_token, 400);

  // Real Play purchases are checked with Google when the service account is set up: fake or foreign tokens are
  // refused, and Google's own order ID, plan, price, expiry and test flag replace what the phone sent.
  let verified = false, playPrice: number | null = null, playExpiry: string | null = null, playTest = false;
  if (provider === "google_play" && playConfigured()) {
    if (!token) return fail("purchase_token required", 400);
    const sub = await getSubscription(token);
    if (!sub || sub.productId !== PRODUCT_ID) return fail("This purchase couldn't be verified with Google Play.", 402, { code: "unverified" });
    verified = true;
    orderId = sub.orderId ?? orderId;
    if (isPlanKey(sub.planKey)) plan = sub.planKey;
    playPrice = sub.priceInr; playExpiry = sub.expiry; playTest = sub.isTest;
  }

  const cfg = await loadConfig(db);
  if (provider === "test" && cfg["payments.mode"] !== "test") return fail("Test payments are switched off.", 403, { code: "test_off" });
  if (provider === "test") {
    const { data: t } = await db.from("devices").select("payments_tester").eq("id", deviceId).maybeSingle();
    if (!t?.payments_tester) return fail("Test payments are only for tester installs.", 403, { code: "not_tester" });
  }
  const plans = (cfg["plans"] ?? {}) as Record<string, { price_inr?: number; months?: number; period?: string }>;
  // Only Google's own price is trusted. Test purchases and Play purchases Google hasn't confirmed are priced from
  // the console's plan table, never from the request, so a made-up purchase can't inflate income.
  const amount = playPrice ?? num(plans[plan ?? ""]?.price_inr, 0);
  const feePct = provider === "google_play" ? num(cfg["payments.store_fee_percent"], 15) : 0;
  const cfgPlan = plans[plan ?? ""];
  const period = cfgPlan?.period ?? `P${Math.max(1, Math.round(num(cfgPlan?.months, 1)))}M`;
  const periodEnd = playExpiry ?? (typeof b.period_end === "string" && !isNaN(Date.parse(b.period_end))
    ? b.period_end
    : addPeriod(new Date(), period).toISOString());

  // Ensure the install row exists (purchase can arrive before hello on a flaky network).
  await db.from("devices").upsert({ id: deviceId, last_seen: new Date().toISOString() }, { onConflict: "id", ignoreDuplicates: true });

  const { data: existing } = await db.from("payments").select("id,device_id").eq("order_id", orderId).maybeSingle();
  if (!existing) {
    const { error } = await db.from("payments").insert({
      device_id: deviceId, provider, plan, amount_inr: amount,
      store_fee_inr: Math.round(amount * feePct) / 100,
      order_id: orderId, purchase_token: token,
      // License-tester purchases are real Play flows but no money moves, so they count as test.
      status: "paid", is_test: provider === "test" || playTest, verified, period_end: periodEnd,
    });
    if (error) throw error;
  }
  // A Google Play purchase gives server-side Pro only once Google has confirmed it. Without the Play service
  // account, anyone could post a made-up order and get Pro AI limits, so unverified purchases are only recorded.
  if (provider === "google_play" && !verified) return json({ ok: true, recorded: !existing, verified: false });

  // One subscription, one install: when the same purchase arrives from another install (reinstall, new phone, or a
  // shared token), Pro moves to the newest install and leaves the old one, unless the owner granted it there.
  if (existing?.device_id && existing.device_id !== deviceId) {
    await db.from("devices").update({ pro_until: null, plan: null }).eq("id", existing.device_id);
    await db.from("payments").update({ device_id: deviceId }).eq("id", existing.id);
  }
  const { data: dev } = await db.from("devices").select("pro_until").eq("id", deviceId).single();
  const cur = dev?.pro_until ? new Date(dev.pro_until).getTime() : 0;
  if (new Date(periodEnd).getTime() > cur) await db.from("devices").update({ pro_until: periodEnd, plan }).eq("id", deviceId);
  return json({ ok: true, recorded: !existing, verified: provider === "google_play" });
}

async function cancel(db: ReturnType<typeof admin>, deviceId: string, b: Record<string, unknown>) {
  const orderId = clip(b.order_id, 120);
  if (orderId) {
    await db.from("payments").update({ status: "cancelled" }).eq("order_id", orderId).eq("device_id", deviceId).eq("provider", "test");
  }
  // Only test subscriptions can be ended from the app; Play cancellations come from Play itself.
  const { data: play } = await db.from("payments").select("id").eq("device_id", deviceId).eq("provider", "google_play")
    .eq("status", "paid").gt("period_end", new Date().toISOString()).limit(1);
  if (!play?.length) await db.from("devices").update({ pro_until: null, plan: null }).eq("id", deviceId);
  return json({ ok: true });
}

async function crash(db: ReturnType<typeof admin>, deviceId: string, b: Record<string, unknown>) {
  const report = clip(b.report, 20_000);
  if (!report) return fail("report missing");
  // At most 20 reports per install per day, so a crash loop can't flood the table.
  const since = new Date(Date.now() - 86_400_000).toISOString();
  const { count } = await db.from("crash_reports").select("id", { count: "exact", head: true }).eq("device_id", deviceId).gte("created_at", since);
  if ((count ?? 0) >= 20) return json({ ok: true, stored: false });
  const { data: dev } = await db.from("devices").select("id").eq("id", deviceId).maybeSingle();
  const { error } = await db.from("crash_reports").insert({
    device_id: dev ? deviceId : null,
    app_version: clip(b.app_version, 32),
    version_code: typeof b.version_code === "number" ? Math.trunc(b.version_code) : null,
    device_model: clip(b.device_model, 80),
    android_sdk: typeof b.android_sdk === "number" ? Math.trunc(b.android_sdk) : null,
    report,
  });
  if (error) throw error;
  return json({ ok: true, stored: true });
}

const ISSUE_CATEGORIES = new Set(["bug", "data", "ui", "performance", "other"]);

/** Public app feedback, protected by strict validation and a per-install daily limit. */
async function issueReport(db: ReturnType<typeof admin>, req: Request, deviceId: string, b: Record<string, unknown>) {
  const category = typeof b.category === "string" && ISSUE_CATEGORIES.has(b.category) ? b.category : null;
  const title = clip(b.title, 160)?.trim() ?? "";
  const description = clip(b.description, 5000)?.trim() ?? "";
  if (!category) return fail("Choose an issue type.");
  if (title.length < 3) return fail("Add a short title (at least 3 characters).");
  if (description.length < 5) return fail("Describe what happened (at least 5 characters).");

  const since = new Date(Date.now() - 86_400_000).toISOString();
  const { count } = await db.from("issue_reports").select("id", { count: "exact", head: true }).eq("device_id", deviceId).gte("created_at", since);
  if ((count ?? 0) >= 10) return fail("You've sent the maximum of 10 issue reports today. Try again tomorrow.", 429);
  const ipHash = await hashIssueIp(req);
  if (ipHash) {
    const { data: allowed, error } = await db.rpc("claim_issue_report", { p_ip_hash: ipHash });
    if (error) throw error;
    if (allowed !== true) return fail("Issue reports are temporarily limited from this network. Try again tomorrow.", 429);
  }

  const { error } = await db.from("issue_reports").insert({
    device_id: deviceId,
    category,
    page: clip(b.page, 160)?.trim() || "unknown",
    title,
    description,
    expected_behavior: clip(b.expected_behavior, 2000)?.trim() || null,
    reproduction_steps: clip(b.reproduction_steps, 3000)?.trim() || null,
    app_version: clip(b.app_version, 32),
    version_code: typeof b.version_code === "number" ? Math.trunc(b.version_code) : null,
    device_model: clip(b.device_model, 80),
    android_sdk: typeof b.android_sdk === "number" ? Math.max(1, Math.min(100, Math.trunc(b.android_sdk))) : null,
    locale: clip(b.locale, 32),
  });
  if (error) throw error;
  return json({ ok: true, stored: true });
}

/** The raw address is never stored; the salted hash is used only for short-lived issue report rate limits. */
async function hashIssueIp(req: Request): Promise<string | null> {
  const ip = (req.headers.get("cf-connecting-ip") ?? req.headers.get("x-forwarded-for")?.split(",")[0] ?? "").trim();
  if (!ip) return null;
  const salt = Deno.env.get("ISSUE_IP_SALT") ?? Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "fitdecoded";
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(`${salt}:${ip}`));
  return Array.from(new Uint8Array(digest), (b) => b.toString(16).padStart(2, "0")).join("").slice(0, 32);
}

/** "Request a refund" from the app: queued for the owner, who refunds or declines it in the console. */
async function refundRequest(db: ReturnType<typeof admin>, deviceId: string, b: Record<string, unknown>) {
  const reason = clip(b.reason, 1000)?.trim() || null;
  const { data: pay } = await db.from("payments").select("id,provider,is_test,paid_at").eq("device_id", deviceId)
    .eq("status", "paid").order("paid_at", { ascending: false }).limit(1).maybeSingle();
  if (!pay) return fail("We couldn't find a payment from this phone to refund.", 404, { code: "no_payment" });
  const { data: open } = await db.from("refund_requests").select("id").eq("device_id", deviceId).eq("status", "pending").limit(1);
  if (open?.length) return json({ ok: true, already: true });
  const { error } = await db.from("refund_requests").insert({ device_id: deviceId, payment_id: pay.id, reason });
  if (error) throw error;
  return json({ ok: true });
}

const CONSENT_TYPES = new Set(["privacy_policy", "health_data", "ai_cloud", "barcode_lookup", "usage_analytics"]);

/**
 * Consent ledger: the app sends each consent the user gave or withdrew (privacy policy, on-phone health data, cloud
 * AI, barcode lookup) with the policy version shown. Rows are append-only. Only the consent is stored, never the
 * health data it covers.
 */
async function consent(db: ReturnType<typeof admin>, req: Request, deviceId: string, b: Record<string, unknown>) {
  const list = Array.isArray(b.consents) ? b.consents.slice(0, 20) : [];
  const user = await userFromRequest(db, req);
  const rows = [];
  for (const raw of list) {
    if (!raw || typeof raw !== "object") continue;
    const c = raw as Record<string, unknown>;
    const type = typeof c.type === "string" ? c.type : "";
    if (!CONSENT_TYPES.has(type) || typeof c.granted !== "boolean") continue;
    const at = typeof c.at === "string" && !isNaN(Date.parse(c.at)) ? new Date(c.at) : null;
    rows.push({
      device_id: deviceId,
      user_id: user?.id ?? null,
      consent_type: type,
      granted: c.granted,
      policy_version: clip(c.policy_version, 32) ?? "unknown",
      app_version: clip(b.app_version, 32),
      locale: clip(b.locale, 16),
      // A phone clock far in the future is ignored.
      client_time: at && at.getTime() <= Date.now() + 864e5 ? at.toISOString() : null,
    });
  }
  if (!rows.length) return fail("no valid consents");
  // The install row must exist for the foreign key (consent can be sent before the first hello).
  await db.from("devices").upsert({ id: deviceId, last_seen: new Date().toISOString() }, { onConflict: "id", ignoreDuplicates: true });
  const { error } = await db.from("user_consents").insert(rows);
  if (error) throw error;
  return json({ ok: true, stored: rows.length });
}

const REPORT_FEATURES = new Set(["coach", "recipes", "body_photo", "workout_plan", "food_photo", "other"]);
const REPORT_REASONS = new Set(["offensive", "unsafe", "wrong", "other"]);

/** A user flagged an AI answer. At most 30 reports per install per day. */
async function aiReport(db: ReturnType<typeof admin>, deviceId: string, b: Record<string, unknown>) {
  const feature = typeof b.feature === "string" && REPORT_FEATURES.has(b.feature) ? b.feature : "other";
  const reason = typeof b.reason === "string" && REPORT_REASONS.has(b.reason) ? b.reason : null;
  if (!reason) return fail("reason missing");
  const since = new Date(Date.now() - 864e5).toISOString();
  const { count } = await db.from("ai_reports").select("id", { count: "exact", head: true }).eq("device_id", deviceId).gte("created_at", since);
  if ((count ?? 0) >= 30) return json({ ok: true, stored: false });
  await db.from("devices").upsert({ id: deviceId, last_seen: new Date().toISOString() }, { onConflict: "id", ignoreDuplicates: true });
  const { error } = await db.from("ai_reports").insert({
    device_id: deviceId, feature, reason,
    note: clip(b.note, 1000)?.trim() || null,
    ai_text: clip(b.ai_text, 6000),
    app_version: clip(b.app_version, 32),
  });
  if (error) throw error;
  return json({ ok: true, stored: true });
}

const TOOL_ID = /^[a-z0-9_]{1,40}$/;

/**
 * Feature-usage counts from installs whose user turned on "Share usage analytics". Each item is one feature on one
 * day: how many times its page was opened and how many one-tap logs were made. Only names and counts arrive here,
 * never health data. Counts add up per install, day and feature (record_feature_usage), and only the last 14 days
 * are accepted so a phone that was offline for a while can still catch up without rewriting old history.
 */
async function usage(db: ReturnType<typeof admin>, deviceId: string, b: Record<string, unknown>) {
  const list = Array.isArray(b.items) ? b.items.slice(0, 200) : [];
  const oldest = new Date(Date.now() - 14 * 86_400_000).toISOString().slice(0, 10);
  const newest = new Date(Date.now() + 86_400_000).toISOString().slice(0, 10);
  const items = [];
  for (const raw of list) {
    if (!raw || typeof raw !== "object") continue;
    const it = raw as Record<string, unknown>;
    const day = typeof it.day === "string" && /^\d{4}-\d{2}-\d{2}$/.test(it.day) ? it.day : null;
    const tool = typeof it.tool === "string" && TOOL_ID.test(it.tool) ? it.tool : null;
    const opens = Math.min(Math.max(Math.trunc(num(it.opens, 0)), 0), 1000);
    const logs = Math.min(Math.max(Math.trunc(num(it.logs, 0)), 0), 1000);
    if (!day || !tool || day < oldest || day > newest || opens + logs === 0) continue;
    items.push({ day, tool, opens, logs });
  }
  if (!items.length) return json({ ok: true, stored: 0 });
  // The install row must exist for the foreign key (usage can be sent before the first hello).
  await db.from("devices").upsert({ id: deviceId, last_seen: new Date().toISOString() }, { onConflict: "id", ignoreDuplicates: true });
  const { error } = await db.rpc("record_feature_usage", { p_device: deviceId, p_app_version: clip(b.app_version, 32), p_items: items });
  if (error) throw error;
  return json({ ok: true, stored: items.length });
}
