// ai-proxy: the app's built-in AI. The Gemini key lives only here (secret GEMINI_API_KEY), never in the APK.
//
// POST JSON { device_id, feature, system, prompt, image_base64?, json? }  ->  { text, model, used_today, limit, cached? }
//
// Every subscriber gets every standard AI feature; cost is protected on the server (all limits in the console):
//   * per-feature model choice: an economical model for routine tasks, the main model for photos and plans;
//   * input size and output-token caps per feature; the coach sends only the last few messages (app side);
//   * a shared cache for answers that are the same for everyone (typed foods), never for personal requests;
//   * duplicate protection (a double tap is paid once) and retries across models;
//   * temporary fair-use limits per minute / hour / day against spam and scripts, not permanent locks;
//   * a monthly budget that alerts the owner at 70 / 90 / 100% and switches to the economical model at 100%.
//     AI only stops at the budget if the owner turns on "Hard stop at budget".
// Every call is logged in ai_usage with tokens and estimated cost. Prompts and images are NOT stored.
import { admin, cors, fail, isUuid, json, loadConfig, num, proUntil, withRequestLog } from "../_shared/util.ts";

const MAX_PROMPT = 60_000;
const MAX_IMAGE_B64 = 4_000_000;

type Prices = Record<string, { input: number; output: number }>;
type Db = ReturnType<typeof admin>;
type Config = Record<string, unknown>;

