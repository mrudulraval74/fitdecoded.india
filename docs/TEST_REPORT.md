# Test Report

Run on 2026-12-05 with JDK 21, Gradle 8.13, AGP 8.10.1, using `./gradlew :app:testDebugUnitTest`.

## Results

| Suite | Tests | Passed | Failed |
|---|---|---|---|
| BodyCalculatorTest | 12 | 12 | 0 |
| TrainingMathTest | 15 | 15 | 0 |
| ParsersAndSafetyTest | 12 | 12 | 0 |
| GoalMixTest | 8 | 8 | 0 |
| **Total** | **47** | **47** | **0** |

## What is covered

- **Body maths:**
  - BMR for men and women
  - TDEE activity factors
  - BMI and the Asian cut-off categories
  - Calorie targets for each goal, and the calorie floors
  - Protein, fat and fibre, and the clamped water target
  - Input validation edge cases
- **Training maths:**
  - Volume, excluding warm-up, bodyweight and cardio sets
  - Epley e1RM, and its limits
  - Choosing the PR (max weight, reps, e1RM, volume) and the session it came from
  - Double progression: upper- and lower-body increments, holding the weight, adding reps, no history
- **Nutrition maths:** portion scaling, recipe totals and per-serving values, rejecting zero servings, macro split.
- **Multiple goals:** how combinations resolve to one calorie plan (including contradictory picks), reading the older one-goal format, and the strength-plus-size rep range.
- **Parsers and safety:**
  - Scale OCR: picking the reading, fixing O/0 and l/1 confusions, rejecting implausible values.
  - AI food JSON: Markdown fences, clamping, items without a name, garbage input.
  - Backup encryption: round-trip, wrong password, tampering detected through the GCM tag.
  - Ollama URL privacy guard.
  - Health Connect step de-duplication.

## Bug found by testing

`parseFoods` failed whenever the model wrapped its JSON in ```` ```json ```` fences. The chained `substringAfter` threw away the body. The parsing now cuts from the first `{` to the last `}`, and the case is covered by `foodJsonAcceptsMarkdownFences`.

## Build verification

- `:app:assembleDebug`: **successful**. The output is `app/build/outputs/apk/debug/app-debug.apk`.
- `:app:assembleRelease` (R8 minify and resource shrinking): **successful**. The output is `app/build/outputs/apk/release/app-release-unsigned.apk` (67 MB). It is unsigned because there is no keystore.properties yet, and it has not been tried on a device.
- The Room schema is exported to `app/schemas/com.fitdecoded.india.data.db.AppDatabase/1.json`.

## Not yet tested (stated plainly)

- **Running on a device or emulator.** This has not been done in this environment, so no screen has been exercised by hand.
- **Instrumented tests.** There are none for the DAOs, migrations or Compose UI. They need an emulator, or Robolectric (a large download).
- **Health Connect, the camera, ML Kit OCR and barcode scanning, biometrics, and WorkManager reminders.** These need real hardware or Play services.
- **Live Gemini and Ollama calls.** Only the parsing of their responses is unit-tested.

See [KNOWN_LIMITATIONS.md](KNOWN_LIMITATIONS.md) for the checklist to run by hand.
