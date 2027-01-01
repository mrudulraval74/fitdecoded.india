# Architecture

App version 1.12.0 (code 76) · checked in the code on 1 January 2027

Package root: `com.fitdecoded.india`. This is a single-module app; the layers are kept apart by package.

```
ui/            Compose screens, components (incl. anatomical MuscleHeatmap), i18n, navigation, theme
domain/        Pure Kotlin logic (AdaptiveCoach, ReadinessEngine, Micronutrients, MealTextParser, CycleTracker, Biomarkers, Breathwork, Units)
data/db/       Room entities (44 entities, v8), DAOs, AppDatabase (+ non-destructive migrations 1 to 8)
data/repo/     FitRepository — validation, transactions, business rules
data/prefs/    DataStore settings (cycling, units, theme, AI toggles), Keystore-backed SecureStore
data/seed/     Idempotent seed data (foods + micro backfill, exercises, recipe library, reminders)
ai/            LLM clients (Gemini through the server; the Ollama client is in the code but has no page), AiService (+ coach actions), CoachEngine, BarcodeService, LabelParser
health/        Health Connect sync (watch vitals, workouts, sleep, nutrition, BP & blood glucose)
backup/        BackupManager (ZIP + encrypted cloud sync), Exporter (PDF/CSV), WorkoutImporter (Strong/Hevy), ShareCardExporter (PNG)
notify/        Reminder channels, live ongoing rest-timer notification (+15s/Skip) + WorkManager workers
widget/        Android AppWidgetProvider (FitDecoded Today +250ml quick action)
auth/          Supabase sign-in, encrypted cloud sync, row-by-row merge
billing/       Google Play Billing, plans and the free / Pro split
owner/         Install ID, server settings, AI proxy client, gym code, notices
util/          Dates, ImageStore (private files, EXIF stripping)
```

## Dependency injection

`AppContainer` uses manual DI. `FitDecodedApp` creates it once, and any code with a `Context` can reach it via `context.container`. The app is small enough that Hilt or Koin would cost more than they give.

## Data flow

```
Screen ──collectAsState──▶ DAO Flow  (reads: reactive, straight from Room)
Screen ──Actions.run{}──▶ FitRepository ──withTransaction──▶ DAOs   (writes)
                 └── errors → friendlyMessage() → Snackbar
```

- **Reads** use Room `Flow`s directly, so every screen updates as soon as the data changes.
- **Writes** always go through `FitRepository`:
  - It validates input and throws `ValidationException` with a message a user can read.
  - It wraps multi-table changes in a transaction: onboarding, finishing a session with its PR recompute, recipes, and plans.
  - `Actions.run` runs the write off the main thread and turns any exception into a snackbar message. One bad input cannot crash the app.

## Database

- 44 entities at **schema version 8**, exported to `app/schemas/` (`1.json`–`8.json`, `exportSchema = true`).
- `AppDatabase.MIGRATIONS` holds `MIGRATION_1_2` to `MIGRATION_7_8`. **There is no `fallbackToDestructiveMigration`.** A missing migration makes the app fail loudly instead of quietly wiping user data.
- v4 additions: 7 micronutrient columns on `food_items`/`meal_items`, `SavedMeal`/`SavedMealItem`/`GroceryItem`, `trainingDayBonusKcal` on `nutrition_targets`, `supersetGroup` on `workout_exercises`, `setType`/`rpe` on `workout_sets`, plus `coach_messages`, `biomarkers`, and `cycle_logs`.
- Nutrition is saved as a snapshot on each `MealItem`. Editing a food later does not change meals already logged.
- Time is stored as `epochDay` (local date) and epoch-millisecond timestamps.

## Key domain rules

| Rule | Where |
|---|---|
| BMR (Mifflin-St Jeor), TDEE, BMI with Asian cut-offs, goal-based targets, calorie floors | `domain/BodyCalculator` |
| Volume = Σ weight × reps, excluding warm-up, bodyweight and cardio sets; Epley e1RM (≤12 reps); PRs | `domain/TrainingMath` |
| Double progression: suggestions only, never applied automatically | `TrainingMath.progression` |
| Next-workout recommendation from readiness, muscle recovery, plan order and equipment, with a written explanation | `domain/WorkoutRecommender` |
| No double-counted steps: if Health Connect has steps for a day, that figure wins | `HealthConnectSync.effectiveSteps` |
| Cloud sync never makes the user pick a copy: phone and cloud data are three-way merged row by row against the last synced copy | `auth/SyncMerge`, `auth/CloudSync` |

## Workout session durability

The `WorkoutSession` row is stored with these fields:
- `status`: in_progress, paused or completed
- `accumulatedActiveMs`
- `lastResumedAt`

Every set is written to the database the moment it changes. If the app is killed, it finds the open session when it starts again. The timer is recalculated from the stored values rather than kept in memory.

## AI

`AiService.availability()` returns one of:
- `Offline`: no provider has been chosen.
- `NeedsConsent`: Gemini was chosen but consent has not been given.
- `NeedsKey`: development builds without the server only; the release build uses the server's key.
- `Ready`.

How each part behaves:
- **Coach chat** always builds an offline draft first with `CoachEngine`, using rules plus the user's own facts. The LLM is used only to improve that draft. The model gets a fact sheet, never the raw database.
- **Food photos** produce estimates that the user must review and can edit before anything is saved.
- **Scale photos** are read with ML Kit on the device. An LLM fallback is used only if the user has set one up.

## Backup format

```
backup.zip  (optionally wrapped: "FDENC1" | salt16 | iv12 | AES-256-GCM)
├── manifest.json   app version, schema version, created, DB sha256, image count
├── fitdecoded.db   WAL-checkpointed copy
└── images/…        progress & food photos
```

How restore works:
1. Decrypt the file if it is encrypted.
2. Check the database's SHA-256 checksum and the image count.
3. Reject backups made with a newer schema.
4. Show the record counts and ask the user to confirm.
5. Write a safety backup of the current data.
6. Swap in the restored database and images, then rewrite the image paths.
