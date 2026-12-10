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

/** Pro end date for an install: the later of its purchases and any owner grant. */
export function proUntil(d: { pro_until?: string | null; granted_pro_until?: string | null } | null): Date | null {
  if (!d) return null;
  const a = d.pro_until ? new Date(d.pro_until).getTime() : 0;
  const b = d.granted_pro_until ? new Date(d.granted_pro_until).getTime() : 0;
  const m = Math.max(a, b);
  return m > 0 ? new Date(m) : null;
}
