// Shared helpers for the FitDecoded edge functions.
import { createClient, SupabaseClient } from "npm:@supabase/supabase-js@2";

export const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type, x-device-id",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

export function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: { ...cors, "Content-Type": "application/json" } });
}

export function fail(message: string, status = 400, extra: Record<string, unknown> = {}): Response {
  return json({ error: message, ...extra }, status);
}

/** Service-role client: bypasses RLS, so only ever used inside these functions. */
export function admin(): SupabaseClient {
  return createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
}

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
export const isUuid = (s: unknown): s is string => typeof s === "string" && UUID.test(s);

export type Config = Record<string, unknown>;

/** All config rows as a map. publicOnly limits it to what the app is allowed to see. */
export async function loadConfig(db: SupabaseClient, publicOnly = false): Promise<Config> {
  let q = db.from("app_config").select("key,value,is_public");
  if (publicOnly) q = q.eq("is_public", true);
  const { data, error } = await q;
  if (error) throw error;
  const out: Config = {};
  for (const row of data ?? []) out[row.key as string] = row.value;
  return out;
}

export const num = (v: unknown, d: number) => (typeof v === "number" && isFinite(v) ? v : d);

/** The signed-in Supabase user behind a request, if the app sent their access token. */
export async function userFromRequest(db: SupabaseClient, req: Request): Promise<{ id: string; email: string | null } | null> {
  const token = req.headers.get("x-user-token");
  if (!token) return null;
  const { data, error } = await db.auth.getUser(token);
  if (error || !data.user) return null;
  return { id: data.user.id, email: data.user.email ?? null };
}

/** Pro end date for an install: the latest of its purchases, any owner grant and its free trial. */
export function proUntil(d: { pro_until?: string | null; granted_pro_until?: string | null; trial_until?: string | null } | null): Date | null {
  if (!d) return null;
  const a = d.pro_until ? new Date(d.pro_until).getTime() : 0;
  const b = d.granted_pro_until ? new Date(d.granted_pro_until).getTime() : 0;
  const c = d.trial_until ? new Date(d.trial_until).getTime() : 0;
  const m = Math.max(a, b, c);
  return m > 0 ? new Date(m) : null;
}

/** True when the request comes from a signed-in owner-console admin (uses the caller's own session). */
export async function isAdminRequest(req: Request): Promise<boolean> {
  const asUser = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_ANON_KEY")!, {
    global: { headers: { Authorization: req.headers.get("Authorization") ?? "" } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data } = await asUser.rpc("is_admin");
  return data === true;
}

/** Plan keys as stored in config and payments: the Play base plan ID with "-" as "_" (monthly, half_yearly, 2_months). */
export const PLAN_KEY = /^[a-z0-9][a-z0-9_]{0,39}$/;
export const isPlanKey = (s: unknown): s is string => typeof s === "string" && PLAN_KEY.test(s);

/** Adds an ISO-8601 period (P1W, P1M, P3M, P1Y, P7D) to a date. */
export function addPeriod(from: Date, period: string): Date {
  const m = /^P(\d+)([DWMY])$/.exec(period);
  const d = new Date(from);
  if (!m) { d.setMonth(d.getMonth() + 1); return d; }
  const n = Number(m[1]);
  if (m[2] === "D") d.setDate(d.getDate() + n);
  else if (m[2] === "W") d.setDate(d.getDate() + 7 * n);
  else if (m[2] === "M") d.setMonth(d.getMonth() + n);
  else d.setFullYear(d.getFullYear() + n);
  return d;
}

/**
 * Wraps an edge function so every call is written to api_request_logs: the function, the action (or AI feature),
 * the anonymous install ID, the app version, the HTTP status, how long it took, a short request ID (also returned in
 * the x-request-id header) and, for failures, the error message. Never the request body, so no health data, photos
 * or questions are logged. Logging is best effort and never changes the response. Rows older than 30 days are
 * cleared now and then.
 */
export function withRequestLog(fn: string, handler: (req: Request) => Promise<Response>): (req: Request) => Promise<Response> {
  return async (req: Request): Promise<Response> => {
    if (req.method === "OPTIONS") return handler(req);
    const started = Date.now();
    const requestId = crypto.randomUUID().replace(/-/g, "").slice(0, 10);
    let action: string | null = null, deviceId: string | null = null, appVersion: string | null = null;
    try {
      const peek = await req.clone().json();
      if (peek && typeof peek === "object") {
        const p = peek as Record<string, unknown>;
        const a = typeof p.action === "string" ? p.action : typeof p.feature === "string" ? p.feature : null;
        action = a ? a.slice(0, 40) : null;
        deviceId = isUuid(p.device_id) ? p.device_id : null;
        appVersion = typeof p.app_version === "string" ? p.app_version.slice(0, 32) : null;
      }
    } catch { /* not JSON: nothing to note */ }

    let res: Response;
    let error: string | null = null;
    try {
      res = await handler(req);
    } catch (e) {
      error = e instanceof Error ? e.message : String(e);
      res = fail("server error", 500);
    }
    if (res.status >= 400 && !error) {
      try {
        const t = await res.clone().json() as Record<string, unknown>;
        error = typeof t?.error === "string" ? t.error : null;
      } catch { /* body wasn't JSON */ }
    }
    const headers = new Headers(res.headers);
    headers.set("x-request-id", requestId);
    const out = new Response(res.body, { status: res.status, statusText: res.statusText, headers });

    const row = {
      function_name: fn,
      action,
      device_id: deviceId,
      app_version: appVersion,
      status: res.status,
      duration_ms: Date.now() - started,
      request_id: requestId,
      error: error ? error.slice(0, 300) : null,
    };
    const write = (async () => {
      try {
        const db = admin();
        await db.from("api_request_logs").insert(row);
        if (Math.random() < 0.01) {
          await db.from("api_request_logs").delete().lt("created_at", new Date(Date.now() - 30 * 86_400_000).toISOString());
        }
      } catch (e) {
        console.error("request log", e);
      }
    })();
    const rt = (globalThis as unknown as { EdgeRuntime?: { waitUntil?: (p: Promise<unknown>) => void } }).EdgeRuntime;
    if (rt?.waitUntil) rt.waitUntil(write); else await write;
    return out;
  };
}

export async function sha256(s: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(s));
  return Array.from(new Uint8Array(digest), (b) => b.toString(16).padStart(2, "0")).join("");
}

/** Salted SHA-256 of the caller's address (first hop of x-forwarded-for). The raw address is never stored. */
export async function hashIp(req: Request): Promise<string | null> {
  const ip = (req.headers.get("cf-connecting-ip") ?? req.headers.get("x-forwarded-for")?.split(",")[0] ?? "").trim();
  if (!ip) return null;
  const salt = Deno.env.get("AI_IP_SALT") ?? Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "fitdecoded";
  return (await sha256(`${salt}:${ip}`)).slice(0, 32);
}
