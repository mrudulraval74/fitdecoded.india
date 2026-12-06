# Test Report

Run on 2026-12-06 with JDK 21 (`C:\Program Files\Java\jdk-21.0.13.0.3`), Gradle 8.13, AGP 8.10.1, using `./gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleStaging :app:bundleRelease --no-daemon`.

## Results (`1.4.0`, `versionCode 5`)

| Suite | Tests | Skipped | Failures | Errors |
|---|---|---|---|---|
| `BodyCalculatorTest` | 12 | 0 | 0 | 0 |
| `CoachFeaturesTest` | 6 | 0 | 0 | 0 |
| `ExerciseLibraryTest` | 5 | 0 | 0 | 0 |
| `GoalMixTest` | 8 | 0 | 0 | 0 |
| `GymQuotesTest` | 3 | 0 | 0 | 0 |
| `MarketGapV4Test` | 15 | 0 | 0 | 0 |
| `NewFeaturesTest` | 14 | 0 | 0 | 0 |
| `ParsersAndSafetyTest` | 12 | 0 | 0 | 0 |
| `PlanBuilderTest` | 9 | 0 | 0 | 0 |
| `RecipeAiTest` | 4 | 0 | 0 | 0 |
| `RecipeLibraryTest` | 5 | 0 | 0 | 0 |
| `TrainingMathTest` | 15 | 0 | 0 | 0 |
| **Total** | **108** | **0** | **0** | **0** |

## Build & Signing Verification

- `:app:assembleDebug`: **PASSED** (`app/build/outputs/apk/debug/app-debug.apk`, `148.07 MB`).
- `:app:assembleStaging` (R8 minification, resource shrinking, `lintVitalStaging`): **PASSED** (`app/build/outputs/apk/staging/app-staging.apk`, `126.09 MB`).
- `:app:bundleRelease` (R8 minification, `lintVitalRelease`, upload-key signed): **PASSED** (`app/build/outputs/bundle/release/app-release.aab`, `63.59 MB`), `jarsigner -verify` confirmed `jar verified`.
- Room schemas exported to `app/schemas/com.fitdecoded.india.data.db.AppDatabase/` (`1.json` through `4.json`).

## Not verified automatically (requires interactive phone testing)

- Multi-screen UI flows on CameraX barcode scanning, ML Kit OCR/translation downloads, Android `SpeechRecognizer`, home-screen widget pinning, live Health Connect sync (including Blood Pressure & Blood Glucose), biometric lock, and live Gemini/Supabase network calls.
