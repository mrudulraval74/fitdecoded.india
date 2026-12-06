# Feature Implementation Report

Status key:
- ✅ implemented and compiled
- 🧪 core logic unit-tested
- ⚠️ partial, or depends on outside setup

| # | Module | Status | Notes |
|---|---|---|---|
| 1 | Branding | ✅ | The splash, onboarding footer, About pages, Privacy page and PDF footer all show "Developed by VERIQON TECHNOLOGIES", with a link. The Instagram and Facebook links are on About and on Profile. Theme: #101719, #172222, #1B2929, lime accent. |
| 2 | Navigation | ✅ | Five tabs (HOME, TRAIN, FUEL, PROGRESS, PROFILE), each with its own nested screens. |
| 3 | Onboarding and profile | ✅ 🧪 | Five steps. Height is entered once; after that it is only editable in Edit Profile. You can pick several goals; combinations resolve to one calorie plan, which the app explains (for example, fat loss with muscle gain means body recomposition). Targets are calculated or set by you. Goal history is kept. |
| 4 | Dashboard | ✅ 🧪 | Real data only. Unified Readiness & Training Strain score (`ReadinessEngine` 0–100%), effective calorie target (with cycling + active burn credit), macro rings, step goal, next workout, and resume card. |
| 5 | Weight | ✅ 🧪 | Manual entry or on-device scale OCR with duplicate check; EWMA smoothed trend, goal ETA, and full Metric (`kg/cm`) / Imperial (`lb/in`) unit support. |
| 6 | Food logging | ✅ 🧪 | Database with curated micronutrient backfill (`Sodium`, `Sugars`, `Sat. fat`, `Calcium`, `Iron`, `B12`, `Vit D`), live CameraX barcode scanner, on-device FSSAI/international Nutrition Label OCR, offline Natural-Language & voice meal parser (`MealTextParser`), saved meal combos, copy any date / full day, 7-day meal planner with allergy/avoided-food filtering & grocery list, MacroFactor-style weekly adaptive macro check-in, calorie cycling, and active calorie credit. |
| 7 | Workouts | ✅ 🧪 | Filterable library (muscle, equipment, difficulty, curated picks), plans with 4/6/8-week mesocycle & deloads, Strong/Hevy CSV importer, supersets (`SS #n`), set types (`Normal`/`W`/`D`/`F`), per-set RPE & RPE-adjusted e1RM, mid-session exercise swaps, interactive front/back anatomical `MuscleHeatmap`, ongoing rest-timer notification (`+15s` / `Skip`), live PR badges, and branded PNG Share Card export. |
| 8 | AI workout coach | ✅ | Rule-based + optional alternative swap directly in the coach preview without spamming DB recommendation rows until acted upon. |
| 9 | Measurements and photos | ✅ | Optional fields in cm or inches; RFM body-fat & waist-to-height estimates; private EXIF-stripped photos & comparisons. |
| 10 | Water, sleep, recovery | ✅ 🧪 | Quick-add water (plus Home-Screen Widget `+250 ml` button), sleep logs, recovery check-ins, and unified Readiness / ACWR engine. |
| 11 | Supplements & Wellbeing | ✅ 🧪 | Supplement stock/intake, guided Breathwork & mobility timer with haptics, Vitals & Blood Labs (`BiomarkerEntry` for 13 clinical tests), and opt-in Menstrual Cycle & phase tracker (`CycleTracker`). |
| 12 | Activity / Health Connect | ⚠️ 🧪 | Reads steps, distance, active kcal, workouts, HR, resting HR, HRV, SpO₂, sleep, weight, Blood Pressure, and Blood Glucose; writes weight, workouts, water, and meals back (hardware required to test live sync). |
| 13 | Challenges and habits | ✅ | Automatic daily habit ticks + 30/60/100-day challenges with grid visualization. |
| 14 | AI assistant & Coach Chat | ⚠️ 🧪 | Persistent multi-turn chat (`coach_messages`) with voice input, Care/First-Aid triage (`CareGuide`), and structured one-tap Confirm quick-log actions (`AiService.CoachAction`). Gemini/Ollama optional; offline engine always works. |
| 15 | Reports & Widget | ✅ | PDF & CSV export, PNG Workout Share Card, and Android Home-Screen Widget (`FitDecodedWidgetProvider`). |
| 16 | Backup and restore | ✅ 🧪 | Encrypted ZIP backups with SHA-256 verification and safety backups. |
| 17 | Reminders & Live Timers | ✅ | 8 scheduled reminders plus ongoing chronometer rest-timer notification with `+15s` / `Skip` actions. |
| 18 | Settings & Units | ✅ 🧪 | Dark/Light/System theme, Metric/Imperial toggle, English/Hindi/Gujarati translation, calorie cycling & active burn credit controls, biometric lock. |
| 19 | Privacy and security | ✅ 🧪 | No ads/analytics, `allowBackup=false`, Keystore-encrypted keys, consent before cloud AI or Open Food Facts lookup, non-destructive DB migrations v1→v4. |
| 20 | Sign-in & Cloud Sync | ✅ | Supabase auth required when configured (`MainActivity`), with Google Credential Manager sign-in and PBKDF2/AES-256-GCM encrypted backup sync. |

## External services

| Service | Used for | When contacted |
|---|---|---|
| Google Gemini | Food photos, coach answers, OCR fallback | Only when you've chosen Gemini, given consent and stored a key |
| Ollama (your own server) | Same as above, kept private | Only when it's set up, and only on a LAN or over HTTPS |
| Open Food Facts | Barcode lookup | Only after you agree to barcode lookups |
| Health Connect | Steps and exercise | Only after you turn it on and grant permission |
| Supabase | Auth (required when configured) & end-to-end encrypted backup sync across devices | When signing in or syncing encrypted backup blobs |
