# Google Play release kit: FitDecoded 1.12.0

App version 1.12.0 (code 76) · checked in the code on 1 January 2027

Everything needed to submit FitDecoded to Google Play: the files to upload, the listing text, and the answers for each Play Console form. Work through it top to bottom.

| Item | Value |
|---|---|
| Package | `com.fitdecoded.india` |
| Version | 1.12.0 (`versionCode 76`) |
| Upload file | `app/build/outputs/bundle/release/app-release.aab` (build with *Actions › Build AAB for Play*, or `./gradlew :app:bundleRelease`) |
| Signing | Upload key `keystore/fitdecoded-upload.jks` (alias `fitdecoded-upload`). Enrol in **Play App Signing**. |
| Upload key SHA-1 | `D8:51:2F:F8:8A:C1:7C:16:BA:FA:1E:AC:27:30:55:B5:2F:1A:E1:81` |
| Developer | VERIQON TECHNOLOGIES |
| Category | Health & Fitness |
| Min / target SDK | 26 / 36 |

> **Keep the upload key safe.** Back up `keystore/fitdecoded-upload.jks` and `keystore.properties` (which holds its password) somewhere off this PC, for example in a password manager. Neither file is in git. If they're lost, Google can reset the upload key, but that takes days.

---

## 1. Before you submit (blocking)

- [ ] **Play Console developer account.** New personal accounts must run a **closed test with at least 12 testers for 14 continuous days** before they can apply for production access. Organisation accounts are exempt; use a D-U-N-S number for VERIQON TECHNOLOGIES to register as one.
- [x] **Public privacy policy URL.** `https://veriqontechnologies.in/privacy-policy/`. A copy is on the owner console site at `/privacy/` (built from `owner-web/public/privacy/index.html`, generated from [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md)). Regenerate it when the policy changes.
- [x] **Account-deletion web page.** `https://veriqontechnologies.in/delete-account/`, with a copy on the owner console site (`owner-web/public/delete-account/index.html`): in-app steps, email request, and what is deleted or kept.
- [ ] **Support email** `support@veriqontechnologies.in`: send it a mail and answer it, to be sure it works.
- [ ] **Supabase.** Run [`SUPABASE_SETUP.sql`](SUPABASE_SETUP.sql), then add your own SMTP provider. See [`ACCOUNTS_SETUP.md`](ACCOUNTS_SETUP.md). Without this, cloud sync and in-app account deletion fail, and reviewers test deletion.
- [ ] **Rotate the Gemini API key** that was shared during development. Release builds don't contain it. AI runs through the `ai-proxy` server function, which holds the key as a Supabase secret (`GEMINI_API_KEY`), so users need no key of their own.
- [ ] Optional: **Google sign-in.** Follow `ACCOUNTS_SETUP.md` §3 and add the **Play app-signing SHA-1** (Play Console › Test and release › App integrity) as an Android OAuth client.

---

## 2. Store listing

**App name** (30 characters max)
```
FitDecoded: Fitness Tracker
```

**Short description** (80 characters max)
```
Log workouts, Indian meals, weight and medicine times. Private, works offline.
```

