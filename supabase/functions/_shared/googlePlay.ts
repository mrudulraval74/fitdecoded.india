// Google Play Developer API: checks a subscription purchase token with Google.
//
// Needs two Supabase secrets:
//   GOOGLE_SERVICE_ACCOUNT_JSON  the JSON key of a Google Cloud service account that has been invited in
//                                Play Console (Users and permissions) with "View financial data" and
//                                "Manage orders and subscriptions".
//   PLAY_PACKAGE_NAME            optional, defaults to com.fitdecoded.india
// Without the key, playConfigured() is false and callers keep their unverified behaviour.

export const PRODUCT_ID = "fitdecoded_pro";
export const packageName = () => Deno.env.get("PLAY_PACKAGE_NAME") || "com.fitdecoded.india";
export const playConfigured = () => !!Deno.env.get("GOOGLE_SERVICE_ACCOUNT_JSON");

export type PlaySub = {
  state: string;               // SUBSCRIPTION_STATE_ACTIVE, _IN_GRACE_PERIOD, _ON_HOLD, _PAUSED, _CANCELED, _EXPIRED, _PENDING …
  active: boolean;             // the user should have Pro right now
  productId: string | null;
  basePlanId: string | null;   // monthly, quarterly, half-yearly, yearly
  planKey: string | null;      // the console's key: monthly, quarterly, half_yearly, yearly
  expiry: string | null;       // ISO time Pro runs until
  orderId: string | null;      // latest successful order (renewals get a new one: GPA.xxxx..0, ..1)
  priceInr: number | null;     // recurring price, when Google reports it in INR
  isTest: boolean;             // license-tester purchase: never counted as income
  linkedPurchaseToken: string | null;
};

let cached: { token: string; until: number } | null = null;

const b64url = (data: ArrayBuffer | string) => {
  const bytes = typeof data === "string" ? new TextEncoder().encode(data) : new Uint8Array(data);
  let s = ""; bytes.forEach((b) => (s += String.fromCharCode(b)));
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
};

async function accessToken(): Promise<string> {
  if (cached && cached.until > Date.now() + 60_000) return cached.token;
  const sa = JSON.parse(Deno.env.get("GOOGLE_SERVICE_ACCOUNT_JSON")!) as { client_email: string; private_key: string; token_uri?: string };
  const now = Math.floor(Date.now() / 1000);
  const aud = sa.token_uri || "https://oauth2.googleapis.com/token";
  const unsigned = `${b64url(JSON.stringify({ alg: "RS256", typ: "JWT" }))}.${b64url(JSON.stringify({
    iss: sa.client_email, scope: "https://www.googleapis.com/auth/androidpublisher", aud, iat: now, exp: now + 3600,
  }))}`;
  const pem = sa.private_key.replace(/-----[^-]+-----/g, "").replace(/\s+/g, "");
  const der = Uint8Array.from(atob(pem), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey("pkcs8", der, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
  const sig = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(unsigned));
  const res = await fetch(aud, {
    method: "POST", headers: { "content-type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: `${unsigned}.${b64url(sig)}` }),
  });
  const j = await res.json();
  if (!res.ok || !j.access_token) throw new Error("Google auth failed: " + (j.error_description ?? j.error ?? res.status));
  cached = { token: j.access_token, until: Date.now() + (j.expires_in ?? 3600) * 1000 };
  return cached.token;
}

/** Returns the subscription for [purchaseToken], or null if Google doesn't know the token (fake or wrong app). */
export async function getSubscription(purchaseToken: string): Promise<PlaySub | null> {
  const url = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${encodeURIComponent(packageName())}` +
    `/purchases/subscriptionsv2/tokens/${encodeURIComponent(purchaseToken)}`;
  const res = await fetch(url, { headers: { authorization: `Bearer ${await accessToken()}` } });
  if (res.status === 404 || res.status === 410 || res.status === 400) return null;
  if (!res.ok) throw new Error(`Play API ${res.status}: ${(await res.text()).slice(0, 300)}`);
  const s = await res.json();
  const item = (s.lineItems ?? []).find((l: { productId?: string }) => l.productId === PRODUCT_ID) ?? s.lineItems?.[0] ?? null;
  const state: string = s.subscriptionState ?? "SUBSCRIPTION_STATE_UNSPECIFIED";
  const expiry: string | null = item?.expiryTime ?? null;
  const price = item?.autoRenewingPlan?.recurringPrice;
  const basePlanId: string | null = item?.offerDetails?.basePlanId ?? null;
  return {
    state,
    active: ["SUBSCRIPTION_STATE_ACTIVE", "SUBSCRIPTION_STATE_IN_GRACE_PERIOD", "SUBSCRIPTION_STATE_CANCELED"].includes(state) &&
      !!expiry && Date.parse(expiry) > Date.now(),
    productId: item?.productId ?? null,
    basePlanId, planKey: basePlanId ? basePlanId.replace(/-/g, "_") : null,
    expiry,
    orderId: item?.latestSuccessfulOrderId ?? s.latestOrderId ?? null,
    priceInr: price?.currencyCode === "INR" ? Number(price.units ?? 0) + Number(price.nanos ?? 0) / 1e9 : null,
    isTest: !!s.testPurchase,
    linkedPurchaseToken: s.linkedPurchaseToken ?? null,
  };
}

/**
 * Refunds a Play order in full (Orders API). With [revoke], Google also ends the subscription and Pro straight away;
 * without it the user keeps Pro until the paid period ends and then it doesn't renew. Throws with Google's message.
 */
export async function refundOrder(orderId: string, revoke: boolean): Promise<void> {
  const url = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${encodeURIComponent(packageName())}` +
    `/orders/${encodeURIComponent(orderId)}:refund?revoke=${revoke}`;
  const res = await fetch(url, { method: "POST", headers: { authorization: `Bearer ${await accessToken()}` } });
  if (!res.ok) {
    const t = await res.text();
    let msg = t.slice(0, 300);
    try { msg = JSON.parse(t)?.error?.message ?? msg; } catch { /* keep text */ }
    throw new Error(`Google Play refused the refund (${res.status}): ${msg}`);
  }
}
