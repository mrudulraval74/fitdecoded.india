# FitDecoded v1.4.0 — Comprehensive Manual Testing & Validation Plan

**Target Device:** Nothing Phone 2 (`AIN065`, ADB serial `924ba8ad`, Android, `1080x2412`)  
**Build Under Test:** `com.fitdecoded.india` (`1.4.0`, `versionCode = 5`) & R8-minified `com.fitdecoded.india.staging`  
**Testing Method:** Real manual UI execution via `uiautomator` + `adb input` inserting realistic daily Indian fitness, nutrition, hydration, sleep, recovery, vitals, supplement, measurement, and training data across every feature, followed by screenshot inspection (`m_*.png`) and `logcat` verification (`AndroidRuntime:E`, `SQLiteLog:E`).

---

## 1. Test Cases & Feature Matrix

### Module A: Home & Navigation (`HomeScreen`, `FeaturesScreen`)
| ID | Scenario | Action & Realistic Input | Verified Result | Status |
|---|---|---|---|---|
| `H-01` | Today Overview Dashboard | View `HOME > Today` after logging meals, water, workout, weight & sleep | Shows `1856 / 1978 kcal`, `63% Steady`, `1500 ml water`, `Protein 93 / 152 g`, `Steps: 1,128 / 8,000 (14%)`, and live Coach insights | **PASS** |
| `H-02` | Lifestyle & Trends Tabs | Switch to `Lifestyle` and `Trends` segments | Daily Challenge (`Core crusher`), `WATER`, `SLEEP (8.0 h · 4/5)`, `ACTIVITY (1,128)`, `RECOVERY (3/5)`, 2×2 Body KPIs (`76.1 kg`), `Today: Workout (8m, 9 sets, 3285 kg)`, Workouts/week & Weight trend charts render cleanly | **PASS** |
| `H-03` | Searchable All Features Hub | Open `All features`, search `"Supplements"`, `"Challenges"`, `"AI coach"` | Single-row category chips, uniform-height 2-col tiles, instant search filtering & direct navigation | **PASS** |

### Module B: Training, Exercises, Plans & Active Session (`TrainScreens`, `TrainScreens2`, `PlanBuilderScreen`, `SessionScreen`)
| ID | Scenario | Action & Realistic Input | Verified Result | Status |
|---|---|---|---|---|
| `T-01` | AI Plan Builder + Activate | Open `AI plan builder`, build & activate 6-day `"Body recomposition · 6 days"` | Validated 6-day PPL split (`Push A..Legs B`, 6 curated exercises each) saved as active plan with `Start` CTAs on `Train > Overview` | **PASS** |
| `T-02` | Custom Exercise CRUD | Create `"Cable Crossover Fly"` (`Chest · Cable`) using TopBar `Save`, verify in library & picker | Saved via `Actions` toast, appears first (`custom`) in Exercise Library (`984` exercises) and swaps/picks cleanly | **PASS** |
| `T-03` | Plan Add / Edit Exercise | Add `"Cable Crossover Fly"` into temp plan `"Test Custom Split"` Day 1, inspect, then delete temp plan | Picked exercise inserts into Day 1 (`3 × 8–12 · rest 90s`), temp plan deletes cleanly without disturbing active plan | **PASS** |
| `T-04` | Workout Add + Swap Exercise | Start `Empty workout` -> add `"Cable Chest Fly"` -> `Exercise options > Swap exercise` -> `"Barbell Bench Press"` | Replaces exercise slot in-place cleanly (count remains 1, no duplicate card bug) | **PASS** |
| `T-05` | Set Logging, Finish, History & PRs | Log Bench (`60×10, 65×8, 70×6`), Deadlift (`90×5`), Back Squat (`70×8, 80×6, 85×3`) -> `Save workout` | Live totals (`3285 kg`), History (`DECEMBER 2026 · 1 WORKOUT`), and PRs (`Bench 84.0 kg e1RM`, `Deadlift 105.0 kg e1RM`, `Squat 96.0 kg e1RM`) computed; fixed blank completed-set filtering in `finishSession` | **PASS** |
| `T-06` | Muscle Heatmap & Next Coach | Open `Train > Muscles` and `Next workout coach` | Anatomical Front/Back heatmap highlights `Quadriceps (4/20)`, `Chest (3/20)`, `Back (2/20)`; coach recommends curated compound lifts | **PASS** |

