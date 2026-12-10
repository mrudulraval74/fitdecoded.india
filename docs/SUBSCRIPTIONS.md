# FITDECODED Pro: subscription setup

The app sells one auto-renewing subscription through **Google Play Billing** (Billing Library 8). Play's checkout offers Google Pay, UPI, cards and carrier billing, so no separate payment gateway is needed. Google Play policy requires Play Billing for in-app digital subscriptions.

## Test payments (current setting)

Builds currently use **test payments**: tapping a plan opens a simulated checkout (UPI / Google Pay / Card). **Pay** unlocks Pro
for the plan's length and **Simulate failure** shows the declined message. Nothing is charged and no payment details are collected.
Pro users see **Cancel test subscription** to go back to the free experience. A banner on the plans screen says test mode is on.

To switch to real Google Play payments, once the Play Console steps below are done:

1. Add `payments.test=false` to `local.properties` (the default is `true`).
2. Rebuild. The same screen then opens Google Play's checkout, and "Restore purchase" and "Manage in Google Play" work as normal.

Don't publish a production build with test payments on: anyone could unlock Pro for free.

## Plans

| Base plan ID | Length | Suggested price | Per month | Saving vs monthly |
|---|---|---|---|---|
| `monthly` | 1 month | ₹79 | ₹79 | – |
| `quarterly` | 3 months | ₹199 | ₹66 | 16% |
| `half-yearly` | 6 months | ₹349 | ₹58 | 26% |
| `yearly` | 12 months | ₹599 | ₹50 | 36% |

The app shows whatever price Play returns, so you can change prices in Play Console without a new release. The suggested prices are only shown while Play is loading.

## Play Console steps

1. Upload a build that contains the Billing Library (this version) to any testing track. Play only lets you create subscriptions after that.
2. *Monetize › Products › Subscriptions › Create subscription*. Product ID: **`fitdecoded_pro`**. Name: FITDECODED Pro.
3. Add four **auto-renewing** base plans with the IDs above (exactly as written) and set the INR prices. Let Play convert prices for other countries, or set them by hand.
4. Optional: add a free-trial offer (for example 7 days) to the `monthly` or `yearly` base plan. The app picks it up automatically and shows "Start 7-day free trial" to eligible users.
5. *Setup › License testing*: add your Gmail addresses so you can buy with test cards and nothing is charged.
6. Activate the base plans.

## Free vs Pro

The split lives in `billing/ProPlans.kt` (`proRoutes`). Locked screens show the paywall in place of their content.

- **Free:** workout logging, exercise library, history and PRs, starter plans, food search and manual logging, weight, measurements, water, sleep, activity, recovery, fasting, habits and challenges, first aid, medical ID, medication reminders, local backups, account deletion.
- **Pro:** AI coach chat, snap-a-meal photo logging and barcode scanning, AI plan builder and workout coach, meal plans and grocery list, recipe library and AI recipes, saved meal combos, nutrition insights and reports, progress photos and comparison, Watch and Health Connect screen, labs, breathwork, cycle tracking, supplements, and turning on cloud sync.

## Testing

- Debug builds show a **Developer: unlock Pro** switch at the bottom of the paywall, so you can test locked screens without Play.
- Staging and release builds have no override; use a license-tester account.

## Known gaps (next steps)

- Entitlement is checked on the phone with Play. For stronger protection against tampering, verify purchase tokens on a server (a Supabase Edge Function calling the Google Play Developer API) and enable Real-time developer notifications.
- Users who turned on cloud sync before this version keep syncing; only turning sync on is locked.
