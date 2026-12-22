# FitDecoded — Privacy Policy

**Effective date:** 22 December 2026
**App:** FitDecoded (Android, package `com.fitdecoded.india`)
**Developer:** VERIQON TECHNOLOGIES — https://veriqon-technologies.onrender.com/

FitDecoded is a fitness, nutrition and body-progress tracker built to be **local-first**: your data is stored on your phone, and nothing leaves it unless you turn on a feature that needs to, after we tell you what will be sent.

## 1. Data the app stores on your phone

- **Profile:** name, date of birth, gender (optional), height, weight goals, diet preference, food allergies/avoidances, training preferences and unit preferences (metric/imperial).
- **Body data:** weight entries, body measurements, progress photos, your profile photo.
- **Activity and nutrition:** meals, saved meal combos, grocery checklists, recipes, micronutrients, workouts, sets, RPE and personal records, water, sleep, recovery check-ins, supplements, challenges and habits.
- **Labs & optional wellbeing:** personal vitals and lab biomarkers (such as blood pressure, fasting/post-meal glucose, HbA1c, Vitamin D/B12 and lipids), coach conversation history, and **opt-in** cycle & symptom logs (only when switched on by you).
- **Health Connect data**, only if you connect it (see section 4).

This data is kept in the app's private storage. Android's cloud backup and device-to-device transfer are **switched off** for FitDecoded. Photos are re-encoded when imported, which removes hidden metadata such as GPS location.

## 2. Account and encrypted cloud sync

When cloud accounts are enabled in a release build, you sign in or register with email (or Google, when configured) to access the app and optionally link an encrypted cloud backup. We store:

- your **email address** and account ID with our authentication provider (Supabase); and
- if you turn on sync, **one encrypted file** containing your FitDecoded data.

The sync file is encrypted **on your phone** with a passphrase only you know (AES-256-GCM; the key is derived with PBKDF2). We can't read it, and neither can our providers. If you forget the passphrase, the cloud copy can't be recovered.

**Deleting your account:** go to *Profile › Sync settings › Delete account*. This deletes your account and your cloud file. You can also request deletion without the app by emailing privacy@veriqon.com from the address you signed up with, or through the "Delete your account" page linked from our Google Play listing.

## 3. Optional AI features and on-device camera scanning

- **Camera permission:** Used strictly when you open the live barcode scanner, photograph a nutrition facts label, scale display, meal, or progress photo. Barcode scanning, nutrition-label OCR and scale reading run **on-device** using CameraX and ML Kit without uploading images.
- **Optional cloud AI features** (meal-photo nutrition estimation, AI recipes, body-photo analysis, cloud coach chat answers) are **off by default**:
  - AI uses **Google Gemini**. The photo or question you choose is sent only after you give explicit consent, either the first time you use an AI feature or in *Settings › AI features*, where you can also withdraw it. Body-photo analysis asks for confirmation **every time**. Google's terms apply to that processing. The request passes through our server (Supabase), which forwards it to Google and keeps only a usage record (install ID, feature, model, token count, cost estimate and time). Your photo and question are **not** stored on our server.
  - If you **report an AI answer** (the Report link under it), that answer's text and your optional note are sent to our server so we can review it. Nothing else is included.
  - Without AI consent, offline tools (coach engine, offline food/recipe parsing, workout planner, wellness timers) run locally on your phone.

## 4. Health Connect

If you connect Health Connect, FitDecoded:

- **reads** only the data types you allow: steps, distance, active calories, exercise sessions, heart rate, resting heart rate, heart-rate variability, blood-oxygen saturation, sleep, blood pressure, blood glucose and weight. It uses them to show your activity, readiness, vitals and progress inside the app.
- **writes** only the data types you allow: weight, exercise sessions, hydration, nutrition and sleep you log in FitDecoded, so your other health apps stay up to date.
- reads and writes when you open the app or log something and, if you allow **"Access data in the background"** in Health Connect, about every 15 minutes while the app is closed, so Today and your readiness score are already up to date when you open it. You can turn background access off in Health Connect at any time; syncing then happens only while the app is open.

Data obtained through Health Connect is used **only to provide these features to you**. It is never sold, never used for advertising, never used to train AI models, and never shared with third parties. It only leaves your phone if you turn on encrypted sync (section 2) or choose an AI analysis (section 3). You can change or revoke access at any time in Health Connect.

## 5. Barcode lookups, exercise photos and languages

When you scan a barcode and agree to online lookups, only the **barcode number** is sent to Open Food Facts to fetch the product's nutrition values.

When you open an exercise from the open exercise library, its demonstration photos are downloaded from GitHub (raw.githubusercontent.com, the public free-exercise-db project). Only the normal web request for the picture is made; no personal data is sent.