### Module C: Fuel, Recipes, Meal Plan & Fasting (`FuelScreen`, `AddFoodScreen`, `MealPlanScreen`, `RecipesInsights`, `SavedMealsGroceryScreens`, `FastingScreen`)
| ID | Scenario | Action & Realistic Input | Verified Result | Status |
|---|---|---|---|---|
| `F-01` | Add Food & Portion Log | Open `Fuel > + Breakfast`, verify default `All` list, queue `Tofu (firm) 150 g` + `Oats` + `Soy milk`, plus `Morning snack` & `Dinner` -> `Add to meal` | Vegan-filtered food search loads `All` immediately; daily dashboard hits `1856 / 1978 kcal`, `P 93 g`, `C 247 g`, `F 60 g`, `Fibre 47 g` | **PASS** |
| `F-02` | Quick Natural-Language Meal | Enter `"2 roti and 100 g rajma"` in quick meal bar, log to `Lunch` | Parsed both Indian dishes (`211 kcal` + `130 kcal = 341 kcal · P 13 g`) and logged to Lunch card | **PASS** |
| `F-03` | Save Combo & One-Tap Log | Tap `Save combo` on Breakfast (`"Vegan Power Breakfast"`) -> open `Combos` | Displayed saved combo (`610 kcal · P 47 g · 3 items`) with `+ Log today` action | **PASS** |
| `F-04` | 7-Day Meal Plan & Grocery Sync | Open `Meal plan` (Vegan), tap `"Add today's groceries to list"`, check off item, add `"Rolled oats"` (`250 g`) via FAB | Generated `26` grocery items, persisted manual item and checked state cleanly; made hint diet-aware (`"Tofu"` / `"Paneer"`) | **PASS** |
| `F-05` | Recipes, AI Creator & Insights | Open `"Vegan peanut butter oats"` (`532 kcal · P 23 g`), test `AI recipe creator` & `Nutrition insights` | Single-row macro KPIs (`Carbs 68 g | Fat 21 g | Fibre 14 g`) and `Nutrition insights` (`Avg 1856 kcal`, `94 g P`, `48 g fibre`) render cleanly; bounded `AiService.generateRecipe` timeout (`20 s`) | **PASS** |
| `F-06` | Intermittent Fasting Timer | Start `16:8` fast on `Fasting` | Live ring (`0:00:02 of 16h`, `15:59:57 to go`, `Digesting` stage, `"Fast started. We'll notify you at the end"`) renders cleanly | **PASS** |

### Module D: Wellness, Watch & Labs (`HealthScreen`, `LifestyleScreens`, `LifestyleScreens2`, `WellnessScreens`)
| ID | Scenario | Action & Realistic Input | Verified Result | Status |
|---|---|---|---|---|
| `W-01` | Hydration & 14-Day Chart | Log `+500 ml`, `+500 ml`, `+250 ml` water (+ `250 ml` via Coach) | Hydration reaches `1500 ml` on Home (`1250 ml` in Water card prior to Coach action); single-bar `BarChart` capped cleanly (`36.dp`) | **PASS** |
| `W-02` | Sleep Duration & Quality | Save sleep (`23:00`–`07:00`, quality `4/5`) | Computes `8.0 h`, persists to Sleep history & Trend BarChart, updates Home Lifestyle tile | **PASS** |
| `W-03` | Recovery Check-In | Select `"Chest"` sore muscle and save check-in | Saves cleanly and recalculates Home Readiness score (`25%` -> `63% STEADY`) | **PASS** |
| `W-04` | Activity & Steps | Log `Walking` `30 min`, `2.5 km`, verify Watch Health Connect steps | Manual activity saves alongside live Health Connect steps (`1,128` imported across 7-day chart) | **PASS** |
| `W-05` | Vitals & Blood Biomarkers | Log `Blood pressure 118/78 mmHg` and `HbA1c 5.3 %` | Scrollable biomarker chip strip keeps inputs visible above fold; dialog closes immediately via `Actions` fix; cards show `In typical range` | **PASS** |
| `W-06` | Supplements & Stock | Add `"Creatine Monohydrate"`, add `60 scoop` purchase, tap `Log intake` (`1 scoop`) | Remaining stock decrements `60 -> 59 scoop` and records `Recent intake` entry | **PASS** |
| `W-07` | Breathwork & Challenges | Run `Box breathing (4-4-4-4)`, mark Daily Challenge, start `30-day challenge` | Breathwork timer counts phases (`Round 1 / 6`), Daily & auto-tracked habits (`Workout`, `Nutrition`, `Sleep`) tick automatically, `Day 1/30` card active | **PASS** |

