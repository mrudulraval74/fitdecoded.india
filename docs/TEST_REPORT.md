# Test Report

Run on 2026-12-06 with JDK 21 (`C:\Program Files\Java\jdk-21.0.13.0.3`), Gradle 8.13, AGP 8.10.1, using `./gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleStaging --no-daemon`.

## Results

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

## What `MarketGapV4Test` covers (v4 additions)

- **Adaptive macro check-in & calorie cycling:** Bounded ±250 kcal weekly adjustment from observed TDEE, 7-day cadence guard, training-day bonus, and Health Connect active burn credit (`AdaptiveCoach`).
- **Micronutrients:** Nullable missing values (never shown as `0`) and staple food backfill verification (`Micronutrients`).
- **Nutrition-Label OCR parser:** FSSAI/international labels including `kJ`-only to `kcal` conversion and `salt` to `sodium` conversion (`NutritionLabelParser`).
- **Natural-language meal parser:** Mixed Indian + gram/unit parsing (`MealTextParser`).
- **Meal planning & grocery aggregation:** Allergy/intolerance exclusion (`dairy`, `gluten`) and 7-day grocery list aggregation (`MealPlanner`).
- **Strength & CSV import:** RPE-adjusted Epley e1RM, `normal`/`warmup`/`dropset`/`failure` cycling (`TrainingMath`), Strong and Hevy CSV workout imports (`WorkoutImporter.parseCsv`).
- **Readiness, Cycle, Biomarkers & Units:** Sleep/HRV/resting HR/ACWR readiness scoring (`ReadinessEngine`), cycle period detection & phase estimation (`CycleTracker`), Blood Pressure staging (`Biomarkers`), and Metric/Imperial round-trip conversions (`Units`).

## Bug caught during verification

`MarketGapV4Test > parsesPerServingLabelWithKjOnlyAndSaltGrams` caught a regex backtracking bug in `LabelParser.kt`: `"Energy 627 kJ"` matched `62` kcal via `(?:energy|calories)[^\d\n]{0,16}(\d{1,4}(?:\.\d{1,2})?)(?!\s*kj)`. Adding a `\b` boundary after the numeric capture prevented partial-digit backtracking so `kJ`-only labels convert accurately (`627 kJ / 4.184 ≈ 150 kcal`).

## Build verification

- `:app:assembleDebug`: **PASSED** (`app/build/outputs/apk/debug/app-debug.apk`, 148.29 MB).
- `:app:assembleStaging` (R8 minification + resource shrinking + `lintVitalStaging`): **PASSED** (`app/build/outputs/apk/staging/app-staging.apk`, 125.76 MB).
- Room schemas exported to `app/schemas/com.fitdecoded.india.data.db.AppDatabase/` (`1.json` through `4.json`).

## Not verified in this environment (needs device/hardware)

- Live device or emulator UI walkthrough, Room on-device `3 -> 4` SQLite execution, CameraX live viewfinder, ML Kit camera/label capture, Android SpeechRecognizer, biometric prompt, home-screen AppWidget pinning, live Health Connect sync, and cloud Gemini/Supabase calls.
