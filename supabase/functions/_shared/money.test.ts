// Runs the real functions against a pretend database and a pretend Google: nothing leaves the machine.
//   deno test --no-check --allow-env --allow-net=none supabase/functions/_shared/money.test.ts
import { assertEquals } from "jsr:@std/assert@1";

type Call = { method: string; table: string; body: unknown };
let calls: Call[] = [];
let rows: Record<string, unknown[]> = {};
const DEVICE = "33333333-3333-3333-3333-333333333333";

const keys = await crypto.subtle.generateKey({ name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" }, true, ["sign", "verify"]);
const pkcs8 = btoa(String.fromCharCode(...new Uint8Array(await crypto.subtle.exportKey("pkcs8", keys.privateKey))));
Deno.env.set("SUPABASE_URL", "http://db.test");
Deno.env.set("SUPABASE_SERVICE_ROLE_KEY", "pretend");
Deno.env.set("SUPABASE_ANON_KEY", "pretend");
Deno.env.set("GEMINI_API_KEY", "pretend");

const reply = (b: unknown, status = 200) => new Response(JSON.stringify(b), { status, headers: { "content-type": "application/json" } });
globalThis.fetch = async (input: RequestInfo | URL, init?: RequestInit) => {
  const req = new Request(input, init), url = new URL(req.url);
  if (url.host === "oauth2.googleapis.com") return reply({ access_token: "t", expires_in: 3600 });
  if (url.host === "androidpublisher.googleapis.com") return reply({ error: { message: "The purchase token is no longer valid." } }, 400);
  if (url.host !== "db.test") throw new Error("unexpected call to " + url.host);
  const table = url.pathname.split("/").pop()!;
  const text = await req.text();
  if (req.method !== "GET" && req.method !== "HEAD") calls.push({ method: req.method, table, body: text ? JSON.parse(text) : null });
  const found = req.method === "GET" ? rows[table] ?? [] : [];
  return reply(req.headers.get("accept")?.includes("vnd.pgrst.object") ? found[0] ?? null : found);
};

const handlers: Record<string, (r: Request) => Promise<Response>> = {};
for (const name of ["app-sync", "ai-proxy", "owner-refund"]) {
  // deno-lint-ignore no-explicit-any
  (Deno as any).serve = (h: (r: Request) => Promise<Response>) => { handlers[name] = h; };
  await import(`../${name}/index.ts`);
}
const post = async (fn: string, body: unknown) => {
  calls = [];
  const r = await handlers[fn](new Request("http://fn.test/" + fn, { method: "POST", body: JSON.stringify(body), headers: { "content-type": "application/json", "x-device-id": DEVICE } }));
  return { status: r.status, body: await r.json() };
};
const wrote = (table: string) => calls.filter((c) => c.table === table).length;
const purchase = { action: "purchase", device_id: DEVICE, provider: "google_play", plan: "yearly", order_id: "GPA.made-up", purchase_token: "made-up-token" };
const config = (o: Record<string, unknown>) => Object.entries(o).map(([key, value]) => ({ key, value, is_public: false }));
const opts = { sanitizeOps: false, sanitizeResources: false };

Deno.test({ name: "before Google is connected, a made-up purchase is only noted: no Pro", ...opts, fn: async () => {
  Deno.env.delete("GOOGLE_SERVICE_ACCOUNT_JSON");
  rows = { app_config: config({ plans: { yearly: { price_inr: 499, period: "P1Y" } } }) };
  const r = await post("app-sync", purchase);
  assertEquals([r.status, r.body.verified], [200, false]);
  const pay = calls.find((c) => c.table === "payments")!.body as Record<string, unknown>;
  assertEquals(pay.verified, false);
  assertEquals(calls.some((c) => JSON.stringify(c.body ?? "").includes("pro_until")), false);
} });

Deno.test({ name: "a made-up purchase token is refused: no payment, no Pro", ...opts, fn: async () => {
  Deno.env.set("GOOGLE_SERVICE_ACCOUNT_JSON", JSON.stringify({ client_email: "qa@test", private_key: `-----BEGIN PRIVATE KEY-----\n${pkcs8}\n-----END PRIVATE KEY-----\n` }));
  const r = await post("app-sync", purchase);
  assertEquals([r.status, r.body.code], [402, "unverified"]);
  assertEquals(wrote("payments") + wrote("devices"), 0);
} });

Deno.test({ name: "a test payment is refused when test payments are off, and on an install that isn't a tester", ...opts, fn: async () => {
  rows = { app_config: config({ "payments.mode": "play" }) };
  assertEquals((await post("app-sync", { ...purchase, provider: "test" })).body.code, "test_off");
  rows = { app_config: config({ "payments.mode": "test" }), devices: [{ payments_tester: false }] };
  assertEquals((await post("app-sync", { ...purchase, provider: "test" })).body.code, "not_tester");
  assertEquals(wrote("payments"), 0);
} });

Deno.test({ name: "a blocked install gets no AI", ...opts, fn: async () => {
  rows = { app_config: config({ "ai.enabled": true }), devices: [{ blocked: true }] };
  const r = await post("ai-proxy", { device_id: DEVICE, feature: "coach", prompt: "hello", system: "", messages: [{ role: "user", text: "hello" }] });
  assertEquals([r.status, r.body.code], [403, "blocked"]);
} });

Deno.test({ name: "only the owner can refund", ...opts, fn: async () => {
  const r = await post("owner-refund", { payment_id: "d0000000-0000-0000-0000-000000000001" });
  assertEquals(r.status, 403);
  assertEquals(wrote("payments"), 0);
} });