### Module E: Body, Progress, AI Coach & Settings (`WeightScreens`, `ProgressScreens`, `CoachChatScreen`, `CareScreens`, `SettingsScreens`, `ProfileScreens`)
| ID | Scenario | Action & Realistic Input | Verified Result | Status |
|---|---|---|---|---|
| `B-01` | Weight History & Trend | Log `76.1 kg` (`Morning fasted`) | Updates Progress Overview (`Start 76.4`, `Now 76.1`, `Change -0.3 kg`, `Trend 76.3 kg`, `BMI 24.8`) and Weight LineChart (`Target 80.0 kg`) | **PASS** |
| `B-02` | Body Measurements | Log `Chest 82.0`, `Waist 100.0`, `Abdomen 35.0` | Dialog closes immediately on save; entry persists in `Body measurements` History | **PASS** |
| `B-03` | Progress Reports & Export | Inspect `Overview`, `Body & Photos`, `Performance`, `Reports (This week)` | Displays consolidated Weight, Nutrition (`1856 kcal`, MacroDonut), and Training (`3285 kg`, `12 PRs`, muscle bars) with PDF/CSV buttons | **PASS** |
| `C-01` | AI Coach Quick Logs & Q&A | Ask `"How much protein did I consume today?"` and `"log 250 ml water"` -> tap `"Confirm · Log 250 ml water"` | Graceful 15 s timeout falls back cleanly to data-grounded offline coach (`93.7 g protein across 4 meal(s)`), and `"Confirm"` applies `Log 250 ml water` (`1250 -> 1500 ml` on Home) | **PASS** |
| `S-01` | Profile, Watch & Settings | Inspect `Profile`, `Watch & health`, `Settings` (`Language`, `Appearance`, `Units`, `AI configuration`) | Profile shows `mruddul · 25 yrs · 175 cm · Vegan` & signed-in status; Health Connect & Settings sections render cleanly without duplicates | **PASS** |

---

