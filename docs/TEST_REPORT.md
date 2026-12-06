# Test Report

Run on 2026-12-06 with JDK 21 (`C:\Program Files\Java\jdk-21.0.13.0.3`), Gradle 8.13, AGP 8.10.1, using `./gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleStaging :app:assembleRelease :app:bundleRelease --no-daemon`.

## Results (`1.4.0`, `versionCode 5`)

| Suite | Tests | Skipped | Failures | Errors |
|---|---|---|---|---|
| `AuditFixesTest` | 12 | 0 | 0 | 0 |
| `BodyCalculatorTest` | 12 | 0 | 0 | 0 |
| `CoachFeaturesTest` | 6 | 0 | 0 | 0 |
| `ExerciseLibraryTest` | 5 | 0 | 0 | 0 |
| `GoalMixTest` | 8 | 0 | 0 | 0 |
| `GymQuotesTest` | 3 | 0 | 0 | 0 |
| `MarketGapV4Test` | 15 | 0 | 0 | 0 |
| `NewFeaturesTest` | 14 | 0 | 0 | 0 |
| `ParsersAndSafetyTest` | 14 | 0 | 0 | 0 |
| `PlanBuilderTest` | 11 | 0 | 0 | 0 |
| `RecipeAiTest` | 4 | 0 | 0 | 0 |
| `RecipeLibraryTest` | 5 | 0 | 0 | 0 |
| `TrainingMathTest` | 16 | 0 | 0 | 0 |
| **Total** | **125** | **0** | **0** | **0** |

## Build & Signing Verification

- `:app:assembleDebug`: **PASSED** (`app/build/outputs/apk/debug/app-debug.apk`, `149.75 MB`).
- `:app:assembleStaging` (R8 minification, resource shrinking, `lintVitalStaging`): **PASSED** (`app/build/outputs/apk/staging/app-staging.apk`, `126.20 MB`).
- `:app:assembleRelease` (R8 minification, `lintVitalRelease`, upload-key signed): **PASSED** (`app/build/outputs/apk/release/app-release.apk`, copied as `fitdecoded.india.apk`, `126.18 MB`), `apksigner verify` confirmed signed (`CN=FitDecoded, O=VERIQON TECHNOLOGIES, C=IN`).
- `:app:bundleRelease` (R8 minification, `lintVitalRelease`, upload-key signed): **PASSED** (`app/build/outputs/bundle/release/app-release.aab`, `63.92 MB`), `jarsigner -verify` confirmed `jar verified.` (`RSA-4096`, `CN=FitDecoded, O=VERIQON TECHNOLOGIES, C=IN`).
- Room schemas exported to `app/schemas/com.fitdecoded.india.data.db.AppDatabase/` (`1.json` through `5.json`), with live `MIGRATION_4_5` verified on device `924ba8ad`.
- **End-to-end manual device validation (Nothing Phone 2, `924ba8ad`):** See [VALIDATION_PLAN.md](VALIDATION_PLAN.md) (`H-01`–`H-03`, `T-01`–`T-06`, `F-01`–`F-06`, `W-01`–`W-07`, `B-01`–`B-03`, `C-01`, `S-01`, post-audit verification of Barcode navigation, Share formats & PNG Share Sheet, Imperial unit switching, required Sign-in/Register launch gate on cleared Staging R8 build, Privacy Policy rendering, daily 1-tap workflows, Medical Profile/ICE, Medications & Per-Item Schedules, 6-tab `HEALTH` bottom navigation / segmented `PROFILE` & compact `FUEL` screens, live 7-segment LED scale photo detection `76.55 kg` at `96%` confidence, redesigned `TRAIN` Overview with single empty-plan auto-fill card, and inline 1-tap `Sync conflict` / `Keep this phone` / `Use cloud` resolution banner on `Home` all **PASS**). Both Debug and R8 Staging APKs installed and exercised with zero `AndroidRuntime:E` or `SecurityException` / `IllegalArgumentException` crashes in `logcat`.

## Not verified automatically (requires interactive phone testing)

- Live camera QR/barcode frame decoding, ML Kit scale OCR/translation downloads, Android `SpeechRecognizer`, home-screen widget pinning, biometric lock prompt, and remote Gemini/Supabase responses when network latency exceeds timeouts (fallback offline Coach validated end-to-end).