If you choose Hindi or Gujarati, the app downloads that language pack once from Google (ML Kit). Translation then happens entirely on your phone: the text on your screen is never sent to Google or anyone else for translation. If AI is turned on, the AI is asked to reply in your chosen language.

## 5a. Subscriptions, crash reports and issue reports

- FITDECODED Pro is sold through Google Play Billing. Google handles the payment (Google Pay, UPI, cards) under Google's own privacy policy. The app only receives a purchase token and whether your subscription is active; it never sees your card or UPI details.
- If the app crashes, the technical details (app version, phone model, Android version and the error) are saved on your phone. Nothing is sent unless you choose **Send report** on the next launch. The report then goes to our server (Supabase) so we can fix the problem; it contains no health data, name or email. If our server can't be reached, your phone's share sheet opens instead so you decide where it goes.
- You can report an app issue from the bug icon in a page's top bar. Only when you tap **Send report**, the app sends the page, issue type, title, your description, optional reproduction steps and expected behavior, app version, phone model, Android version, language/locale and the random install ID to our server (Supabase). The owner can review it and mark it fixed. No logs, photos or health records are attached. A salted one-way hash of your network address is used only to limit spam and is deleted after seven days; the raw address is not stored with your report. Do not include passwords, contact details or health information in the text you write.

## 5b. App statistics and gym referrals

To run the service, the app sends our server (Supabase) a small status message when it opens:

- a **random install ID** created by the app (not your phone's advertising ID or IMEI; reinstalling makes a new one);
- a **one-way hash of Android's app-specific device ID**, only so the free trial can be used once per phone (the ID itself never leaves your phone, and the hash can't be turned back into it or linked to other apps);
- the app version, phone model, Android version and language;
- whether you have FITDECODED Pro, your plan and purchase records (order ID, plan and price; never card or UPI details);
- your account email, only if you're signed in; and
- the gym you're linked to, only if you enter a gym referral code. The gym is told how many members joined with its code and earns a commission on their subscriptions; it never sees your health data.

No health, nutrition, workout, body or Health Connect data is ever part of these messages. They're used only to run the app (settings, subscriptions, AI limits, gym commissions) and to see how many people use it.

**Optional usage analytics (off unless you turn it on).** In *Settings › Privacy & Data* you can choose **Share usage analytics**. If you do, the app also sends, with the install ID and app version, how many times a day each feature's page was opened and how many times something was logged with one tap (for example "water: 3 opens, 2 logs"). Only the feature name, the date and those two counts are sent; never amounts, foods, weights, doses or any other health data. We use them to see which features people find and which stay hidden. Counts are kept for 12 months. Turning the switch off stops sharing and deletes any counts not yet sent from your phone.

## 5c. Consent records

To show which permissions you gave, our server (Supabase) keeps a record each time you agree to or withdraw:

- this privacy policy (and which version you saw);
- storing and using your health data on your phone to personalise workouts and meals;
- cloud AI processing (section 3); and
- online barcode lookups (section 5); and
- optional usage analytics (section 5b).

Each record holds only the install ID, your account ID if you're signed in, the consent, yes or no, the policy version, the app version, language and time. It never contains the health data the consent covers. Records are kept as proof of consent while your account or install exists, and you can withdraw any optional consent at any time in *Settings*.

## 5d. Health safety checks

Workout and meal suggestions are checked against the conditions, injuries, medicines, vitals and lab results you enter (for example, no maximal lifts with high blood pressure, fewer sweets with high blood sugar, and a rest day with a dangerously high reading). This check runs **entirely on your phone**; these details aren't sent to our server. It's a cautious filter, not a diagnosis, and it doesn't replace your doctor's advice.

## 6. What we never do

- No advertising, no third-party analytics or tracking SDKs, no selling of data.
- No access to your contacts, precise location or background photo library. Photos use the Android photo picker or explicit in-app capture.

## 7. Security

API keys and your session are encrypted with the Android Keystore. You can add a biometric or device lock. Backups you export can be password-encrypted.

## 8. Children

FitDecoded is intended for adults (18+) and isn't directed at children.

## 9. Your choices and retention

Your data stays until you delete it. You can export everything (PDF/CSV/backup), delete individual entries, turn off opt-in cycle tracking, wipe all data with *Settings › Privacy & Data › Reset app*, or uninstall the app. Cloud data is deleted when you delete your account.

## 10. Changes and contact

We'll update this page if anything changes and show a notice in the app for material changes. For questions or requests, contact VERIQON TECHNOLOGIES at privacy@veriqon.com or via https://veriqon-technologies.onrender.com/.

FitDecoded provides general fitness information, estimates and tracking tools, and is not a medical device or medical advice.
