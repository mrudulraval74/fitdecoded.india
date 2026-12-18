// ai-proxy: the app's built-in AI. The Gemini key lives only here (secret GEMINI_API_KEY), never in the APK.
//
// POST JSON { device_id, feature, system, prompt, image_base64?, json? }  ->  { text, model, used_today, limit }
//
// Before calling Gemini it checks the console settings: AI on/off, per-feature switches, blocked installs,
// the per-install daily limit (free/Pro/override), a global daily limit and the monthly AI budget.
// Every call is logged in ai_usage with tokens and estimated cost. Prompts and images are NOT stored.
import { admin, cors, fail, isUuid, json, loadConfig, num, proUntil, withRequestLog } from "../_shared/util.ts";

const MAX_PROMPT = 60_000;
const MAX_IMAGE_B64 = 4_000_000;

type Prices = Record<string, { input: number; output: number }>;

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
  if (!prompt) return fail("prompt required");
  if (system.length + prompt.length > MAX_PROMPT) return fail("Request is too long.", 413);
  if (image && image.length > MAX_IMAGE_B64) return fail("Image is too large.", 413);

  const db = admin();
  const cfg = await loadConfig(db);
  if (cfg["ai.enabled"] === false) return fail("AI is switched off right now. Please try again later.", 403, { code: "disabled" });
  const features = (cfg["ai.features"] ?? {}) as Record<string, boolean>;
  if (features[feature] === false) return fail("This AI feature is switched off right now.", 403, { code: "feature_disabled" });

  const { data: dev } = await db.from("devices").select("blocked,pro_until,granted_pro_until,ai_limit_override").eq("id", deviceId).maybeSingle();
  if (!dev) return fail("Open the app with internet once, then try again.", 403, { code: "unknown_device" });
  if (dev.blocked) return fail("AI isn't available on this install.", 403, { code: "blocked" });

  const until = proUntil(dev);
  const isPro = !!until && until.getTime() > Date.now();
  const limit = dev.ai_limit_override ?? (isPro ? num(cfg["ai.daily_limit_pro"], 100) : num(cfg["ai.daily_limit_free"], 10));
  const dayStart = new Date(); dayStart.setUTCHours(0, 0, 0, 0);
  const { count: usedToday } = await db.from("ai_usage").select("id", { count: "exact", head: true })
    .eq("device_id", deviceId).eq("ok", true).gte("created_at", dayStart.toISOString());
  if ((usedToday ?? 0) >= limit) {
    return fail(isPro ? `You've used today's ${limit} AI requests. They reset at midnight (UTC).`
      : `You've used today's ${limit} free AI requests. Upgrade to Pro for more, or try again tomorrow.`, 429, { code: "limit", limit });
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
    const { count } = await db.from("ai_usage").select("id", { count: "exact", head: true }).gte("created_at", dayStart.toISOString());
    if ((count ?? 0) >= globalLimit) return fail("AI is very busy today. Please try again tomorrow.", 429, { code: "global_limit" });
  }
  const budget = num(cfg["ai.monthly_budget_inr"], 0);
  if (budget > 0) {
    const monthStart = new Date(Date.UTC(new Date().getUTCFullYear(), new Date().getUTCMonth(), 1)).toISOString();
    // Summed in the database: a plain select stops at the API's 1000-row cap, so the budget was never reached.
    const { data: sum, error: sumErr } = await db.rpc("ai_cost_since", { p_since: monthStart });
    let total = Number(sum ?? 0);
    if (sumErr) {
      const { data: spent } = await db.from("ai_usage").select("cost_inr").gte("created_at", monthStart);
      total = (spent ?? []).reduce((s, r) => s + Number(r.cost_inr ?? 0), 0);
    }
    if (total >= budget) return fail("AI is paused for this month. Please try again later.", 429, { code: "budget" });
  }

  const main = typeof cfg["ai.model"] === "string" ? cfg["ai.model"] as string : "gemini-3.5-flash";
  const fallbacks = Array.isArray(cfg["ai.fallback_models"]) ? cfg["ai.fallback_models"] as string[] : [];
  const models = [...new Set([main, ...fallbacks])];
  const payload = JSON.stringify({
    systemInstruction: system ? { parts: [{ text: system }] } : undefined,
    contents: [{ role: "user", parts: [...(image ? [{ inline_data: { mime_type: "image/jpeg", data: image } }] : []), { text: prompt }] }],
    generationConfig: { temperature: 0.3, ...(b.json === true ? { responseMimeType: "application/json" } : {}) },
  });

  const started = Date.now();
  let lastErr = "Gemini is busy right now";
  let status = 503;
  for (const model of models) {
    for (let attempt = 0; attempt < 2; attempt++) {
      if (attempt > 0) await new Promise((r) => setTimeout(r, 1000));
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
        const answer = (data.candidates?.[0]?.content?.parts ?? []).map((p: { text?: string }) => p.text ?? "").join("");
        const u = data.usageMetadata ?? {};
        const inTok = Number(u.promptTokenCount ?? 0);
        const outTok = Number(u.candidatesTokenCount ?? 0) + Number(u.thoughtsTokenCount ?? 0);
        const prices = (cfg["ai.prices_usd_per_million"] ?? {}) as Prices;
        const p = prices[model] ?? prices["default"] ?? { input: 0.3, output: 2.5 };
        const usd = (inTok * p.input + outTok * p.output) / 1_000_000;
        const inr = usd * num(cfg["fx.usd_inr"], 84);
        await db.from("ai_usage").insert({
          device_id: deviceId, feature, model, input_tokens: inTok, output_tokens: outTok,
          cost_usd: usd, cost_inr: inr, ok: !!answer, error: answer ? null : "empty answer",
          latency_ms: Date.now() - started, has_image: !!image, ip_hash: ipHash,
        });
        if (!answer) return fail("Gemini returned no answer", 502);
        return json({ text: answer, model, used_today: (usedToday ?? 0) + 1, limit });
      }
      if (resp.status === 404) { lastErr = `Model ${model} isn't available.`; break; }
      if (resp.status === 402) {
        // Google AI Studio prepaid credits are used up: nothing works until the owner tops up.
        await logError(db, deviceId, feature, model, "Gemini credits depleted (402): top up billing in AI Studio", started, !!image);
        return fail("AI is temporarily unavailable. Please try again later.", 503, { code: "provider_billing" });
      }
      if (resp.status === 429) { lastErr = "AI rate limit reached. Try again in a minute."; status = 429; break; }
      if (resp.status >= 500) { lastErr = `Gemini is busy right now (error ${resp.status}).`; continue; }
      // 400/403: bad request or bad key. Don't try other models.
      console.error("gemini", resp.status, text.slice(0, 300));
      let reason = "";
      try { reason = String(JSON.parse(text)?.error?.message ?? "").slice(0, 200); } catch { /* not JSON */ }
      lastErr = "The AI couldn't handle that request."; status = 502;
      await logError(db, deviceId, feature, model, `Gemini ${resp.status}: ${reason}`, started, !!image);
      return fail(lastErr, status);
    }
  }
  await logError(db, deviceId, feature, models[0], lastErr, started, !!image);
  return fail(lastErr, status);
}));

/** Salted SHA-256 of the caller's address (first hop of x-forwarded-for). The raw address is never stored. */
async function hashIp(req: Request): Promise<string | null> {
  const ip = (req.headers.get("cf-connecting-ip") ?? req.headers.get("x-forwarded-for")?.split(",")[0] ?? "").trim();
  if (!ip) return null;
  const salt = Deno.env.get("AI_IP_SALT") ?? Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "fitdecoded";
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(`${salt}:${ip}`));
  return Array.from(new Uint8Array(digest), (b) => b.toString(16).padStart(2, "0")).join("").slice(0, 32);
}

async function logError(db: ReturnType<typeof admin>, deviceId: string, feature: string, model: string, error: string, started: number, hasImage: boolean) {
  await db.from("ai_usage").insert({ device_id: deviceId, feature, model, ok: false, error, latency_ms: Date.now() - started, has_image: hasImage });
}