Deno.serve(withRequestLog("ai-proxy", async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return fail("POST only", 405);
  const key = Deno.env.get("GEMINI_API_KEY");
  if (!key) return fail("AI isn't set up on the server yet.", 503, { code: "not_configured" });

  let b: Record<string, unknown>;
  try { b = await req.json(); } catch { return fail("bad json"); }
  const deviceId = b.device_id;
  if (!isUuid(deviceId)) return fail("device_id must be a UUID");
  const feature = typeof b.feature === "string" ? b.feature.slice(0, 40) : "other";
  const system = typeof b.system === "string" ? b.system : "";
  const prompt = typeof b.prompt === "string" ? b.prompt : "";
  const image = typeof b.image_base64 === "string" && b.image_base64.length > 0 ? b.image_base64 : null;
  const wantJson = b.json === true;
  if (!prompt) return fail("prompt required");
  if (system.length + prompt.length > MAX_PROMPT) return fail("Request is too long.", 413);
  if (image && image.length > MAX_IMAGE_B64) return fail("Image is too large.", 413);

  const db = admin();
  const cfg = await loadConfig(db);
  if (cfg["ai.enabled"] === false) return fail("AI is switched off right now. Please try again later.", 403, { code: "disabled" });
  const features = (cfg["ai.features"] ?? {}) as Record<string, boolean>;
  if (features[feature] === false) return fail("This AI feature is switched off right now.", 403, { code: "feature_disabled" });

  const { data: dev } = await db.from("devices").select("blocked,pro_until,granted_pro_until,ai_limit_override,user_id").eq("id", deviceId).maybeSingle();
  if (!dev) return fail("Open the app with internet once, then try again.", 403, { code: "unknown_device" });
  if (dev.blocked) return fail("AI isn't available on this install.", 403, { code: "blocked" });
  const userId = (dev.user_id as string | null) ?? null;

  // ── Fair use: temporary limits only ─────────────────────────────────────────────────────────
  const now = Date.now();
  const until = proUntil(dev);
  const isPro = !!until && until.getTime() > now;
  const limit = dev.ai_limit_override ?? (isPro ? num(cfg["ai.daily_limit_pro"], 100) : num(cfg["ai.daily_limit_free"], 10));
  const dayStart = new Date(); dayStart.setUTCHours(0, 0, 0, 0);
  const { count: usedToday } = await db.from("ai_usage").select("id", { count: "exact", head: true })
    .eq("device_id", deviceId).eq("ok", true).eq("cached", false).gte("created_at", dayStart.toISOString());
  if ((usedToday ?? 0) >= limit) {
    return fail(isPro ? `You've used today's ${limit} AI requests. They reset at midnight (UTC).`
      : `You've used today's ${limit} free AI requests. Upgrade to Pro for more, or try again tomorrow.`, 429, { code: "limit", limit });
  }
  if (dev.ai_limit_override == null) {
    const perMinute = num(cfg["ai.burst_per_minute"], 6);
    const perHour = num(cfg["ai.burst_per_hour"], 40);
    if (perMinute > 0 && await countSince(db, deviceId, now - 60_000) >= perMinute) {
      return fail("You're going a bit fast. Please wait a minute and try again.", 429, { code: "slow_down", retry_after_s: 60 });
    }
    if (perHour > 0 && await countSince(db, deviceId, now - 3_600_000) >= perHour) {
      return fail("You've made a lot of AI requests in the last hour. Please take a short break and try again soon.", 429, { code: "fair_use", retry_after_s: 900 });
    }
  }
  // Install IDs are free to make, so a script could create new ones for endless free AI. Cap how many different
  // free installs may use AI from one network address per day. Pro and owner-set limits are not affected.
  const ipHash = await hashIp(req);
  const perIp = num(cfg["ai.free_installs_per_ip"], 20);
  if (!isPro && dev.ai_limit_override == null && ipHash && perIp > 0) {
    // Counted in the database: a plain select stops at the API's 1000-row cap and undercounts busy networks.
    let installs = 0, includesDevice = false;
    const { data: ipRow, error: ipErr } = await db.rpc("ai_ip_installs", { p_ip_hash: ipHash, p_since: dayStart.toISOString(), p_device: deviceId }).maybeSingle();
    if (!ipErr && ipRow) {
      const r = ipRow as { installs: number; includes_device: boolean };
      installs = Number(r.installs ?? 0); includesDevice = !!r.includes_device;
    } else {
      // Older database without the function: fall back to the capped select.
      const { data: rows } = await db.from("ai_usage").select("device_id").eq("ip_hash", ipHash)
        .gte("created_at", dayStart.toISOString()).limit(5000);
      const set = new Set((rows ?? []).map((r) => r.device_id as string | null).filter((d): d is string => !!d));
      installs = set.size; includesDevice = set.has(deviceId);
    }
    if (!includesDevice && installs >= perIp) {
      return fail("Free AI is busy on this network today. Try again tomorrow, or upgrade to Pro.", 429, { code: "ip_limit" });
    }
  }
  const globalLimit = num(cfg["ai.daily_global_limit"], 0);
  if (globalLimit > 0) {
    const { count } = await db.from("ai_usage").select("id", { count: "exact", head: true }).eq("cached", false).gte("created_at", dayStart.toISOString());
    if ((count ?? 0) >= globalLimit) return fail("AI is very busy today. Please try again tomorrow.", 429, { code: "global_limit" });
  }

  // ── Budget: alert and economise, don't switch AI off (unless the owner chose a hard stop) ─────
  const budget = num(cfg["ai.monthly_budget_inr"], 0);
  const monthSpent = budget > 0 ? await spentThisMonth(db) : 0;
  const overBudget = budget > 0 && monthSpent >= budget;
  if (overBudget && cfg["ai.hard_stop_at_budget"] === true) {
    return fail("AI is paused for this month. Please try again later.", 429, { code: "budget" });
  }

  // ── Model choice and output cap ─────────────────────────────────────────────────────────────
  const main = typeof cfg["ai.model"] === "string" ? cfg["ai.model"] as string : "gemini-3.5-flash";
  const economyModel = typeof cfg["ai.economy_model"] === "string" && cfg["ai.economy_model"] ? cfg["ai.economy_model"] as string : null;
  const economyFeatures = strList(cfg["ai.economy_features"]);
  const economy = !!economyModel && (economyFeatures.includes(feature) || (overBudget && cfg["ai.over_budget_economy"] !== false));
  const fallbacks = strList(cfg["ai.fallback_models"]);
  const models = [...new Set([...(economy ? [economyModel!] : []), main, ...fallbacks])];
  const caps = (cfg["ai.max_output_tokens"] ?? {}) as Record<string, number>;
  const maxOut = num(caps[feature] ?? caps["default"], 2048);

  // ── Shared cache: only requests that are the same for everyone (no image, feature listed) ──
  const cacheable = !image && strList(cfg["ai.cache_features"]).includes(feature);
  const cacheKey = cacheable ? await sha256(`${feature}|${models[0]}|${wantJson}|${system}|${prompt}`) : null;
  if (cacheKey) {
    const ttlH = num(cfg["ai.cache_ttl_hours"], 720);
    const { data: hit } = await db.from("ai_cache").select("answer,model,hits")
      .eq("key", cacheKey).gte("created_at", new Date(now - ttlH * 3_600_000).toISOString()).maybeSingle();
    if (hit) {
      await db.from("ai_cache").update({ hits: Number(hit.hits ?? 0) + 1 }).eq("key", cacheKey);
      await db.from("ai_usage").insert({
        device_id: deviceId, user_id: userId, feature, model: hit.model, ok: true, cached: true, economy,
        latency_ms: Date.now() - now, has_image: false, ip_hash: ipHash,
      });
      return json({ text: hit.answer, model: hit.model, used_today: usedToday ?? 0, limit, cached: true });
    }
  }

  // ── Duplicate protection: the same request from the same install, still running ────────────
  const requestKey = await sha256(`${feature}|${wantJson}|${system}|${prompt}|${image ? `${image.length}:${image.slice(0, 256)}:${image.slice(-256)}` : ""}`);
  const { data: claimed } = await db.rpc("ai_claim_request", { p_device: deviceId, p_key: requestKey });
  if (claimed === false) {
    return fail("Still working on your previous request. One moment, please.", 409, { code: "duplicate" });
  }

  try {
    const started = Date.now();
    let lastErr = "Gemini is busy right now";
    let status = 503;
    for (const model of models) {
      let cap = maxOut;
      for (let attempt = 0; attempt < 2; attempt++) {
        if (attempt > 0) await new Promise((r) => setTimeout(r, 1000));
        const payload = JSON.stringify({
          systemInstruction: system ? { parts: [{ text: system }] } : undefined,
          contents: [{ role: "user", parts: [...(image ? [{ inline_data: { mime_type: "image/jpeg", data: image } }] : []), { text: prompt }] }],
          generationConfig: { temperature: 0.3, maxOutputTokens: cap, ...(wantJson ? { responseMimeType: "application/json" } : {}) },
        });
        let resp: Response;
        try {
          resp = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`, {
            method: "POST", headers: { "Content-Type": "application/json", "x-goog-api-key": key }, body: payload,
          });
        } catch {
          lastErr = "Can't reach Gemini right now."; continue;
        }
        const text = await resp.text();
        if (resp.ok) {
          const data = JSON.parse(text);
          const cand = data.candidates?.[0];
          const answer = (cand?.content?.parts ?? []).map((p: { text?: string }) => p.text ?? "").join("");
          const u = data.usageMetadata ?? {};
          const inTok = Number(u.promptTokenCount ?? 0);
          const outTok = Number(u.candidatesTokenCount ?? 0) + Number(u.thoughtsTokenCount ?? 0);
          const inr = costInr(cfg, model, inTok, outTok);
          await db.from("ai_usage").insert({
            device_id: deviceId, user_id: userId, feature, model, input_tokens: inTok, output_tokens: outTok,
            cost_usd: inr / num(cfg["fx.usd_inr"], 84), cost_inr: inr, ok: !!answer, economy,
            error: answer ? null : (cand?.finishReason === "MAX_TOKENS" ? "output cap reached" : "empty answer"),
            latency_ms: Date.now() - started, has_image: !!image, ip_hash: ipHash,
          });
          if (budget > 0) await budgetAlerts(db, cfg, budget, monthSpent, monthSpent + inr);
          if (!answer && cand?.finishReason === "MAX_TOKENS" && attempt === 0) { cap = cap * 2; continue; }
          if (!answer) return fail("Gemini returned no answer", 502);
          if (cacheKey) {
            await db.from("ai_cache").upsert({ key: cacheKey, feature, model, answer, hits: 0, created_at: new Date().toISOString() }, { onConflict: "key" });
            if (Math.random() < 0.02) await db.from("ai_cache").delete().lt("created_at", new Date(now - num(cfg["ai.cache_ttl_hours"], 720) * 3_600_000).toISOString());
          }
          return json({ text: answer, model, used_today: (usedToday ?? 0) + 1, limit });
        }
        if (resp.status === 404) { lastErr = `Model ${model} isn't available.`; break; }
        if (resp.status === 402) {
          // Google AI Studio prepaid credits are used up: nothing works until the owner tops up.
          await logError(db, deviceId, userId, feature, model, "Gemini credits depleted (402): top up billing in AI Studio", started, !!image);
          return fail("AI is temporarily unavailable. Please try again later.", 503, { code: "provider_billing" });
        }
        if (resp.status === 429) { lastErr = "AI rate limit reached. Try again in a minute."; status = 429; break; }
        if (resp.status >= 500) { lastErr = `Gemini is busy right now (error ${resp.status}).`; continue; }
        // 400/403: bad request or bad key. Don't try other models.
        console.error("gemini", resp.status, text.slice(0, 300));
        let reason = "";
        try { reason = String(JSON.parse(text)?.error?.message ?? "").slice(0, 200); } catch { /* not JSON */ }
        await logError(db, deviceId, userId, feature, model, `Gemini ${resp.status}: ${reason}`, started, !!image);
        return fail("The AI couldn't handle that request.", 502);
      }
    }
    await logError(db, deviceId, userId, feature, models[0], lastErr, started, !!image);
    return fail(lastErr, status);
  } finally {
    await db.from("ai_inflight").delete().eq("device_id", deviceId).eq("request_key", requestKey);
  }
}));

