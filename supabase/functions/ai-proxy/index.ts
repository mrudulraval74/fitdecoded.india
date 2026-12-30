// ai-proxy: the app's built-in AI. The Gemini key lives only here (secret GEMINI_API_KEY), never in the APK.
//
// POST JSON { device_id, feature, system, prompt, image_base64?, json? }
//   -> { text, model, cached?, sources?, search_html?, allowance: { tier, period, limit_inr, left_inr, resets_at, cheap_mode } }
//
// Each account has an AI allowance in rupees (see _shared/allowance.ts): trial ₹3 in total, free ₹5 a month,
// Weekly ₹10 a week, every other paid plan ₹40 a month. Each call's real cost is deducted. A paid account that runs
// out moves to the cheap model; trial and free accounts stop until the reset. Cost is also protected by:
//   * one cheap default model (Gemini Flash-Lite) for text, chat and tips; the better model only for meal photos
//     and AI plans, only for paid accounts with allowance left;
//   * capped "thinking" per model (ai.thinking_level);
//   * input size and output-token caps per feature; the coach sends only the last few messages (app side);
//   * a shared cache for answers that are the same for everyone (typed foods), never for personal requests;
//   * internet search only for typed foods that aren't in the app's list (food_web), only with allowance left;
//   * duplicate protection (a double tap is paid once) and retries across models;
//   * temporary fair-use limits per minute / hour / day against spam and scripts, not permanent locks;
//   * a shared monthly ceiling on trial and free AI spend; paid accounts are never held back by it;
//   * a monthly budget that alerts the owner at 70 / 90 / 100% and turns the better model off at 100%.
//     "Hard stop at budget" pauses AI for trial and free accounts only; paid accounts keep the cheap model.
// Every call is logged in ai_usage with tokens and estimated cost. Prompts and images are NOT stored.
import { admin, cors, fail, hashIp, isUuid, json, loadConfig, num, sha256, withRequestLog } from "../_shared/util.ts";
import { monthStart, stopMessage, summary, underFreeCeiling, usePremium } from "../_shared/allowance.ts";
import { allowanceFor, freeTierSpend } from "../_shared/account.ts";
import { DEFAULT_FREE_LOOKUPS, DEFAULT_SEARCH_USD, mayUseWeb, PLAIN_FEATURE, searchCostInr, WEB_FEATURE, webResult } from "../_shared/webSearch.ts";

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
  // Switching off "Internet search" only (food_web) still answers, as a plain estimate; see mayUseWeb below.
  if (features[feature === WEB_FEATURE ? PLAIN_FEATURE : feature] === false) return fail("This AI feature is switched off right now.", 403, { code: "feature_disabled" });

  const { data: dev } = await db.from("devices").select("blocked,ai_limit_override,user_id,device_hash").eq("id", deviceId).maybeSingle();
  if (!dev) return fail("Open the app with internet once, then try again.", 403, { code: "unknown_device" });
  if (dev.blocked) return fail("AI isn't available on this install.", 403, { code: "blocked" });
  const userId = (dev.user_id as string | null) ?? null;

  const now = Date.now();
  const dayStart = new Date(now); dayStart.setUTCHours(0, 0, 0, 0);
  const override = dev.ai_limit_override as number | null;

  // ── Allowance: ₹ per account ────────────────────────────────────────────────────────────────
  const { window: win, decision } = await allowanceFor(db, cfg, deviceId, dev, now);
  const tier = win.tier;
  const isPaid = tier === "paid" || tier === "weekly";
  const allowanceInfo = summary(win, decision);
  // An owner-set limit on this install takes over from the allowance (e.g. a tester given extra AI).
  if (decision.action === "stop" && override == null) {
    return fail(stopMessage(win), 429, { code: "allowance", allowance: allowanceInfo });
  }

  // ── Fair use: temporary limits only ─────────────────────────────────────────────────────────
  // A daily request cap applies to free accounts (and to installs the owner set a limit on), not to trial or paid.
  const limit = override ?? (tier === "free" ? num(cfg["ai.daily_limit_free"], 10) : 0);
  let usedToday = 0;
  if (override != null || limit > 0) {
    const { count } = await db.from("ai_usage").select("id", { count: "exact", head: true })
      .eq("device_id", deviceId).eq("ok", true).eq("cached", false).gte("created_at", dayStart.toISOString());
    usedToday = count ?? 0;
    if (usedToday >= limit) {
      return fail(`You've used today's ${limit} free AI requests. Try again tomorrow, or go Pro for more.`, 429, { code: "limit", limit, allowance: allowanceInfo });
    }
  }
  if (override == null) {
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
  // free installs may use AI from one network address per day. Trial installs count as free here, since trials
  // are free to start too. Paid accounts and owner-set limits are not affected.
  const ipHash = await hashIp(req);
  const perIp = num(cfg["ai.free_installs_per_ip"], 20);
  if (!isPaid && override == null && ipHash && perIp > 0) {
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
  // Limits for everyone together hold back trial and free accounts only: paid accounts are always served first.
  if (!isPaid) {
    const globalLimit = num(cfg["ai.daily_global_limit"], 0);
    if (globalLimit > 0) {
      const { count } = await db.from("ai_usage").select("id", { count: "exact", head: true }).eq("cached", false).gte("created_at", dayStart.toISOString());
      if ((count ?? 0) >= globalLimit) return fail("AI is very busy today. Please try again tomorrow.", 429, { code: "global_limit" });
    }
    const ceiling = num(cfg["ai.free_monthly_ceiling_inr"], 0);
    if (ceiling > 0 && !underFreeCeiling(tier, await freeTierSpend(db, monthStart(now)), ceiling)) {
      return fail("Free AI is paused for the rest of this month. Go Pro to keep using AI.", 429, { code: "free_ceiling", allowance: allowanceInfo });
    }
  }

  // ── Budget: alert, and turn the better model off; only trial and free AI can be stopped ───────
  const budget = num(cfg["ai.monthly_budget_inr"], 0);
  const monthSpent = budget > 0 ? await spentThisMonth(db) : 0;
  const overBudget = budget > 0 && monthSpent >= budget;
  if (overBudget && cfg["ai.hard_stop_at_budget"] === true && !isPaid) {
    return fail("AI is paused for this month. Please try again later.", 429, { code: "budget" });
  }

  // ── Model choice and output cap ─────────────────────────────────────────────────────────────
  // The cheap model for everything; the better model only for paid accounts' meal photos and AI plans.
  const main = typeof cfg["ai.model"] === "string" && cfg["ai.model"] ? cfg["ai.model"] as string : "gemini-3.1-flash-lite";
  const premiumModel = typeof cfg["ai.premium_model"] === "string" && cfg["ai.premium_model"] ? cfg["ai.premium_model"] as string : null;
  const premium = !!premiumModel && usePremium(win, decision, feature, strList(cfg["ai.premium_features"]),
    overBudget && cfg["ai.over_budget_economy"] !== false);
  const economy = !premium;
  const fallbacks = strList(cfg["ai.fallback_models"]);
  const models = [...new Set([...(premium ? [premiumModel!] : []), main, ...fallbacks])];
  const caps = (cfg["ai.max_output_tokens"] ?? {}) as Record<string, number>;
  const maxOut = num(caps[feature] ?? caps["default"], 2048);
  let web = mayUseWeb(feature, features[WEB_FEATURE] !== false, decision.action === "full", overBudget);

  // ── Shared cache: only requests that are the same for everyone (no image, feature listed) ──
  // Answers from an internet search are never shared between users (Google's terms), so they aren't cached.
  const cacheable = !image && !web && strList(cfg["ai.cache_features"]).includes(feature === WEB_FEATURE ? PLAIN_FEATURE : feature);
  const cacheKey = cacheable ? await sha256(`${feature}|${models[0]}|${wantJson}|${system}|${prompt}`) : null;
  if (cacheKey) {
    const ttlH = num(cfg["ai.cache_ttl_hours"], 720);
    const { data: hit } = await db.from("ai_cache").select("answer,model,hits")
      .eq("key", cacheKey).gte("created_at", new Date(now - ttlH * 3_600_000).toISOString()).maybeSingle();
    if (hit) {
      await db.from("ai_cache").update({ hits: Number(hit.hits ?? 0) + 1 }).eq("key", cacheKey);
      await db.from("ai_usage").insert({
        device_id: deviceId, user_id: userId, feature, model: hit.model, ok: true, cached: true, economy,
        latency_ms: Date.now() - now, has_image: false, ip_hash: ipHash, tier,
      });
      return json({ text: hit.answer, model: hit.model, used_today: usedToday, limit, cached: true, allowance: allowanceInfo });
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
      // "Thinking" is billed as output, so it is capped per model; dropped if a model doesn't accept the setting.
      let thinking = thinkingLevel(cfg, model);
      for (let attempt = 0; attempt < 2; attempt++) {
        if (attempt > 0) await new Promise((r) => setTimeout(r, 1000));
        const payload = JSON.stringify({
          systemInstruction: system ? { parts: [{ text: system }] } : undefined,
          contents: [{ role: "user", parts: [...(image ? [{ inline_data: { mime_type: "image/jpeg", data: image } }] : []), { text: prompt }] }],
          generationConfig: {
            temperature: 0.3, maxOutputTokens: cap, ...(wantJson && !web ? { responseMimeType: "application/json" } : {}),
            ...(thinking ? { thinkingConfig: { thinkingLevel: web && thinking === "minimal" ? "low" : thinking } } : {}),
          },
          // JSON mode is left out with search (not every model takes both); the app finds the JSON in the text.
          ...(web ? { tools: [{ google_search: {} }] } : {}),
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
          const found = web ? webResult(cand) : null;
          const inr = costInr(cfg, model, inTok, outTok) + (found?.queries ? await searchInr(db, cfg, found.queries) : 0);
          await db.from("ai_usage").insert({
            device_id: deviceId, user_id: userId, feature, model, input_tokens: inTok, output_tokens: outTok,
            cost_usd: inr / num(cfg["fx.usd_inr"], 84), cost_inr: inr, ok: !!answer, economy,
            error: answer ? null : (cand?.finishReason === "MAX_TOKENS" ? "output cap reached" : "empty answer"),
            latency_ms: Date.now() - started, has_image: !!image, ip_hash: ipHash, tier,
          });
          if (budget > 0) await budgetAlerts(db, cfg, budget, monthSpent, monthSpent + inr);
          if (!answer && cand?.finishReason === "MAX_TOKENS" && attempt === 0) { cap = cap * 2; continue; }
          if (!answer) return fail("Gemini returned no answer", 502);
          if (cacheKey) {
            await db.from("ai_cache").upsert({ key: cacheKey, feature, model, answer, hits: 0, created_at: new Date().toISOString() }, { onConflict: "key" });
            if (Math.random() < 0.02) await db.from("ai_cache").delete().lt("created_at", new Date(now - num(cfg["ai.cache_ttl_hours"], 720) * 3_600_000).toISOString());
          }
          const left = Math.max(0, Math.round((decision.leftInr - inr) * 100) / 100);
          // This answer's tokens and cost, so the app's "used so far" line moves without waiting for the next sync.
          return json({ text: answer, model, used_today: usedToday + 1, limit,
            ...(found?.sources.length ? { sources: found.sources, search_html: found.searchHtml } : {}),
            usage: { input_tokens: inTok, output_tokens: outTok, cost_inr: inr },
            allowance: { ...allowanceInfo, left_inr: left, spent_inr: Math.round(((decision.spentInr ?? 0) + inr) * 100) / 100,
              cheap_mode: allowanceInfo.cheap_mode || (isPaid && left <= 0) } });
        }
        if (resp.status === 404) { lastErr = `Model ${model} isn't available.`; break; }
        if (resp.status === 402) {
          // Google AI Studio prepaid credits are used up: nothing works until the owner tops up.
          await logError(db, deviceId, userId, feature, model, "Gemini credits depleted (402): top up billing in AI Studio", started, !!image);
          return fail("AI is temporarily unavailable. Please try again later.", 503, { code: "provider_billing" });
        }
        // The search part has its own daily limit at Google, and not every model has it: answer without it instead.
        if (web && (resp.status === 429 || (resp.status === 400 && /search|tool|ground/i.test(text)))) { web = false; attempt--; continue; }
        if (resp.status === 429) { lastErr = "AI rate limit reached. Try again in a minute."; status = 429; break; }
        if (resp.status >= 500) { lastErr = `Gemini is busy right now (error ${resp.status}).`; continue; }
        // A model that doesn't accept the thinking setting: try once more without it.
        if (resp.status === 400 && thinking && /thinking/i.test(text)) { thinking = null; attempt--; continue; }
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

/** The console's "ai.thinking_level" for a model ({"default":"low","gemini-3.1-flash-lite":"minimal"}), or none. */
function thinkingLevel(cfg: Config, model: string): string | null {
  const m = (cfg["ai.thinking_level"] ?? {}) as Record<string, unknown>;
  const v = m[model] ?? m["default"];
  return typeof v === "string" && v ? v : null;
}

function strList(v: unknown): string[] {
  return Array.isArray(v) ? v.filter((x): x is string => typeof x === "string" && x.length > 0) : [];
}

function costInr(cfg: Config, model: string, inTok: number, outTok: number): number {
  const prices = (cfg["ai.prices_usd_per_million"] ?? {}) as Prices;
  const p = prices[model] ?? prices["default"] ?? { input: 0.3, output: 2.5 };
  return ((inTok * p.input + outTok * p.output) / 1_000_000) * num(cfg["fx.usd_inr"], 84);
}

/** What the searches in one answer cost, counting this month's lookups by everyone against Google's free ones. */
async function searchInr(db: Db, cfg: Config, queries: number): Promise<number> {
  const { count, error } = await db.from("ai_usage").select("id", { count: "exact", head: true })
    .eq("feature", WEB_FEATURE).eq("ok", true).eq("cached", false).gte("created_at", new Date(monthStart(Date.now())).toISOString());
  const free = num(cfg["ai.web_search_free_lookups"], DEFAULT_FREE_LOOKUPS);
  return searchCostInr(queries, error ? free : count ?? 0, free, num(cfg["ai.web_search_usd"], DEFAULT_SEARCH_USD), num(cfg["fx.usd_inr"], 84));
}

async function countSince(db: Db, deviceId: string, sinceMs: number): Promise<number> {
  const { count } = await db.from("ai_usage").select("id", { count: "exact", head: true })
    .eq("device_id", deviceId).eq("cached", false).gte("created_at", new Date(sinceMs).toISOString());
  return count ?? 0;
}

async function spentThisMonth(db: Db): Promise<number> {
  const from = new Date(Date.UTC(new Date().getUTCFullYear(), new Date().getUTCMonth(), 1)).toISOString();
  // Summed in the database: the API returns at most 1000 rows per select (max_rows), whatever .limit() asks for,
  // so adding up rows here stopped counting after ~1000 AI calls and the budget was never reached.
  const { data: sum, error } = await db.rpc("ai_cost_since", { p_since: from });
  if (!error) return Number(sum ?? 0);
  const { data } = await db.from("ai_usage").select("cost_inr").gte("created_at", from).limit(100_000);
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

async function logError(db: Db, deviceId: string, userId: string | null, feature: string, model: string, error: string, started: number, hasImage: boolean) {
  await db.from("ai_usage").insert({ device_id: deviceId, user_id: userId, feature, model, ok: false, error, latency_ms: Date.now() - started, has_image: hasImage });
}
