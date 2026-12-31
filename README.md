# FITDECODED

**EAT RIGHT. TRAIN SMART. DECODE YOUR FITNESS.**

FITDECODED is a local-first Android app for tracking fitness, nutrition, workouts and body changes. Your data stays on your phone. When cloud accounts are configured (`supabase.url` / `supabase.key`), sign-in (email) is required to unlock the app and enable end-to-end encrypted cloud sync. There are no ads and no third-party analytics; anonymous feature-usage counts are shared only if the user turns that on. The app reports an anonymous install ID, app version, phone model and purchase records to the owner's own server. If you choose **Send report** from a page's bug icon, that page, your issue description and basic app/device details are stored in the issue inbox; no health data, logs or photos are attached. See the [privacy policy](docs/PRIVACY_POLICY.md). Core logging is free; FITDECODED Pro (from ₹100/month, or ₹30/week, through Google Play) unlocks the AI, scanning, planning and sync features.

Developed by [VERIQON TECHNOLOGIES](https://veriqontechnologies.in/) ·
[Instagram](https://www.instagram.com/fitdecoded.india?avpt=MWQ1ZGJycDhuYm5jOA%3D%3D) ·
[Facebook](https://www.facebook.com/share/1EDjhZAdyp/)

---

## Features

**Hidden for launch:** HYROX, cycle tracker, transformation programs, challenges, yoga, breathing, fasting and the recovery/readiness score are built but not shown. One switch, `LATER_PHASE` in `app/src/main/java/com/fitdecoded/india/LaunchFeatures.kt`, brings them back; saved data is kept. The table below also describes them.

| Area | What it does |
|---|---|
| Home | Daily streak with streak shields, XP levels from workouts and challenges, and rewards at streak milestones (3–365 days), every 5th level and each finished challenge; streak milestones can also unlock free Pro days (owner-configurable, checked by the server). Today's Readiness & Training Strain score (0–100%), calories (including calorie cycling and active burn credit) and macros, water, steps, the next workout and weight trend. Shows only your own data. |
| Transformation programs | Pick 30, 60, 90 or 100 days and a goal: the AI writes a workout plan with fixed training days and a 7-day meal plan (if it can't make both, nothing starts), then the app starts a habit challenge and turns on reminders. A roadmap shows today's session and meals, 2–4 training phases with deload weeks, workouts done vs planned, weight against a safe expected path, and milestones (before/halfway/after photos, weekly check-ins). Workout reminders fire only on training days and name the session. |
| Train | Exercise library (filtered by muscle, gear, difficulty & curated picks), workout plans + 4/6/8-week mesocycles with deloads, Strong/Hevy CSV importer, supersets, set types (`W`/`D`/`F`), per-set RPE + e1RM, live persistent rest-timer notification (`+15s` / `Skip`), mid-session swaps, interactive front/back anatomical muscle heatmap, share cards for stories, posts and stickers, PRs and progression hints. |
| Fuel | Indian-vegetarian-friendly food DB with 7 key micronutrients + curated backfill, live CameraX barcode scanner (Open Food Facts opt-in), on-device Nutrition-Label OCR, natural-language & voice meal parser, saved meal combos, copy any date / full day, 7-day meal plans made with AI on request (the page starts empty) with allergy/avoidance filters, weekly MacroFactor-style adaptive macro check-ins, calorie cycling & active calorie credit. |
| Progress | Weight history (Metric `kg/cm` or Imperial `lb/ft-in`, EWMA smoothed trend, goal ETA, scale photo OCR), body measurements with RFM/waist-to-height, private EXIF-stripped progress photos & comparison, PDF/CSV exports. |
| Watch & health | Two-way Health Connect sync: reads steps, distance, active calories, workouts, HR, resting HR, HRV, SpO₂, sleep, weight, Blood Pressure & Blood Glucose; writes weight, workouts, water and meals back. |
| Wellbeing & Labs | Daily Readiness & Strain score, guided Breathwork & mobility timer with haptics, Vitals & Blood Labs (13 clinical markers + Health Connect BP/glucose), opt-in Cycle & symptom awareness, persistent fasting/water/sleep/recovery/supplements & 30/60/100-day habit challenges. |
| Account & sync | Supabase account (required when configured; email) with PBKDF2 → AES-256-GCM encrypted cloud backup & conflict resolution. Optional Google Drive backup (nightly, hidden app folder, `drive.appdata` scope only) with one-tap restore on a new phone. |
| Coach | Persistent multi-turn AI coach chat grounded in your logged data, with voice input, care/first-aid triage, and one-tap confirmable quick-log actions (Gemini or Ollama optional; works offline). |
| Pro subscription | Google Play Billing (Google Pay, UPI, cards): weekly ₹30, monthly ₹100, 3 months ₹250, 6 months ₹450 and yearly ₹800. Core logging stays free. See [Subscriptions](docs/SUBSCRIPTIONS.md). |
| Platform | Android Home-Screen Widget with `+250 ml` quick water button, English plus Hindi, Gujarati, Marathi, Bengali, Tamil, Telugu and Kannada (on-device translation), Metric/Imperial units, Dark/Light/System themes, biometric app lock. |

## Privacy model

- All data is kept in the app's private storage: a Room database plus image files. Android cloud backup and device transfer are switched off (`allowBackup=false` and data-extraction rules).
- Before saving, photos are re-encoded, which strips EXIF data such as GPS location.
- **Nothing leaves the device without your consent:**
  - Cloud AI (Gemini) needs an explicit consent switch. Requests go through the `ai-proxy` server function, which holds the key.
  - Barcode lookups ask once before contacting Open Food Facts.
  - Ollama runs on your own computer. Plain `http://` is only allowed for private LAN addresses.
- API keys are kept encrypted with the Android Keystore (AES-GCM). They are never put in logs or backups.
- Backups are ZIP files with a manifest holding the database's SHA-256 checksum. You can add password encryption (PBKDF2 with 210k iterations, AES-256-GCM). Before a restore, the app checks the backup, shows what it contains and asks you to confirm. It also takes a safety backup of your current data first.

## Build

Requirements:
- **JDK 17–21.** AGP 8.10 does not run on newer JDKs.
- **Android SDK** with platform 36 and build-tools 36.0.0.

```bash
# one-time: local.properties (gitignored)
sdk.dir=C:/path/to/Android/Sdk
gemini.api.key=            # optional, debug builds only; release builds never embed it
supabase.url=              # optional; enables accounts and sync
supabase.key=              # Supabase publishable key
google.web.client.id=      # optional; needed for "Continue with Google"
# true shows "Continue with Google" (hidden for now)
google.signin.enabled=false
accounts.enabled=true      # default; set false to hide sign-in entirely

./gradlew :app:assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest      # unit tests
./gradlew :app:assembleStaging        # minified (R8), debug-signed, installs next to debug
./gradlew :app:bundleRelease          # signed AAB for Google Play
```

**Release signing.** Create a `keystore.properties` file (gitignored) in the project root:

```properties
storeFile=fitdecoded-release.jks
storePassword=…
keyAlias=fitdecoded
keyPassword=…
```

Without that file the release APK is built **unsigned**. You need to sign it before you can install it.

**Signed AAB without the laptop.** The *Build AAB for Play* workflow builds and signs on GitHub.

1. Once, on the laptop: run `powershell -ExecutionPolicy Bypass -File scripts\phone-build-setup.ps1` and paste the three secrets into GitHub as it asks.
2. From any device: *Actions › Build AAB for Play › Run workflow* on `main`.
3. Download the `.aab` from the draft at the top of *Releases* and upload it in Play Console. Leave the release as a draft, because publishing it makes the file public.

Raise `versionCode` before each build: Play refuses a code it has already seen.

**Email sign-up.** By default, *Confirm email* is switched off in Supabase (*Authentication › Sign In / Providers › Email*), so a new account is signed in right away and no email is sent. If you switch it on, a new account must confirm its email before it can sign in; the app supports this too. Sign-up sends a link, the app shows a *Confirm your email* step (open mail app, resend link), and opening the link brings you back to the app's sign-in screen. Password-reset links also open the app, where you set a new password. In the Supabase dashboard:

1. *Authentication › URL Configuration*: add `fitdecoded://auth-callback` to **Redirect URLs**. Without it, links open the Site URL in a browser instead of the app. The email is still confirmed, but the password reset won't work.
2. *Authentication › Emails › SMTP Settings*: set up your own SMTP provider (for example Brevo, Resend or Zoho). Supabase's built-in mailer only delivers to members of your Supabase team and sends very few emails per hour, so real users won't get their links without it.

**Gemini key.** If `gemini.api.key` is set in `local.properties`, the app copies it into Keystore-encrypted storage the first time it starts. Do not commit a key. If one has ever been shared publicly, rotate it.

## Install on a phone

1. Copy `app-debug.apk` to the phone, or run `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
2. Allow installing from this source when Android asks.
3. Complete onboarding. Your height is entered only once, here.
4. Optional:
   - Turn on Health Connect in *Settings › Privacy & data*.
   - Allow AI in *Settings › Privacy & data › AI features*.
   - Turn on the biometric lock in *Settings › Privacy & data*.

## Tech stack

Kotlin 2.1, Jetpack Compose (Material 3), Room 2.7 (schema v4, 40 entities, exported schemas and non-destructive migrations v1→v2→v3→v4), CameraX 1.4, Credential Manager (Google sign-in), Supabase Auth and Storage over REST, DataStore, WorkManager, Health Connect 1.1, on-device ML Kit (text recognition, barcode scanning, translation), OkHttp, kotlinx-serialization and Coil. minSdk 26 and targetSdk 36.

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Feature implementation report](docs/FEATURE_REPORT.md)
- [Test report](docs/TEST_REPORT.md)
- [Known limitations](docs/KNOWN_LIMITATIONS.md)
- [Google Play release kit](docs/PLAY_STORE.md)
- [Accounts, sync and Google sign-in setup](docs/ACCOUNTS_SETUP.md)
- [Privacy policy](docs/PRIVACY_POLICY.md)
- [Subscriptions setup](docs/SUBSCRIPTIONS.md)

## Disclaimer

FITDECODED gives general fitness and nutrition information. It is not medical advice. Nutrition values from photos and from the built-in database are estimates. Talk to a qualified professional before making big changes to your diet, training or supplements.