function strList(v: unknown): string[] {
  return Array.isArray(v) ? v.filter((x): x is string => typeof x === "string" && x.length > 0) : [];
}

function costInr(cfg: Config, model: string, inTok: number, outTok: number): number {
  const prices = (cfg["ai.prices_usd_per_million"] ?? {}) as Prices;
  const p = prices[model] ?? prices["default"] ?? { input: 0.3, output: 2.5 };
  return ((inTok * p.input + outTok * p.output) / 1_000_000) * num(cfg["fx.usd_inr"], 84);
}

async function countSince(db: Db, deviceId: string, sinceMs: number): Promise<number> {
  const { count } = await db.from("ai_usage").select("id", { count: "exact", head: true })
    .eq("device_id", deviceId).eq("cached", false).gte("created_at", new Date(sinceMs).toISOString());
  return count ?? 0;
}

async function spentThisMonth(db: Db): Promise<number> {
  const monthStart = new Date(Date.UTC(new Date().getUTCFullYear(), new Date().getUTCMonth(), 1)).toISOString();
  // Summed in the database: the API returns at most 1000 rows per select (max_rows), whatever .limit() asks for,
  // so adding up rows here stopped counting after ~1000 AI calls and the budget was never reached.
  const { data: sum, error } = await db.rpc("ai_cost_since", { p_since: monthStart });
  if (!error) return Number(sum ?? 0);
  const { data } = await db.from("ai_usage").select("cost_inr").gte("created_at", monthStart).limit(100_000);
  return (data ?? []).reduce((s, r) => s + Number(r.cost_inr ?? 0), 0);
}

