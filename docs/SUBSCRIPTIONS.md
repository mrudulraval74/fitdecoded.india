# FITDECODED Pro: subscription setup

The app sells one auto-renewing subscription through **Google Play Billing** (Billing Library 8). Play's checkout offers Google Pay, UPI, cards and carrier billing, so no separate payment gateway is needed. Google Play policy requires Play Billing for in-app digital subscriptions.

## Test vs real payments

- **By default every build uses real Google Play Billing.** Tapping a plan opens Google Play's checkout (UPI, Google Pay, cards, carrier billing). "Restore purchase" and "Manage in Google Play" work as normal.
- **Owner console › App settings › Payments & plans › "Test payments"** switches every phone to a simulated checkout (UPI / Google Pay / Card) the next time the app opens or returns to the foreground. **Pay** unlocks Pro for the plan's length and **Simulate failure** shows the declined message. Nothing is charged, a banner says test mode is on, and test purchases are stored as test (not income). Switch it off for real payments.
- The server refuses test purchases while the switch is off, so an old phone can't unlock Pro for free.
- Test payments only apply to installs marked **Payment tester** (owner console › Installs › open the install). Everyone else gets real Google Play even while the switch is on, and the server refuses test purchases from other installs.
- **Free trial:** 3 days, no card or UPI. The server allows one per phone (a hash of Android's app-specific ID, which survives reinstalls and clearing data) and one per account, and gives Pro on the server while it runs (with the trial's AI allowance, below). It's offered as the last onboarding step and on the paywall. A reminder notification goes out a day before it ends, and the first open after it ends shows a recap ("You logged N meals and asked the coach N questions") with the plans. Starting it needs internet. Setting the phone's date back doesn't bring an ended trial back: the app checks end dates (trial, owner grants, test plans) against a clock that never goes backwards and is corrected by the server's time on each sync.
- **Saved Pro state** (Pro, trial, test plan, owner settings) is signed with an Android Keystore key, so editing the app's files on a rooted phone doesn't unlock Pro. A modified APK can still get around on-phone checks, as in any app; AI limits stay enforced by the server.
- Real Play checkout only works for an app installed from a Play testing or production track (or a sideloaded build with the same signature after the app is on a track), with a Google account that can buy. License testers buy without being charged.

## Plans

| Base plan ID | Length | Suggested price | Per month | Saving vs monthly |
|---|---|---|---|---|
| `weekly` | 1 week | ₹29 | – | – |
| `monthly` | 1 month | ₹99 | ₹99 | – |
| `quarterly` | 3 months | ₹249 | ₹83 | 16% |
| `half-yearly` | 6 months | ₹449 | ₹75 | 24% |
| `yearly` | 12 months | ₹799 | ₹67 | 32% |

There is no 15-day plan, because Play doesn't support that length.

The app shows whatever price Play returns, so you can change prices in Play Console without a new release. The suggested prices are only shown while Play is loading.

## Play Console steps

1. Upload a build that contains the Billing Library (this version) to any testing track. Play only lets you create subscriptions after that.
2. *Monetize › Products › Subscriptions › Create subscription*. Product ID: **`fitdecoded_pro`**. Name: FITDECODED Pro.
3. Add five **auto-renewing** base plans with the IDs above (exactly as written) and set the INR prices. Let Play convert prices for other countries, or set them by hand.
4. **Don't add free-trial offers in Play.** Play asks for a card or UPI before its trials start, and the free trial must need no payment details. The free trial runs in the app instead (`ProPlans.TRIAL_DAYS` days, one per install, nothing asked, nothing renews). Deactivate any existing trial offer such as `trial-3d`. The app always sells the plain base plan, so even an active Play offer is never shown.
5. *Setup › License testing*: add your Gmail addresses so you can buy with test cards and nothing is charged.
6. Activate the base plans.

## AI allowance

