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
| 4 | Dashboard | ✅ | Only real data. Every card has an empty state, with no sample numbers. A workout in progress shows a Resume card. |
| 5 | Weight | ✅ 🧪 | Manual entry, or a scale photo read on the device that you confirm before it saves. Warns about likely duplicates within 2 minutes. Shows history and a chart. |
| 6 | Food logging | ✅ 🧪 | Database search with diet filters, portion entry, custom foods, recipes, favourites and recent foods. AI photo estimates can be edited before saving, and are marked as estimates. Barcode lookup needs your consent first. Insights are included. |
| 7 | Workouts | ✅ 🧪 | Library (~65 exercises, with instructions and safety notes), custom exercises, 5 plan templates, plan editor. Sessions save every set straight away and can be resumed after the app is killed. Also history, PRs, and progression suggestions that are never applied automatically. |
| 8 | AI workout coach | ✅ | Rule-based recommendation with an explanation. You can accept, edit or reject it, and it is stored in `AiRecommendation`. |
| 9 | Measurements and photos | ✅ | Optional fields; private photos with EXIF removed; side-by-side comparison. |
| 10 | Water, sleep, recovery | ✅ | Quick-add water, sleep with quality, and recovery ratings that feed workout readiness. |
| 11 | Supplements | ✅ | Inventory, purchases, intake log, stock left. There is deliberately no dosing advice. |
| 12 | Activity / Health Connect | ⚠️ 🧪 | Steps and exercise can be entered by hand or imported. Steps are not double-counted. Needs Health Connect on the phone and your permission. |
| 13 | Challenges and habits | ✅ | Daily habits are filled in automatically from logged data, and challenges track progress. |
| 14 | AI assistant | ⚠️ | Works offline with CoachEngine, covering the 9 example questions. Gemini or Ollama improve the answers once set up. |
| 15 | Reports | ✅ | Pick a date range. Exports as PDF (with branding) or a ZIP of CSV files, shared through the share sheet. |
| 16 | Backup and restore | ✅ 🧪 | Optional encryption; the backup is checked, you confirm, and a safety backup is taken. It never overwrites data without asking. |
| 17 | Reminders | ✅ | 8 kinds, all off by default. They are skipped when they no longer apply, for example the water reminder once you've hit your goal. |
| 18 | Settings | ✅ | AI provider and key, consent, Ollama URL and model, Health Connect, biometric lock, wiping all data. |
| 19 | Privacy and security | ✅ 🧪 | No ads, no analytics, Android cloud backup off, Keystore-encrypted secrets, consent before anything is sent off the phone, HTTPS-only for cloud hosts. |
| 20 | Logo | ⚠️ | A vector FD monogram stands in for now. The app uses `res/drawable-nodpi/fitdecoded_logo.png` automatically once that file is added. |

## External services

| Service | Used for | When contacted |
|---|---|---|
| Google Gemini | Food photos, coach answers, OCR fallback | Only when you've chosen Gemini, given consent and stored a key |
| Ollama (your own server) | Same as above, kept private | Only when it's set up, and only on a LAN or over HTTPS |
| Open Food Facts | Barcode lookup | Only after you agree to barcode lookups |
| Health Connect | Steps and exercise | Only after you turn it on and grant permission |
| Supabase | **Not integrated.** The app works entirely on the device; a cloud backup is a possible future option. | Never |
