# Test Report

Run on 2026-12-08 with JDK 21 (`C:\Program Files\Java\jdk-21.0.13.0.3`), Gradle 8.13, AGP 8.10.1, using `./gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleStaging :app:assembleRelease :app:bundleRelease --no-daemon` (`BUILD SUCCESSFUL` in `6m 8s`).

## Results (`1.4.0`, `versionCode 5`)

| Suite | Tests | Skipped | Failures | Errors |
|---|---|---|---|---|
| `AuditFixesTest` | 15 | 0 | 0 | 0 |
| `BodyCalculatorTest` | 12 | 0 | 0 | 0 |
| `CoachFeaturesTest` | 6 | 0 | 0 | 0 |
| `ExerciseLibraryTest` | 5 | 0 | 0 | 0 |
| `GoalMixTest` | 8 | 0 | 0 | 0 |
| `GymQuotesTest` | 3 | 0 | 0 | 0 |
| `MarketGapV4Test` | 16 | 0 | 0 | 0 |
| `NewFeaturesTest` | 14 | 0 | 0 | 0 |
| `ParsersAndSafetyTest` | 14 | 0 | 0 | 0 |
| `PlanBuilderTest` | 12 | 0 | 0 | 0 |
| `RecipeAiTest` | 4 | 0 | 0 | 0 |
| `RecipeLibraryTest` | 5 | 0 | 0 | 0 |
| `TrainingMathTest` | 17 | 0 | 0 | 0 |
| **Total** | **131** | **0** | **0** | **0** |

Total JVM execution time: `0.989s` (`100%` pass rate).

## Build & Signing Verification

- `:app:assembleDebug`: **PASSED** (`app/build/outputs/apk/debug/app-debug.apk`, `148.90 MB`).
- `:app:assembleStaging` (R8 minification, resource shrinking, `lintVitalStaging`): **PASSED** (`app/build/outputs/apk/staging/app-staging.apk`, `126.27 MB`).
- `:app:assembleRelease` (R8 minification, `lintVitalRelease`, upload-key signed): **PASSED** (`app/build/outputs/apk/release/app-release.apk`, copied as `fitdecoded.india.apk`, `126.27 MB`), `apksigner verify --print-certs` confirmed signed (`CN=FitDecoded, O=VERIQON TECHNOLOGIES, C=IN`, SHA-256 `492c5866a758ed6f6d73d23b0ee51af8b88f025d4cd4c6d4d548918259c27afe`).
- `:app:bundleRelease` (R8 minification, `lintVitalRelease`, upload-key signed): **PASSED** (`app/build/outputs/bundle/release/app-release.aab`, `64.11 MB`), `jarsigner -verify` confirmed `jar verified.`
- Room schemas exported to `app/schemas/com.fitdecoded.india.data.db.AppDatabase/` (`1.json` through `5.json`), preserved unchanged at schema `v5`.
- **On-device verification (Nothing Phone 2, `924ba8ad`):**
  - **2026-12-08 (Post-Overhaul Batches 1–5):** R8 Staging (`com.fitdecoded.india.staging`) and signed Release (`com.fitdecoded.india`, `fitdecoded.india.apk`) installed cleanly with zero `AndroidRuntime:E` crashes in `logcat`; visually verified `AuthScreen` (`Sign in` & `Create account` tabs in Dark & Light themes), `PrivacyPolicyActivity` (`ScreenScaffold` in Dark & Light themes), and Release launch `MainActivity`.
  - **2026-12-06 Baseline Validation:** Prior end-to-end signed-in checks (`H-01`–`S-01`) passed on `924ba8ad`; see [VALIDATION_PLAN.md](VALIDATION_PLAN.md).

## Not verified automatically (requires interactive phone testing)

- Interactive post-sign-in UI walkthroughs across the newly redesigned Batch 1–5 modules (Onboarding, Home, Fuel, Train/Session, Health, Progress, Profile, Settings) beyond `AuthScreen`, `PrivacyPolicyActivity`, and Release launch on `924ba8ad`.
- Live camera QR/barcode frame decoding, ML Kit scale OCR/translation downloads, Android `SpeechRecognizer`, home-screen widget pinning, biometric lock prompt, and remote Gemini/Supabase responses when network latency exceeds timeouts (fallback offline Coach validated end-to-end).