Each account (not each install) gets an AI allowance in rupees. Each AI call deducts its real cost, as logged by `ai-proxy` in `ai_usage.cost_inr`. An account is the signed-in user's phones; without sign-in, it's the phone (the device hash), so reinstalling doesn't reset it.

| Who | Allowance | Resets | When it runs out |
|---|---|---|---|
| Free trial | ₹3 | Never (whole trial) | AI stops until they buy a plan |
| Free | ₹5 | 1st of each month (India time) | AI stops until the reset; there's also a 10-a-day limit |
| Weekly plan | ₹10 | Each Monday (India time) | Switches to the cheap model, never blocked |
| Any other plan | ₹40 | 1st of each month (yearly users get ₹40 every month, not ₹480 at once) | Switches to the cheap model, never blocked |

- All amounts are owner-console settings (*AI › Allowance*, config key `ai.allowance_inr`), so they change without an app update.
- **Models:** Gemini 3.1 Flash-Lite (`ai.model`) for text, chat and tips. Gemini 3.5 Flash (`ai.premium_model`) only for meal photos and AI plans (`ai.premium_features`), and only for paid users with allowance left. Thinking is capped per model (`ai.thinking_level`).
- **Safety:** a hard monthly ceiling on all trial and free AI spend (`ai.free_monthly_ceiling_inr`, default ₹500). The daily budget, the hard stop and the per-network install cap apply to trial and free users only, so paying users are always served first.
- The app shows "₹X AI left this month" with a bar on the Pro screen and in *Settings › AI features*.
- Real Play purchases count as paid on the server only once they're verified, which needs the `GOOGLE_SERVICE_ACCOUNT_JSON` secret. Until then the server sees real buyers as free (₹5). Testers and owner grants are seen as paid.

## Free vs Pro

The split lives in `billing/ProPlans.kt` (`proRoutes`). Locked screens show the paywall in place of their content.

- **Free:** workout logging, exercise library, the last 30 days of workout history, personal records, starter plans, food search and manual logging (up to 10 custom foods), weight with the smoothed trend and goal date, water, sleep, activity, recovery check-ins, fasting timer, daily challenges, habits and 30/60/100-day challenges, ₹5 of AI a month, first aid, medical ID, medication reminders, local backups, account deletion.
- **Pro:** ₹40 of AI a month (₹10 a week on Weekly), AI coach chat, snap-a-meal photo logging and barcode scanning, AI plan builder and workout coach, meal plans and grocery list, recipe library and AI recipes, saved meal combos, nutrition insights and PDF/CSV reports, progress photos and comparison, full workout history, muscle charts, CSV import and share cards, body measurements and micronutrients, readiness score and the home-screen widget, Watch and Health Connect screen, labs, breathwork, cycle tracking, supplements, unlimited custom foods and exercises, and turning on cloud sync.

## Testing

- Debug builds show a **Developer: unlock Pro** switch at the bottom of the paywall, so you can test locked screens without Play.
- Staging and release builds have no override; use a license-tester account.

## Server checks (recommended before launch)

The app already decides Pro with Google Play on the phone. These server steps make the owner console's income, renewals, refunds and gym commissions exact, and stop a tampered app from recording fake purchases.

1. **Service account.** Google Cloud console › IAM › Service accounts › create one (e.g. `play-billing`), then *Keys › Add key › JSON*. Enable the **Google Play Android Developer API** for that project.
2. **Give it Play access.** Play Console › *Users and permissions* › *Invite new users* › the service account's email › app permissions: **View financial data** and **Manage orders and subscriptions**. (It can take up to 24 hours to start working.)
3. **Store the key in Supabase:**
   ```
   npx supabase secrets set GOOGLE_SERVICE_ACCOUNT_JSON="$(cat play-billing.json)"
   ```
   From then on, `app-sync` checks every Play purchase with Google: unknown tokens are refused, and Google's order ID, plan, price, expiry and test flag are stored (license-tester purchases count as test, not income).
