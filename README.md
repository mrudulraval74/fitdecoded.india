# FITDECODED

**UNDERSTAND YOUR BODY. TRAIN SMARTER.**

FITDECODED is a local-first Android app for tracking fitness, nutrition, workouts and body changes. Your data stays on your phone. An account is optional: sign in with email or Google to get end-to-end encrypted cloud sync. There are no ads and no analytics.

Developed by [VERIQON TECHNOLOGIES](https://veriqon-technologies.onrender.com/) ·
[Instagram](https://www.instagram.com/fitdecoded.india?avpt=MWQ1ZGJycDhuYm5jOA%3D%3D) ·
[Facebook](https://www.facebook.com/share/1EDjhZAdyp/)

---

## Features

| Area | What it does |
|---|---|
| Home | Today's calories and macros, water, steps, the next workout and weight trend. It only shows your own data; with nothing logged you see empty states, not samples. |
| Train | Exercise library (~65 exercises, 13 muscle groups), workout plans (5 templates or your own), and live sessions that survive app restarts. Also history, personal records, progressive-overload suggestions (never applied automatically) and an AI next-workout coach you can accept, edit or reject. |
| Fuel | Meals by type, an Indian-vegetarian-friendly food database (~80 items, each with a source label), custom foods, recipes, barcode lookup (Open Food Facts, only after you agree), AI meal-photo estimates you can edit, and nutrition insights. |
| Progress | Weight history (manual entry, or a scale photo read on the device that you confirm before it saves), body measurements, and private progress photos. Each photo has a detail page showing weight, BMI and changes since the previous photo, plus optional AI body analysis. Also side-by-side comparison and reports exported as PDF or CSV. |
| Watch & health | Two-way Health Connect sync. Reads steps, distance, active calories, workouts, heart rate, resting HR, HRV, SpO₂, sleep and weight from your watch app. Writes your weight, workouts, water and meals back. |
| Account & sync | Optional Supabase account (email or Google). Sync uploads one backup file, encrypted on the phone with your passphrase (PBKDF2 → AES-256-GCM). It shows when the cloud copy has an update or conflicts with this phone, and the account can be deleted in the app. |
| Lifestyle | Water, sleep, recovery, activity (manual entry plus Health Connect, without counting steps twice), supplements (stock and intake only, no dosing advice), challenges and habits. |
| Coach | An assistant whose answers are based on your logged data. It works offline with built-in rules; it uses Gemini or Ollama only if you have set one up. |
| Profile | Profile photo, several goals at once (for example muscle gain plus healthy weight gain), nutrition targets (calculated or your own), reminders, backup and restore, privacy settings, biometric lock, and an About page. |

## Privacy model

- All data is kept in the app's private storage: a Room database plus image files. Android cloud backup and device transfer are switched off (`allowBackup=false` and data-extraction rules).
- Before saving, photos are re-encoded, which strips EXIF data such as GPS location.
- **Nothing leaves the device without your consent:**
  - Cloud AI (Gemini) needs a key you provide and an explicit consent switch.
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
google.web.client.id=      # optional; shows "Continue with Google"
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

**Email sign-up.** By default, *Confirm email* is switched off in Supabase (*Authentication › Sign In / Providers › Email*), so a new account is signed in right away and no email is sent. If you switch it on, a new account must confirm its email before it can sign in; the app supports this too. Sign-up sends a link, the app shows a *Confirm your email* step (open mail app, resend link), and opening the link brings you back to the app's sign-in screen. Password-reset links also open the app, where you set a new password. In the Supabase dashboard:

1. *Authentication › URL Configuration*: add `fitdecoded://auth-callback` to **Redirect URLs**. Without it, links open the Site URL in a browser instead of the app. The email is still confirmed, but the password reset won't work.
2. *Authentication › Emails › SMTP Settings*: set up your own SMTP provider (for example Brevo, Resend or Zoho). Supabase's built-in mailer only delivers to members of your Supabase team and sends very few emails per hour, so real users won't get their links without it.

**Gemini key.** If `gemini.api.key` is set in `local.properties`, the app copies it into Keystore-encrypted storage the first time it starts. You can replace or remove it later in *Settings › AI*. Do not commit a key. If one has ever been shared publicly, rotate it.

## Install on a phone

1. Copy `app-debug.apk` to the phone, or run `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
2. Allow installing from this source when Android asks.
3. Complete onboarding. Your height is entered only once, here.
4. Optional:
   - Turn on Health Connect in *Profile › Settings*.
   - Set up AI in *Settings › AI*.
   - Turn on the biometric lock in *Settings › Privacy*.

## Tech stack

Kotlin 2.1, Jetpack Compose (Material 3), Room 2.7 (schema v2, exported schemas and explicit migrations), Credential Manager (Google sign-in), Supabase Auth and Storage over REST, DataStore, WorkManager, Health Connect 1.1, on-device ML Kit (text recognition and barcode scanning), OkHttp, kotlinx-serialization and Coil. minSdk 26 and targetSdk 36.

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Feature implementation report](docs/FEATURE_REPORT.md)
- [Test report](docs/TEST_REPORT.md)
- [Known limitations](docs/KNOWN_LIMITATIONS.md)
- [Google Play release kit](docs/PLAY_STORE.md)
- [Accounts, sync and Google sign-in setup](docs/ACCOUNTS_SETUP.md)
- [Privacy policy](docs/PRIVACY_POLICY.md)

## Disclaimer

FITDECODED gives general fitness and nutrition information. It is not medical advice. Nutrition values from photos and from the built-in database are estimates. Talk to a qualified professional before making big changes to your diet, training or supplements.