**Full description** (4000 characters max)
```
EAT RIGHT. TRAIN SMART. DECODE YOUR FITNESS.

FitDecoded keeps your workouts, Indian meals, weight and medicine times in one private place. Create an account once, then log everything without internet. Your data stays on your phone. No ads.

FREE
• Log workouts: sets, reps, supersets, warm-up and drop sets, with a rest timer in your notifications
• 1 lakh+ foods offline, from roti and dal to packed foods, in katori, piece and glass sizes
• Log a meal by typing or saying "2 roti and 1 katori dal"
• Water, sleep, activity and weight in metric or imperial units
• Medicine reminders with refill alerts, a medical ID and first-aid guides with emergency numbers
• App lock, and backup files you can protect with a password

PRO
• AI coach chat, meal-photo estimates, and workout and 7-day meal plans for your diet and allergies, made with Google Gemini and only when you ask
• Barcode and nutrition-label scanner
• Full workout history, muscle charts, and import from Strong or Hevy
• Progress photos, body measurements, vitals and lab results, supplements with stock alerts
• Health Connect: read steps, heart rate, sleep, blood pressure, glucose and weight from your watch or scale, and write your workouts, water, meals, sleep and weight back
• Encrypted cloud sync between your phones, reports as PDF or CSV, and home-screen widgets

Pro is a subscription that renews by itself: weekly, monthly, 3 months, 6 months or yearly. The price is shown before you pay. Cancel any time in Google Play. You can try Pro free for 3 days without a card.

LANGUAGES
English, and Hindi, Gujarati, Marathi, Bengali, Tamil, Telugu and Kannada translated on your phone.

PRIVATE BY DESIGN
Photos lose their location before they are saved. AI, usage counts and cloud sync are each your choice. Delete your account and its cloud copy in the app at any time.

IMPORTANT
FitDecoded is not a medical device and does not diagnose, treat, cure, or prevent any medical condition. Talk to a doctor or another healthcare professional before you make medical decisions, change a medicine or start a new diet or training plan. Food values, calorie targets and AI answers are estimates. In an emergency in India, call 112.

Developed by VERIQON TECHNOLOGIES.
```