## 2. Bugs Found & Fixed During Manual Testing
1. **Save/Add 4-Second Dialog/Screen Freeze (`Actions.kt`):** `actions.run(success, onDone)` previously awaited `snackbar.showSnackbar(...)` before executing `onDone()`, keeping dialogs (`Add grocery item`, `Log biomarker`) and edit screens (`Custom exercise`) visibly open behind the toast for ~4 s. Fixed by invoking `onDone()` immediately after `container.block()` and launching snackbar display on an app-scoped `toastScope`.
2. **Blank Completed Sets & History Pluralization (`FitRepository.kt`, `TrainScreens2.kt`):** `finishSession` retained accidentally checked rows that had no weight, reps, duration, or distance, producing blank `"Set 1:"` lines on `SessionDetailScreen`. Added `hasRecordedSetData(WorkoutSet)` filtering and fixed `"1 workouts"` -> `"1 workout"` singularization.
3. **AI Recipe / Coach Network Hang (`AiService.kt`):** Bounded `generateRecipe` with a `20 s` deadline (breaking out immediately on transport timeout instead of stacking two long requests behind `"WORKING ON IT"`) and bounded `ask()` with a `15 s` timeout + offline engine fallback.
4. **Biomarker Dialog Visibility, Chart Bar Width & Grocery Hint (`WellnessScreens.kt`, `Charts.kt`, `SavedMealsGroceryScreens.kt`):** Changed biomarker type selector inside `Log biomarker` to horizontally scrollable chips so input fields stay visible above the fold; capped single-bar `BarChart` width at `36.dp`; made grocery item hint diet-aware (`"Tofu"` / `"Paneer"`) and added merged semantics on the `"Add item"` FAB.
5. **Post-Audit P0 & P1 Stabilization (`AddFoodScreen`, `FoodEditBarcode`, `ImagePick`, `Actions`, `CloudSync`, `MainActivity`, `HealthConnectSync`, `Units`, `ShareCardExporter`, `FitDecodedWidgetProvider`):** Fixed `AddFoodScreen` unparameterized `R.BARCODE` crash, `BarcodeScreen` gallery spinner lock, `ImagePicker` missing `CAMERA` permission check, `Actions.run` `onFinally` state cleanup, `CloudSync` `suppressDirty` `try/finally` + timestamp guard, optional skippable `AuthScreen`, `HealthConnect` meal timestamp/case mapping, Android 13+ notification permission prompts, rest-timer finish alert suppression, full Metric/Imperial conversion across all screens & widget, `4:5` / `9:16` Story / `Sticker` / PR / Comparison PNG share cards, interactive `LineChart` EWMA overlay + tap tooltips, Light/Dark adaptive widget with calories left / `Snap meal` / `Train`, and onboarding starter plan/challenge creation. Verified live on `924ba8ad` across Debug & R8-minified Staging builds.
6. **Daily-Use Speed & One-Tap Workflow Polish (`MainActivity`, `HomeScreen`, `AddFoodScreen`, `FuelScreen`, `TrainScreens`, `Alerts`, `SessionScreen`):** Eliminated mandatory 1.5 s cold splash delay for returning users, added 1-tap hydration chips + macro remaining summary + non-empty scheduled workout launch on Home, `+` quick-add basket action and gram preset chips in `AddFoodScreen`, full-row click-to-edit & 1-tap `Copy yesterday` on `FuelScreen`, `TODAY` badge on scheduled split days, and `-15s` trim + haptics in `RestBar`.
7. **Mandatory Login / Registration Gate (`MainActivity`, `AccountScreens`, `SettingsStore`, `AppNav`):** Removed `"Continue without account"` and `authSkipped` bypass so signed-out launches always require Sign in or Create account when accounts are configured; verified live on cleared `com.fitdecoded.india.staging` (`924ba8ad`) and via `AuditFixesTest.launchStageAlwaysRequiresLoginWhenAuthConfigured`.
8. **Medical Vault, Medications, Per-Item Schedules & 6-Tab Shorter UX (`AppDatabase` v5 `MIGRATION_4_5`, `MedReminders`, `MedicalScreens`, `HealthHubScreen`, `ProfileScreens`, `SettingsScreens`, `FuelScreen`, `AppNav`):** Added `MedicalProfile` (blood group, drug allergies, conditions, vaccinations, surgeries, doctor & ICE quick call), `Medication` & `MedicationIntake` stock/refill/adherence tracking, unified `ItemSchedule` multi-time medication & supplement reminders with `Mark taken` / `Snooze 15m` actions, dedicated `HEALTH` bottom menu tab (6 total menus: `HOME`, `TRAIN`, `FUEL`, `HEALTH`, `PROGRESS`, `PROFILE`), and segmented/compact layouts eliminating long scroll walls on `Profile`, `Settings`, `Home`, and `Fuel`. Verified visually on `924ba8ad` with clean `logcat`.
9. **7-Segment LED/LCD On-Device Scale Photo Reader (`ScaleReader`, `AiService`, `WeightScreens`):** Added pure-Kotlin `SevenSegmentScaleReader` (supporting bright glowing LED & dark LCD displays, hooked 4-segment `7` digits, decimal dot detection, center ROI crop), multi-pass dilated B&W preprocessing for ML Kit, 2-decimal `ScaleParser` with spaced-dot/lb/implied-decimal recovery, `fmtScaleWeight` UI preservation, and diagnostic AI fallback messages. Verified live on `924ba8ad` reading user's `76.55 kg` scale photo (`96%` confidence).
