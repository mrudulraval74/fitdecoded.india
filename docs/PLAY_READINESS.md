# Google Play readiness check: FitDecoded 1.10.12 (code 45)

Checked on 22 Dec 2026 against the code on `main` (commit 80be82a), the live Supabase project and the live website.
Step numbers refer to [LAUNCH_MANUAL_STEPS.md](LAUNCH_MANUAL_STEPS.md).

**Verdict: the app itself is ready. The launch is blocked by account setup that only you can do (Play Console, payment check, website page).**

Legend: ✅ done and checked · ❌ blocking, must be fixed before launch · ⚠️ should fix · ❓ couldn't check from here

---

## 1. Subscriptions (payments)

| # | Item | Status | Detail |
|---|---|---|---|
| 1.1 | App uses real Google Play Billing | ✅ | Billing library 8.0.0, product `fitdecoded_pro`, plans read from Play. |
| 1.2 | Test checkout reaches real users | ✅ | Server `payments.mode` is `test`, but test mode only applies to installs marked as payment testers, and there are **0 testers** (14 installs). So every install already uses real Google Play. |
| 1.3 | Server payment mode set to Google Play | ⚠️ | `payments.mode = "test"`. Switch to `play` before launch (step 12). |
| 1.4 | Test-checkout code removed from the launch build | ⚠️ | The dummy checkout code is still in the app. It is locked to testers, but a reviewer could still see it as a way round Google Play Billing. Remove it in the launch build (step 12). |
| 1.5 | `fitdecoded_pro` with 5 active base plans in Play Console | ✅ | 22 Dec: all 5 base plans active in 174 countries, checked through the Play API from the server side. |
| 1.6 | Server prices match Play | ✅ server side | Prices match Play (checked 22 Dec): weekly ₹30, monthly ₹100, quarterly ₹250, half-yearly ₹450, yearly ₹800. |
| 1.7 | Server can verify purchases | ⚠️ | 22 Dec: service account `play-billing@fitdecoded-518315` invited in Play Console (account-wide: view app info, view financial data, manage orders and subscriptions), and its key saved as `GOOGLE_SERVICE_ACCOUNT_JSON`. Google's answer is still "package not found" until FitDecoded is created in Play Console and has a first upload. Test again then. |
| 1.8 | Renewals, cancels and refunds reach the server | ✅ | 22 Dec: `RTDN_SECRET` set; Pub/Sub topic `play-billing` with push subscription `play-billing-push` to the webhook; Play real-time notifications on (subscriptions and voided purchases). Play's test notification reached the webhook with 200. |
| 1.9 | Cancel rule follows Play policy | ✅ | Pro stays on until the paid period ends (deployed 22 Dec). |
| 1.10 | Paywall shows price, period, auto-renew and how to cancel | ✅ | Plus **Restore purchase** and a **Cancel subscription** link to Google Play. |
| 1.11 | In-app free trial without a card | ✅ | No Play trial offer, so make sure `trial-3d` isn't active in Play (step 8.3). |
| 1.12 | License testers | ❓ | Add them in Play Console › Settings › License testing (step 8.5). |
| 1.13 | Payments profile, bank, service fee | ⚠️ | 22 Dec: individual payments profile; India-only merchant account with bank (savings ending 1036) added, **test deposit to verify in 2–5 days**. 15% service fee: account group made, terms still to accept. **Decision: sell in India only at launch**; cross-border (BillDesk KYC) skipped for now. Set every track (closed test, production) to **India** only under Countries/regions. |

## 2. Build and technical requirements

| # | Item | Status | Detail |
|---|---|---|---|
| 2.1 | Upload file (AAB) builds | ✅ | `app/build/outputs/bundle/release/app-release.aab`, 80 MB. |
| 2.2 | Download size per phone | ✅ | About 59 MB uncompressed on a 64-bit phone (libraries 32 MB, code 11 MB, assets 13 MB, resources 3 MB). Under Play's 200 MB limit. |
| 2.3 | Target SDK | ✅ | 36 (min 26). |
| 2.4 | 16 KB memory pages (needed for Android 15+ targets) | ✅ | All 14 native libraries for 64-bit phones are aligned to 16 KB, and the packaging check passes. |
| 2.5 | Code shrinking and resource shrinking | ✅ | R8 on, and `mapping.txt` is produced. Upload it to Play for readable crash reports (Play does this automatically from the AAB). |
| 2.6 | No API key in the app | ✅ | No `AIza…` key in the release code. AI goes through `ai-proxy`. |
| 2.7 | Signing | ✅ | Upload key `keystore/fitdecoded-upload.jks` is present. Enrol in Play App Signing at first upload. **Back up the keystore and `keystore.properties` off this PC.** |
| 2.8 | Version code | ✅ | 45. Each upload must be higher than the last. |
| 2.9 | Tests | ✅ | 307 unit tests pass. |
| 2.10 | Android backup | ✅ | `allowBackup=false` with data-extraction rules. Health data doesn't leave the phone by Android backup. |
| 2.11 | Server "latest version" | ⚠️ | `app.latest_version_code` is still 5. Set it to the launch version code after release, if you use the update prompt. |

