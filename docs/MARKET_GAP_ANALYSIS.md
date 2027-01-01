# FitDecoded vs. leading fitness apps: market parity & gap analysis

App version 1.12.0 (code 76) · checked in the code on 1 January 2027. Rows marked 🔒 are built but hidden at launch.

This tracks FitDecoded against market leaders across four categories:
- **Workout:** Hevy, Strong, Fitbod
- **Nutrition:** MyFitnessPal, HealthifyMe, MacroFactor, Cronometer
- **Readiness & Wellness:** Whoop, Apple Health / Samsung Health
- **Platform:** Android home widgets, multi-language, Metric/Imperial units

**Status key:** ✅ implemented · ⏳ future / out-of-local-scope · ➖ deliberately out of scope

## Workout tracking (Hevy / Strong / Fitbod)

| Feature | Market | FitDecoded 1.12 |
|---|---|---|
| Exercise library + custom exercises | All | ✅ 260+ seeded + custom exercises, filtered by muscle, equipment, difficulty & curated picks |
| Routines, mesocycles & deloads | All | ✅ Templates, custom plans, AI Plan Builder with 4/6/8-week mesocycle & deload weeks |
| Live logging; crash-safe persistence | All | ✅ Set-by-set Room persistence |
| Supersets & set types (`W`/`D`/`F`) | Hevy, Strong | ✅ Visual `SS #n` superset pairing + cycling Working / Warm-up / Drop / Failure |
| Per-set RPE + RPE-adjusted e1RM | Hevy, Strong | ✅ Per-set RPE 6.5–10 picker & live PR detection |
| Mid-session exercise swap | Hevy, Fitbod | ✅ Swap any exercise mid-session from library + Coach preview swap |
| Interactive anatomical Muscle Heatmap | Hevy, Fitbod | ✅ Interactive Front/Back body map with muscle tap breakdown |
| Ongoing lockscreen rest timer | Hevy, Strong | ✅ Live ongoing chronometer notification with `+15s` / `Skip` actions |
| Strong / Hevy CSV importer | Hevy, Strong | ✅ Imports both Strong & Hevy CSV formats with PR recalculation |
| Branded PNG Workout Share Card | Hevy, Strava | ✅ Poppins-styled `4:5` Card, `9:16` Story, transparent Sticker, PR & Before/After PNG cards |
| Plate calculator | Hevy, Strong | ✅ Built-in per-side plate breakdown |
| Exercise videos / animations | Hevy, Fitbod | ✅ On-demand YouTube form tutorial launch per exercise |

## Nutrition (MyFitnessPal / HealthifyMe / MacroFactor / Cronometer)

| Feature | Market | FitDecoded 1.12 |
|---|---|---|
| Indian & global food DB + micronutrients | HealthifyMe, Cronometer | ✅ Indian staples with household measures (`katori`, `roti`, `glass`) + 7 micronutrients (`Na`, `Sugar`, `Sat. Fat`, `Ca`, `Fe`, `B12`, `Vit D`) |
| Live CameraX Barcode Scanner | MFP, HealthifyMe | ✅ Live CameraX viewfinder + photo fallback + Open Food Facts opt-in |
| On-device Nutrition Label OCR | Cronometer, MFP | ✅ FSSAI/international label parser auto-fills macros + micros |
| Natural-language & voice meal logger | HealthifyMe, MacroFactor | ✅ Offline `MealTextParser` + Android voice recognition |
| Adaptive TDEE & Weekly Check-in | MacroFactor | ✅ 4-week observed TDEE + bounded weekly macro check-in card |
| Calorie cycling & active burn credit | MacroFactor, MFP | ✅ Training-day kcal bonus + 0/50/100% Health Connect active burn credit |
| 7-day Meal Plan + Allergies | HealthifyMe | ✅ Allergy/intolerance/avoided-food filtering, weekly plan made with AI |
| Saved Meal Combos & Copy any Date/Day | MFP, LoseIt | ✅ Reusable combos + copy yesterday / any date / full day |

## Readiness, Coach, Clinical Vitals & Wellness

| Feature | Market | FitDecoded 1.12 |
|---|---|---|
| Unified Readiness & Training Strain (0–100%) | Whoop, Oura | 🔒 Sleep + HRV/RHR baseline + recovery check-in + Acute:Chronic workload ratio |
| Persistent Multi-turn AI Coach + Actions | HealthifyMe | ✅ Room-persisted chat, voice input, triage & 1-tap Confirm log actions |
| Guided Breathwork & Mobility timer | Whoop, Fitbit | 🔒 Box, Physiological Sigh, 4-7-8, Coherent, 5-min stretch with haptics |
| Vitals & Lab Biomarkers + HC BP/Glucose | Apple Health, InsideTracker | ✅ 13 lab/vital types + two-way Health Connect BP & blood glucose sync |
| Opt-in Menstrual Cycle & Phase tips | Apple Health, Garmin | 🔒 Privacy-first local cycle tracker + training/nutrition phase tips |
| Home-Screen Widget | MFP, Hevy | ✅ FitDecoded Today widget with `+250 ml` quick water action |
| Units & Languages | Global | ✅ Metric (`kg/cm/ml`) / Imperial (`lb/in/fl oz`) + English and seven Indian languages, translated on the phone |
| Grocery list from the meal plan | HealthifyMe | ⏳ Made and stored, but no page shows or exports it yet |
| Social feed / ads | Strava / free apps | ➖ Deliberately excluded (private, local-first, zero ads or tracking) |