/**
 * Records a console alert the first time this month's AI cost crosses each level (70 / 90 / 100% by default),
 * and emails the owner when BREVO_API_KEY is set and an alert email is configured.
 */
async function budgetAlerts(db: Db, cfg: Config, budget: number, before: number, after: number) {
  const levels = Array.isArray(cfg["ai.budget_alert_levels"]) ? (cfg["ai.budget_alert_levels"] as unknown[]).map(Number).filter((n) => n > 0) : [70, 90, 100];
  const crossed = levels.filter((l) => before * 100 < l * budget && after * 100 >= l * budget);
  if (!crossed.length) return;
  const period = new Date().toISOString().slice(0, 7);
  for (const level of crossed) {
    const message = level >= 100
      ? `AI cost this month has reached ₹${after.toFixed(0)}, ${level}% of the ₹${budget} budget. AI is still on${cfg["ai.over_budget_economy"] !== false ? " and now uses the economical model for every feature" : ""}. Review usage in the console.`
      : `AI cost this month has reached ₹${after.toFixed(0)}, ${level}% of the ₹${budget} budget.`;
    const { error } = await db.from("owner_alerts").insert({ kind: "ai_budget", level, period, message });
    if (error) continue; // already alerted for this level this month
    const sent = await emailOwner(cfg, `FitDecoded: AI budget ${level}% used`, message);
    if (sent) await db.from("owner_alerts").update({ emailed: true }).eq("kind", "ai_budget").eq("period", period).eq("level", level);
  }
}

async function emailOwner(cfg: Config, subject: string, text: string): Promise<boolean> {
  const apiKey = Deno.env.get("BREVO_API_KEY");
  const to = typeof cfg["ai.alert_email"] === "string" ? (cfg["ai.alert_email"] as string).trim() : "";
  if (!apiKey || !to) return false;
  try {
    const r = await fetch("https://api.brevo.com/v3/smtp/email", {
      method: "POST",
      headers: { "api-key": apiKey, "Content-Type": "application/json", accept: "application/json" },
      body: JSON.stringify({ sender: { name: "FitDecoded", email: to }, to: [{ email: to }], subject, textContent: text }),
    });
    return r.ok;
  } catch { return false; }
}

async function sha256(s: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(s));
  return Array.from(new Uint8Array(digest), (b) => b.toString(16).padStart(2, "0")).join("");
}

/** Salted SHA-256 of the caller's address (first hop of x-forwarded-for). The raw address is never stored. */
async function hashIp(req: Request): Promise<string | null> {
  const ip = (req.headers.get("cf-connecting-ip") ?? req.headers.get("x-forwarded-for")?.split(",")[0] ?? "").trim();
  if (!ip) return null;
  const salt = Deno.env.get("AI_IP_SALT") ?? Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "fitdecoded";
  return (await sha256(`${salt}:${ip}`)).slice(0, 32);
}

async function logError(db: Db, deviceId: string, userId: string | null, feature: string, model: string, error: string, started: number, hasImage: boolean) {
  await db.from("ai_usage").insert({ device_id: deviceId, user_id: userId, feature, model, ok: false, error, latency_ms: Date.now() - started, has_image: hasImage });
}
