# Known Limitations & Production Checklist

## Hardware / Environment Verification Gaps

- **Instrumented Compose UI / Migration Tests:** Unit tests (`131` passing across `13` test suites in `app/src/test`) verify domain math, parsers, 7-segment scale OCR, planners, CSV import, biomarkers, readiness, cycle logic, unit round-trips, Health Connect mapping, reminders, daily workflow helpers, mandatory login launch gating, per-item medication/supplement reminders, cloud sync reconciliation and row-level merge of phone/cloud data, plan auto-fill slot mapping, share-card helpers, WCAG brand contrast & route encoding, ProfileForm state/unit switching, household food unit scaling, and mesocycle/reminder scheduling helpers; `AppDatabase` schemas `1.json`–`5.json` are preserved unchanged. End-to-end Compose UI instrumented tests require a real Android device or emulator.
- **Release Bundle Size:** Bundled offline ML Kit models (OCR, barcode, translation) keep scanning 100% functional without network, yielding a `64.11 MB` AAB (Play App Signing delivers smaller split APKs per device ABI).
- **Hardware-Dependent APIs:** CameraX live viewfinder, ML Kit on-device OCR/barcode/translation downloads, Android `SpeechRecognizer`, `BiometricPrompt`, WorkManager reminder alarms, Health Connect live sync, and home-screen widget pinning must be verified interactively on a real phone.

## Functional Scope & Disclaimers

- **Medical Disclaimer:** Biomarker reference ranges, BF% (RFM), cycle phase estimates, readiness scores, and AI/offline coach triage are general wellness & informational tools only — not a medical device or clinical diagnosis.
- **Exercise Media:** Exercise cards include instructions, safety tips, muscle heatmaps, and an optional on-device launch to YouTube form tutorials rather than bundled video files (keeping APK size manageable).
- **Scale & Label OCR:** Seven-segment LCD scale displays or curved/glossy packets may need manual correction or an optional Gemini/Ollama fallback when enabled.
- **WorkManager Timers:** Periodic reminder checks use WorkManager (>= 15-minute OS scheduling windows) and Android may batch background delivery in Doze mode. Live session rest timers use an ongoing high-priority alarm + notification.
- **Single Profile Per Install:** Multiple accounts can switch via encrypted Supabase sync, while the local SQLite database holds one active user profile at a time.
- **Launcher / Splash Art:** `app/src/main/res/drawable-nodpi/fitdecoded_logo.png` is optional; the vector FD monogram is active when omitted (`docs/store/play_store_icon_512.png` is present for Play Store).

## Security & Public Release Hygiene

- **API Keys:** `release` builds automatically force `BuildConfig.GEMINI_API_KEY` to `""`. Users enter their own key in *Settings › AI*, where it is stored in Android Keystore-encrypted preferences.
- **Account Deletion & Privacy:** Keep your hosted web Privacy Policy and Account Deletion URLs aligned with [PLAY_STORE.md](PLAY_STORE.md) and [PRIVACY_POLICY.md](PRIVACY_POLICY.md).
- **Release Testing:** Always smoke-test `app-staging.apk` (minified with R8, `com.fitdecoded.india.staging`) and verify signed `:app:bundleRelease` before publishing to Production.
