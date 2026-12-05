# FitDecoded vs. leading fitness apps: gap analysis (December 2026)

This compares FitDecoded with the apps people most often switch from:
- **Workout:** Hevy, Strong
- **Nutrition:** MyFitnessPal, HealthifyMe, MacroFactor
- **Health:** Samsung Health / Google Fit

**Status key:** ✅ built and tested · 🆕 added in this round · ⏳ planned · ➖ deliberately out of scope

## Workout tracking (Hevy / Strong)

| Feature | Market | FitDecoded |
|---|---|---|
| Exercise library + custom exercises | All | ✅ about 65 exercises across 13 muscle groups, plus your own |
| Routines / plans | All | ✅ 5 templates plus custom plans |
| Live logging; survives app restarts | All | ✅ |
| "Previous" weights shown per set | Hevy, Strong | ✅ |
| Rest timer | All | ✅ in-app. 🆕 also alerts when the screen is off or the app is in the background |
| Warm-up sets (excluded from volume and PRs) | Hevy, Strong | 🆕 tap the set number to toggle (the data field existed before but had no button) |
| Plate calculator | Hevy (free), Strong (paid) | 🆕 per-side plates for 20/15/10 kg bars and no bar |
| PRs and estimated 1RM chart | All | ✅ |
| Progressive-overload hints | Fitbod, Hevy (paid) | ✅ |
| Weekly sets per muscle (10–20 set growth range) | Hevy (heatmap), Fitbod | 🆕 "This week" card on TRAIN |
| Supersets / drop sets | Hevy, Strong | ⏳ needs a new set-type field (next database version) |
| Exercise videos / animations | Hevy, Fitbod | ⏳ needs licensed media; text instructions only for now |
| Wear OS app | Hevy | ➖ watch data comes in through Health Connect instead |

## Nutrition (MyFitnessPal / HealthifyMe / MacroFactor)

| Feature | Market | FitDecoded |
|---|---|---|
| Food database | MFP millions, HealthifyMe 100k+ | 🆕 262 curated foods (was 80): Indian breakfasts, breads, rice dishes, dals and curries, Gujarati and South Indian food, street food, sweets, drinks, fast food. Each has a household serving size (katori, piece, glass) and a source label. Barcode lookup covers packaged foods. |
| Barcode scan | MFP (paid), HealthifyMe | ✅ free (Open Food Facts) |
| AI photo logging | HealthifyMe, MacroFactor, MFP | ✅ optional (Gemini or Ollama), editable before saving |
| Recent, favourites, recipes | All | ✅ |
| **Quick add** calories and macros | MFP, MacroFactor | 🆕 |
| **Copy a meal from the previous day** | MFP, HealthifyMe | 🆕 |
| Calorie, macro and fibre targets | All | ✅ |
| **Adaptive maintenance (real TDEE)** | MacroFactor (headline feature) | 🆕 calculated from 4 weeks of intake and weight trend |
| **Meal plan** | HealthifyMe (paid coach) | 🆕 one-day Indian plan sized to your calories, filtered by diet (veg, vegan, egg, non-veg), one-tap logging, shuffle |
| **Intermittent fasting** | HealthifyMe, Fastic, Zero | 🆕 12/14/16/18/20 h plans, live ring and stage, alert when the fast completes, streak, history chart |
| Water tracking | All | ✅ |
| Micronutrients (vitamins, minerals) | Cronometer, MFP (paid) | ⏳ the food data doesn't include them yet |

## Body and progress

| Feature | Market | FitDecoded |
|---|---|---|
| Weight log + chart | All | ✅ |
| **Trend weight** (smoothed) | Happy Scale, Libra, MacroFactor | 🆕 |
| **Goal date prediction** | Happy Scale, MacroFactor | 🆕 |
| Measurements | All | ✅ |
| **Body-fat estimate from waist** | Navy-formula calculators | 🆕 RFM formula plus waist-to-height ratio |
| Progress photos and comparison | All | ✅ with a detail page and optional AI analysis |
| PDF / CSV export | Strong, Cronometer | ✅ |

## Health and lifestyle

| Feature | Market | FitDecoded |
|---|---|---|
| Watch sync (steps, HR, HRV, SpO₂, sleep) | Samsung Health, Google Fit | ✅ two-way Health Connect sync |
| **Daily step goal** | All | 🆕 ring, 7-day chart and goal chips |
| Sleep, recovery, supplements, habits and challenges | Partial in most | ✅ |
| Reminders | All | ✅ |
| AI coach chat | HealthifyMe (Ria) | ✅ optional |

## Platform

| Feature | Market | FitDecoded |
|---|---|---|
| Account + sync | All | ✅ optional, end-to-end encrypted |
| Works offline, no ads | Rare | ✅ |
| Dark / light mode | All | 🆕 System, Light or Dark (Settings), plus a quick sun/moon switch on Profile |
| Obvious sign in / sign out | All | 🆕 account card at the top of Profile |
| Home-screen widget | MFP, Hevy | ⏳ |
| Hindi / Gujarati UI | HealthifyMe | ⏳ |
| Social feed / friends | Hevy, Strava | ➖ out of scope for a private-first app |

## What's next (suggested order)

1. Supersets and drop sets (needs a database v4 field).
2. Home-screen widget showing calories left, steps and fasting time.
3. Hindi UI strings.
4. Micronutrients for the top 100 foods.
5. Exercise animations, once a licensed source is chosen.