The text names only what the launch build shows. Google asks health apps to say that they are [not a medical device and to send people to a professional](https://support.google.com/googleplay/android-developer/answer/16679511?hl=en), so keep the last part. If Google Drive backup or a hidden feature is switched on later, add it here and in §3 and §4.

**Graphics**

| Asset | File |
|---|---|
| App icon 512×512 | `docs/store/play_store_icon_512.png` |
| Feature graphic 1024×500 | `docs/store/feature_graphic_1024x500.png` |
| Phone screenshots (2–8) | `docs/store/screenshots/` (local only, not in git, because they show real data). For the public listing, retake them with a demo profile. |

**Contact details:** website `https://veriqontechnologies.in/`, email `support@veriqontechnologies.in`.

**URLs for Play Console (22 Dec 2026):** privacy policy `https://veriqontechnologies.in/privacy-policy/`, delete-account `https://veriqontechnologies.in/delete-account/`.

**Other answers:** Advertising ID: No. Content rating: category *All other app types*, Yes only to digital purchases (and generative AI if asked). App access: give a test email/password (sign up in the app and confirm the email) and give that account Pro from the owner console for at least 90 days, so it does not end during the review.

---

## 3. App content (Policy › App content)

| Form | Answer |
|---|---|
| Privacy policy | Your public URL (§1) |
| Ads | **No, my app does not contain ads** |
| App access | **Login / registration required when accounts are enabled.** Reviewers must be able to reach every feature on the first try: give a working test account, and if Pro features are behind the paywall, say in the notes how to reach them (for example a licence-tester account or a test account with Pro). Missing or broken test logins are one of the most common first-review rejections. Everyone signs in with an email account before using the app; fitness data stays local, with optional encrypted cloud sync. Provide a test email/password in Play Console notes so reviewers can sign in and verify cloud sync and in-app deletion (`Settings › Account & Pro › Account and cloud sync › Delete account`). |
| Content rating (IARC) | Category **Reference, News or Educational / Health & Fitness**. Answer *No* to violence, sexuality, language, drugs, gambling and user-to-user communication. Expected rating: **Everyone / 3+**. |
| Target audience | **18 and over** only. The app is not designed for children. |
| News app | No |
| COVID-19 app | No |
| Data safety | See §4 |
| Government app | No |
| Financial features | None |
| Health apps declaration | Select **Activity and Fitness**, **Nutrition and Weight Management**, **Sleep Management**, **Medication and Treatment Management** (reminders and a log, never a dose suggestion) and **Emergency and First Aid** (guides and helplines). Names from [Google's form](https://support.google.com/googleplay/android-developer/answer/14738291). Do not select Clinical Decision Support or a medical device. Do not select **Period Tracking** or **Stress Management**: the cycle tracker and breathing are hidden in this release (see `LaunchFeatures.kt`); add it when that feature ships. See §5. |
| Permissions declaration | **Camera (`android.permission.CAMERA`):** requested when the user opens the live barcode scanner or camera capture; barcode scanning & OCR run on-device. |
| Account deletion | In-app: *Settings › Account & Pro › Account and cloud sync › Delete account*. Web: your deletion page URL (§1). |

---

## 4. Data safety form

General answers:
- **Does your app collect or share any of the required user data types?** Yes.
- **Is all user data encrypted in transit?** Yes (HTTPS/TLS only).
- **Do you provide a way for users to request that their data be deleted?** Yes: in the app and via the web page.

"Collected" means sent off the device. Data that stays on the phone doesn't need to be declared. An account is needed to use the app, so the email and user ID are **Required**. Cloud sync and AI are choices, so those types are **Optional**.

| Data type | Collected | Shared | Optional | Purpose | Why |
|---|---|---|---|---|---|
| Personal info › **Email address** | Yes | No | No | Account management | Sign-in (Supabase Auth) |
| Personal info › **User IDs** | Yes | No | No | Account management | Supabase account ID |
| Personal info › **Name** | Yes | No | Yes | App functionality | Inside the end-to-end encrypted sync file |
| Health and fitness › **Health info** | Yes | No | Yes | App functionality | Encrypted sync file; with AI on, the health summary (diet, allergies, conditions, medicines, vitals, lab results) sent with coach, plan and recipe requests, and lab-report or medicine-label photos the user scans |
| Health and fitness › **Fitness info** | Yes | No | Yes | App functionality | Encrypted sync file; with cloud AI on, body stats, training notes and 7-day watch averages (steps, sleep, heart rate, HRV, SpO2) in the AI health summary |
| Photos and videos › **Photos** | Yes | No | Yes | App functionality | Encrypted sync file; meal, body, lab-report or label photo sent to Gemini only when the user taps Analyse or Scan after consenting |
| App info and performance › **Crash logs** | Yes | No | Yes | App functionality (fixing crashes) | Only when the user taps Send report after a crash |
| Device or other IDs › **Device or other IDs** | Yes | No | No | App functionality, fraud prevention | Random install ID (not the advertising ID or IMEI): settings, Pro status, AI limits, gym link; one-way hash of the app-specific Android ID: one free trial per phone; salted hash of the IP address (cleared after 7 days): trial and AI abuse checks |
| Financial info › **Purchase history** | Yes | No | Yes | App functionality, account management | Order ID, plan, price and date of Pro purchases (never card or UPI details) |
| App activity › **Other user-generated content** | Yes | No | Yes | App functionality (safety, fixing problems) | An AI answer the user chooses to report, with their optional note; an app-issue report the user writes and sends from the bug icon (title, description, steps, page); coach questions and typed-food descriptions sent to Gemini when the user asks (processed ephemerally) |
| App activity › **App interactions** | Yes | No | Yes | Analytics | Only with *Settings › Privacy & data › Privacy and delete data › Share usage analytics* on: per feature and day, page opens and one-tap log counts (no health values) |
| App activity › **Other actions** | Yes | No | No | App functionality, legal compliance | Consent records: which consents were given or withdrawn, policy version and time |
| App info and performance › **Diagnostics** | Yes | No | No | Analytics, app functionality | Google ML Kit (scanning and translation) sends phone model, app version, speed and error counts, and the two languages of a translation. Never photos or texts. See [Google's list](https://developers.google.com/ml-kit/android-data-disclosure) |
| Location / Contacts / Messages / Web browsing | **No** | No | n/a | n/a | No third-party analytics, crash SDKs or ads |

Notes for the form:
- **Shared = No.** Google (Gemini) and Supabase act as **service providers** processing on our behalf. Under Play's definitions, sending data to them is not "sharing".
- **Ephemeral processing:** Gemini requests are processed only to return the result. They aren't stored by FitDecoded.
- The barcode lookup sends only a product barcode to Open Food Facts, which isn't user data.
- Health Connect data is never used for ads and never sold. It only leaves the phone inside the user's encrypted sync file or an AI request the user starts.
- The setup health check (conditions, medicines, vitals) is stored on the phone only; it is declared under Health info because it can be part of an AI request or the encrypted sync file.

---

## 5. Health Connect permissions declaration

Play Console › App content › **Health apps** › Health Connect. Declare each permission with this justification.

**Read** (shown in the app's *Watch & health*, *Activity*, *Sleep* and *Progress* screens):

| Permission | Justification |
|---|---|
| READ_STEPS, READ_DISTANCE | Show daily steps and distance from the user's watch on the Activity and Home screens. |
| READ_ACTIVE_CALORIES_BURNED | Show active energy and adjust the daily calorie balance. |
| READ_EXERCISE | Import workouts recorded on the watch into training history. |
| READ_HEART_RATE, READ_RESTING_HEART_RATE, READ_HEART_RATE_VARIABILITY | Show heart-rate, resting heart-rate and HRV trends, and suggest lighter workouts after hard days. |
| READ_OXYGEN_SATURATION | Show SpO₂ alongside sleep. |
| READ_SLEEP | Show sleep duration and trends, and suggest lighter workouts after short nights. |
| READ_BLOOD_PRESSURE | Import resting systolic/diastolic readings into Vitals & blood labs. |
| READ_BLOOD_GLUCOSE | Import fasting/post-meal blood glucose readings into Vitals & blood labs. |
| READ_WEIGHT | Import weigh-ins from smart scales into the weight trend. |

**Write:**

| Permission | Justification |
|---|---|
| WRITE_WEIGHT | Weigh-ins logged in FitDecoded appear in the user's other health apps. |
| WRITE_EXERCISE | Workouts logged in FitDecoded appear in the user's other health apps. |
| WRITE_HYDRATION | Water logged in FitDecoded appears in the user's other health apps. |
| WRITE_NUTRITION | Meals logged in FitDecoded appear in the user's other health apps. |
| WRITE_SLEEP | Sleep logged in FitDecoded appears in the user's other health apps. |

- **Background read: requested** (`READ_HEALTH_DATA_IN_BACKGROUND`, only on phones where Health Connect supports it). Declare it with: *"Steps, workouts, sleep and heart data from the user's watch are synced about every 15 minutes while the app is closed (WorkManager, `HealthSyncWorker`), so the Today and Health screens are current when the user opens the app and the home-screen widget shows today's numbers."* The user can switch it off in Health Connect; sync then runs only while the app is open. The manifest declares this permission, so leaving it out of the declaration gets the release rejected.
- The privacy-policy rationale screen (`PrivacyPolicyActivity`) is linked from Health Connect's permission sheet, as required.
- Limited use: Health Connect data is used only to provide the features above. It isn't used for ads, isn't sold, and isn't used to train AI models.

---

## 6. Suggested account-deletion web page

```
Delete your FitDecoded account

In the app: open FitDecoded › Settings › Account & Pro › Account and cloud sync › Delete account.
This permanently deletes your account (email and account ID) and your
encrypted cloud backup. Data stored only on your phone is removed when
you uninstall the app or use Settings › Privacy & data › Privacy and delete data › Reset app.

Can't access the app? Email support@veriqontechnologies.in from the address you signed
up with, with the subject "Delete my FitDecoded account". We delete the
account and its cloud backup within 30 days. Nothing is kept.
```

---

## 7. Release steps

1. `gradle :app:bundleRelease`. The output is signed with the upload key.
2. Play Console › Create app: name *FitDecoded*, language English (India), App, Free.
3. Fill in sections 2–5.
4. **Testing › Closed testing**: create a track, add at least 12 testers by email, and upload the `.aab`. The first upload enrols you in Play App Signing.
5. Copy the **app-signing SHA-1** from *App integrity*. Add it to the Google OAuth Android client if Google sign-in is used.
6. After 14 days of testing, apply for production access, then promote the release.
7. For each update, raise `versionCode` (and `versionName`) in `app/build.gradle.kts`.

## 8. Pre-launch checks done

- Release (R8-minified) build installed and run on a real device (Android 16): welcome, onboarding and tabs. No crashes.
- Every database upgrade up to version 8 has a migration; the first one was tested on a device with existing data.
- All unit tests pass (run on every pull request by the *Android CI* workflow).
- The release build contains no API keys (`GEMINI_API_KEY` is forced empty). The Supabase publishable key is a public key by design and is protected by row-level security.
- Progress-photo capture saves, lists and opens the detail page on device.
