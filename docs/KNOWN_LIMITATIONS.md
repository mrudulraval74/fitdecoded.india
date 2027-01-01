# Known Limitations & Production Checklist

App version 1.12.0 (code 76) · checked in the code on 1 January 2027

## Hardware / Environment Verification Gaps

- **Tests:** More than 500 unit tests in `app/src/test` check the rules, parsers, plans, sync and money sums. Tests in the `qa` folder run the real app, database and alarms on a simulated phone. They replace most, but not all, of a real phone: camera, microphone, alarms on each brand, Health Connect and Google Play need a person.
- **Release Bundle Size:** Bundled offline ML Kit models (OCR, barcode, translation) keep scanning 100% functional without network, and make the upload file large: 80 MB when 1.10.12 was measured on 22 Dec 2026, not measured again for this version. Google Play sends each phone only its own part (see PLAY_READINESS.md, 2.1 and 2.2).
- **Hardware-Dependent APIs:** CameraX live viewfinder, ML Kit on-device OCR/barcode/translation downloads, Android `SpeechRecognizer`, `BiometricPrompt`, WorkManager reminder alarms, Health Connect live sync, and home-screen widget pinning must be verified interactively on a real phone.

## Functional Scope & Disclaimers

- **Medical Disclaimer:** Biomarker reference ranges, BF% (RFM), and AI/offline coach triage are general wellness & informational tools only — not a medical device or clinical diagnosis.
- **Exercise Media:** Exercise cards include instructions, safety tips, muscle heatmaps, and an optional on-device launch to YouTube form tutorials rather than bundled video files (keeping APK size manageable).
- **Scale & Label OCR:** Seven-segment LCD scale displays or curved/glossy packets may need manual correction, or the AI reader after consent.
- **WorkManager Timers:** Periodic reminder checks use WorkManager (>= 15-minute OS scheduling windows) and Android may batch background delivery in Doze mode. Live session rest timers use an ongoing high-priority alarm + notification.
- **Translation:** Seven Indian languages are translated by the phone. No person has read every sentence. First-aid guides can be read in English.
- **Grocery list:** The list a meal plan makes is kept in the database, but no page shows or exports it in this version.
- **Hidden features:** HYROX, cycle tracker, transformation programs, challenges, yoga, breathing, fasting and the recovery score are in the code and not shown (see `LaunchFeatures.kt`).
- **Single Profile Per Install:** Multiple accounts can switch via encrypted Supabase sync, while the local SQLite database holds one active user profile at a time.
- **Launcher / Splash Art:** `app/src/main/res/drawable-nodpi/fitdecoded_logo.png` is optional; the vector FD monogram is active when omitted (`docs/store/play_store_icon_512.png` is present for Play Store).

## Security & Public Release Hygiene

- **API Keys:** `release` builds automatically force `BuildConfig.GEMINI_API_KEY` to `""`. AI requests go through the `ai-proxy` server function, which holds the Gemini key as a Supabase secret, so users need no key.
- **Account Deletion & Privacy:** Keep your hosted web Privacy Policy and Account Deletion URLs aligned with [PLAY_STORE.md](PLAY_STORE.md) and [PRIVACY_POLICY.md](PRIVACY_POLICY.md).
- **Release Testing:** Always smoke-test `app-staging.apk` (minified with R8, `com.fitdecoded.india.staging`) and verify signed `:app:bundleRelease` before publishing to Production.