## 3. Permissions and policy declarations

| # | Item | Status | Detail |
|---|---|---|---|
| 3.1 | Health Connect permissions | ⚠️ declaration needed | 12 read, 5 write, plus **background read**. Fill the Health Connect declaration in Play Console (PLAY_STORE.md §5). Ask only for what each feature uses; background read gets extra review. |
| 3.2 | Health Connect privacy screens | ✅ | Both required entry points are in the manifest (permission rationale, and the Android 14 permission usage screen). |
| 3.3 | Exact alarms | ✅ | `SCHEDULE_EXACT_ALARM` (not `USE_EXACT_ALARM`), so no special declaration. The app asks the user on Android 14+. |
| 3.4 | Camera | ✅ | Used for food photos, barcodes and progress photos. No declaration needed. |
| 3.5 | Notifications | ✅ | `POST_NOTIFICATIONS` is asked for at runtime. |
| 3.6 | Foreground services | ✅ | None, so no foreground-service declaration. |
| 3.7 | Health apps declaration | ❓ | App content › Health apps: choose fitness, nutrition and medication tracking. |
| 3.8 | Medical disclaimer | ✅ | Present in Help, Care, plan builder and PDF reports. |
| 3.9 | AI-generated content | ✅ | Every AI answer has a report button, and reports go to the owner console. |
| 3.10 | Target audience 18+ | ❓ | Set in App content (PLAY_STORE.md §3). |
| 3.11 | Data safety form | ❓ | Fill in from PLAY_STORE.md §4. It must match the updated privacy policy (22 Dec), including the retention periods. |

## 4. Privacy policy, account deletion, support

| # | Item | Status | Detail |
|---|---|---|---|
| 4.1 | In-app account deletion | ✅ | Profile › Sync settings › Delete account. Deletes the account and its cloud data. |
| 4.2 | Account-deletion web page | ✅ | 22 Dec: live at `https://veriqon-technologies.onrender.com/delete-account/` (in-app and email deletion, what is deleted and kept). Use it as the Data safety "Delete account URL". |
| 4.3 | Privacy policy is public | ✅ | 22 Dec: `https://veriqon-technologies.onrender.com/privacy-policy/` updated to match the app (AI health summary, IP hash, retention periods). Use this URL in Play Console. |
| 4.4 | Data retention actually happens | ✅ | Nightly clean-up job on the server (03:15 UTC), matching the policy. |
| 4.5 | Support email | ❓ | Needs `support@<your domain>` (step 1). |
| 4.6 | Password reset emails for users | ❓ | Needs your own SMTP in Supabase (step 2). Supabase's built-in mail only sends a few emails an hour. |
| 4.7 | Reviewer test account | ❓ | Create one and enter it in App access. If Pro features are behind the paywall, add the reviewer as a license tester or grant Pro from the owner console. |

## 5. Store listing

| # | Item | Status | Detail |
|---|---|---|---|
| 5.1 | Name, short and full description | ✅ | Ready in PLAY_STORE.md §2. |
| 5.2 | App icon 512×512 | ✅ | `docs/store/play_store_icon_512.png`. |
| 5.3 | Feature graphic 1024×500 | ✅ | `docs/store/feature_graphic_1024x500.png`. |
| 5.4 | Screenshots | ⚠️ | 5 files in `docs/store/screenshots/`, taken with real data and from an older version. Retake them on 1.10.12 with a demo profile. |
| 5.5 | Release kit is up to date | ⚠️ | PLAY_STORE.md still says version 1.4.0 (code 5). Update it at launch. |

## 6. Accounts and services (only you can do these)

| # | Item | Status |
|---|---|---|
| 6.1 | Play Console account (organisation with D-U-N-S, or personal with a 14-day, 12-tester closed test) | ❓ |
| 6.2 | Google Cloud billing and budget alert | ❓ |
| 6.3 | Gemini on the paid tier and the key replaced (the old key was shared during development) | ❓ |
| 6.4 | Supabase Pro plan (the free plan pauses after a week with no activity) and leaked-password protection | ❓ |
| 6.5 | Drive backup: add the Play app-signing SHA-1 as a second Android OAuth client, and publish the consent screen | ⚠️ works now on your phone's build. People who install from Play need the second client, or Drive backup fails for them. |

---

## What to do, in order

1. **You:** Play Console account → payments profile and bank → create the app → upload the AAB to a closed test → create `fitdecoded_pro` with the 5 base plans → license testers (steps 6–9).
2. **You:** service account + `GOOGLE_SERVICE_ACCOUNT_JSON`, Pub/Sub + `RTDN_SECRET` + real-time notifications (step 10). Then tell Claude, who redeploys and checks a test purchase shows as verified.
3. **You:** put the deletion page online and update the privacy page on the website (4.2, 4.3).
4. **You:** add the app-signing SHA-1 as a Drive OAuth client (6.5).
5. **Claude:** remove the test checkout, set `payments.mode` to `play`, raise the version, build the launch AAB (1.3, 1.4, 2.11).
6. **You:** fill in Data safety, Health Connect, health apps and target audience. Add the reviewer account, retake the screenshots, then send to production.