4. **Real-time notifications (renewals, cancellations, refunds).** Google Cloud › Pub/Sub › create topic `play-billing`, grant `google-play-developer-notifications@system.gserviceaccount.com` the *Pub/Sub Publisher* role on it, and add a **push** subscription to
   `https://<project-ref>.supabase.co/functions/v1/billing-webhook-google-rtdn?secret=<a long random string>`.
   Set the same string as a secret: `npx supabase secrets set RTDN_SECRET=<that string>`. Play Console › *Monetization setup* › *Real-time developer notifications*: enter the topic name `projects/<gcp-project>/topics/play-billing` and **Send test notification**.
5. Deploy: `npx supabase functions deploy app-sync billing-webhook-google-rtdn`.

Until step 3 is done, Play purchases are recorded as **unverified**: they're priced from the console's plan table (never from what the phone sends) and **earn no gym commission**. Commissions are only created for verified Play purchases, manual payments you enter, and test purchases (never paid out).

Renewals then appear as new income rows (with the gym's commission) without the user opening the app, refunds void the unpaid commission, and Pro ends on the server when Google says so.

## Known gaps (next steps)

- Server verification and real-time notifications are built (see *Server checks*); they switch on once the secrets are set. Previously: entitlement was checked only on the phone with Play (real-time developer notifications.
- Users who turned on cloud sync before this version keep syncing; only turning sync on is locked.

## Refunds

- **In the app:** there is no refund option. Pro › *Cancel subscription* opens the subscription in Google Play, where the user cancels; Pro ends as soon as they cancel (the app and server treat a cancelled, non-renewing subscription as no Pro; Google's default would keep it until the paid period ends). Users who want their money back can still use Google Play's own refund form, and older app versions may still send requests to *Refund requests*.
- **In the owner console:** *Refund requests* lists what users asked for: **Refund** or **Decline** (with an optional message). *Income › Refund* refunds any payment directly.
- **Refund** on a real Google Play payment calls Google's Orders API: the full amount goes back to the user's payment method and comes out of your next Google payout. Tick *End Pro on their phone now* to revoke the subscription at once; untick it to let them keep Pro until the paid period ends (it won't renew). The payment is marked refunded and any unpaid gym commission is cancelled. Commission you already paid to a gym is not taken back.
- Test, manual and license-tester payments only change your records.
- Needs the `GOOGLE_SERVICE_ACCOUNT_JSON` secret, with **Manage orders and subscriptions** granted to the service account in Play Console. Without it, refund in Play Console › Order management; the RTDN webhook then marks it refunded.
- Deploy: `npx supabase functions deploy owner-refund` (it keeps the default JWT check: only signed-in console admins can call it) and apply `supabase/migrations/20261212000200_refund_requests.sql`.

## Managing plans from the owner console

*Plans & prices* in the owner console adds, reprices, hides and deletes plans. With Google Play connected (the `GOOGLE_SERVICE_ACCOUNT_JSON` secret, plus **Manage store presence** for the service account in Play Console), every change is made in Google Play too, so Play Console isn't needed after the subscription `fitdecoded_pro` has been created there once.

- **Add plan:** pick a length (1 week, 1, 2, 3, 4 or 6 months, 1 year), a name and the India price. It's created in Google Play and put on sale; Google converts the price for other countries. Phones show it on their next sync, with no app update.
- **Change price:** new buyers pay the new price at once. Choose whether current subscribers keep their old price or move to the new one at renewal (Google asks them to accept an increase; anyone who doesn't loses the subscription at renewal).
- **Delete:** a plan that was never on sale is deleted from Google Play. Google never deletes a plan that has been on sale, so those are switched off instead: nobody new can buy them, current subscribers keep them until they cancel, and they're listed under *Switched off* with **Turn back on**.
- **Hide:** untick *Show this plan in the app* to keep it on sale in Play but out of the app.
- A plan's length can't be changed (a Google rule) and a plan ID can never be reused.
- Without Google Play connected, the page changes the app and test-mode plans only.
- Deploy: `npx supabase functions deploy owner-plans`.
