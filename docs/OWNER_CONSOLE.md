# Owner console (website + Supabase backend)

App version 1.12.0 (code 76) · checked in the code on 1 January 2027

A private website, for the owner only, to watch and run FitDecoded:

- **Dashboard**: installs, active users, Pro users, income (gross / Play fee / net), costs (expenses + AI + gym commissions), profit, and daily charts.
- **Users & installs**: every install (anonymous ID, or email if signed in), gym, plan, AI use and payments. You can give Pro free until a date, set a per-install AI limit, block an install or move it to a gym.
- **Gyms & referrals**: add gyms, give each a referral code and a commission plan, and see each gym's members, revenue and commission due or paid.
- **Commissions & payouts**: commission plans (a % or fixed ₹ amount; on the first payment, every payment, or the first N months), commissions per payment (approve or void them), and a record of payouts to gyms.
- **Income**: every payment (test, Google Play or manual). Mark refunds and add manual income.
- **Expenses**: hosting, Play Console, marketing and so on. AI cost is added automatically.
- **AI usage & config**: requests, tokens and cost by feature, model and install. Turn AI on or off, switch single features, choose the model, set daily limits for free and Pro users, a global daily cap and a monthly ₹ budget.
- **AI credit (dropdown under the logo)**: AI balance left, and the cost, tokens and questions for today, this month and in total. Google has no API for the prepaid balance, so enter it once from [AI Studio billing](https://aistudio.google.com/billing) (saved as the private setting `ai.credit`) and again after each top-up; the console subtracts the AI cost logged since then.
- **App settings**: payment mode (test or Google Play), plan prices and visibility, gym referrals on or off, the home-screen announcement, the minimum and latest app versions, and a raw JSON editor for every setting.

## How it fits together

```
Android app ──(install ID, no health data)──► edge function app-sync ──► Postgres (owner tables, RLS: owner only)
Android app ──(AI prompt / photo)───────────► edge function ai-proxy ──► Gemini (key = server secret), usage logged
Owner website ──(Supabase login, owner only)─────────────────────────────► same tables + admin_dashboard RPC
```

- The app never reads the owner tables. It talks only to the two functions, which use the service-role key on the server.
- The website uses the public anon key plus your login. Row-level security lets only accounts in `public.admins` see anything.
- Settings changed on the website reach the app the next time it opens or comes back to the foreground (at most once every 5 minutes). AI limits and switches apply on the server immediately.

## Files

| Path | What it is |
|---|---|
| `supabase/migrations/20261210000000_owner_console.sql` | Tables, RLS, triggers (automatic commissions), dashboard RPCs, default settings |
| `supabase/functions/app-sync` | Install hello/config, gym referral, purchase records |
| `supabase/functions/billing-webhook-google-rtdn` | Renewals, cancellations and refunds from Google Play |
| `supabase/functions/owner-refund`, `owner-plans` | Refunds and plan changes from the console |
| `supabase/functions/ai-proxy` | Gemini through the server: limits, budget, usage log |
| `supabase/config.toml` | Turns off the gateway JWT check for those two functions (they validate their own input) |
| `owner-web/` | The website (Vite + React + supabase-js), builds to static files |
| `app/.../owner/` | App side: `OwnerSync`, `ProxyLlmClient`, referral card and notices |

## Deployment status (10 Dec 2026)

Deployed to project `vtbdxjrsnzikdshcpuvu` (FitDecoded.India): both migrations, the `GEMINI_API_KEY` secret, and the `app-sync` and `ai-proxy` functions.

The project's migration history already lists 29 migrations from another app (gym attendance, shop, events) that aren't in this repo, so `supabase db push` refuses to run. The two owner-console migrations were applied with `supabase db query --remote -f <file>` instead, and the history table was left unchanged. Apply future migrations the same way, or clean up the history first with `supabase migration repair`.

This project also revokes Postgres' default table grants, so new tables need explicit `grant`s (see `20261210000100_owner_console_grants.sql`).

## Deploy (one time)

Run these from the repo root. They need the Supabase CLI (`npx supabase …`) logged in to your account.

1. **Link the project** (the ref is the subdomain of `supabase.url` in `local.properties`):
   ```
   npx supabase link --project-ref <your-project-ref>
   ```
2. **Create the tables**:
   ```
   npx supabase db push
   ```
   Or paste the migration file into Supabase › SQL Editor and run it.
3. **Put the Gemini key on the server** (it is never sent to the website):
   ```
   npx supabase secrets set GEMINI_API_KEY=<your Gemini key>
   ```
4. **Deploy the functions**:
   ```
   npx supabase functions deploy app-sync --no-verify-jwt
   npx supabase functions deploy ai-proxy --no-verify-jwt
   ```
5. **Run the website**:
   ```
   cd owner-web
   copy .env.example .env.local      (then fill in your Supabase URL and anon key)
   npm install
   npm run dev                        (opens http://localhost:5173)
   ```
   **Put it online (auto-updates on every push):** the repo has a `netlify.toml`, so on Netlify choose *Add new site › Import an existing project › GitHub*, pick this repo and keep the settings it shows (base `owner-web`, build `npm ci && npm run build`, publish `dist`). Under *Site configuration › Environment variables* add `VITE_SUPABASE_URL` and `VITE_SUPABASE_ANON_KEY` (same values as `.env.local`), then *Deploys › Trigger deploy*. Every push to `main` redeploys it.
   Then in Supabase › *Authentication › URL Configuration*, add the site address (e.g. `https://your-site.netlify.app`) under *Redirect URLs* so "Forgot password?" links come back to the console.
   Cloudflare Pages works the same way (root `owner-web`, build `npm run build`, output `dist`, same two variables). `owner-web/public/_headers` adds security headers and keeps the site out of search engines on both.
6. **Become the owner.** Sign in to the website **right after deploying** with your FitDecoded account (email and password). The first account to sign in is made the owner; after that nobody else can claim it. To add another admin later, insert their user ID into `public.admins` in the SQL editor.

## Redesign update (16 Dec 2026): usage and server logs

Two new console pages under **App**: **Feature usage** (which pages people open and log from, only for installs that turned on *Share usage analytics*) and **Server logs** (every edge-function request with status, time taken and error, kept 30 days).

To deploy, run from the repo root (logged in and linked as above):
```
bash scripts/deploy-backend.sh
```
It applies `20261216000000_feature_usage_and_request_logs.sql` with `db query --remote` and redeploys all five functions.

## After deploying

- **AI**: once `ai-proxy` is live, the app's built-in AI goes through it. Until then the app falls back to the key in the build, so AI keeps working during setup. When the proxy works, you can remove `gemini.api.key` from `local.properties` so new builds don't carry the key; release builds already leave it out and now use the proxy.
- **Payments**: the app always uses Google Play. `payments.mode` starts as `test`, which only matters to app versions before 1.11.18; press **Save payments** on the Settings page to set it to `play`.
- **Play purchases** are checked with Google when `GOOGLE_SERVICE_ACCOUNT_JSON` is set: a made-up purchase is refused. Without it they are noted as *unverified* and give no Pro on the server.
- **Abuse**: the functions are public endpoints, like any app backend. AI is protected by the per-install, global-daily and monthly-budget limits. Keep the budget set.

## Privacy

The app sends only: the random install ID, app and phone version, language, Pro status and plan, purchase records, the account email (if signed in) and the gym code (if entered). It never sends health data. The privacy policy (section 5b) says this.

## Internet search for foods that aren't in the list

"Search with AI" on a typed food (feature `food_web`) lets Gemini use Google Search. It needs `ai-proxy` deployed
(`npx supabase functions deploy ai-proxy --no-verify-jwt`); with an older `ai-proxy` the app still gets a plain estimate.
No migration is needed.

- Google gives the project 5,000 free searches a month, then charges $14 per 1,000. One lookup can run more than one search.
- The first 2,000 lookups a month are counted as free (`ai.web_search_free_lookups`). After that each search is taken from the
  user's AI allowance at `ai.web_search_usd` (0.014). Both are optional `app_config` rows; without them these defaults apply.
- Switch it off alone under AI › features, "Internet search for foods not in the list": foods are then estimated without a search.
- Searched answers are never put in the shared answer cache, and the app must show the websites and Google's search suggestions
  with them. Both are Google's terms for this tool.
