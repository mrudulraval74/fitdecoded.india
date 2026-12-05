# Known Limitations

## Verification gaps

- **The app has not been run on a device yet.** It compiles, and 39 unit tests pass, but no screen has been tried by hand. Use the checklist below before you release it.
- **There are no instrumented tests** for the DAOs, migrations or the Compose UI.
- **Release build.** It is minified with R8. The R8 keep rules were written by hand for kotlinx-serialization and OkHttp. Use the release APK only after it has passed the smoke test, because reflection problems only appear when the app runs.

## Functional limits

- **Food database.** It has about 80 items. The values are typical estimates from USDA FDC and common recipes, and each one carries a source label. This is not a full Indian food database.
- **Exercise media.** The library has text instructions and safety notes, but no images or videos.
- **AI meal photos** are rough estimates. The user always reviews them before anything is saved.
- **Scale OCR.** Seven-segment LCD displays often defeat ML Kit. When that happens the app falls back to AI (if set up), or to typing the weight in.
- **Health Connect** needs the Health Connect app (built in on Android 14+) and permissions. Only steps and exercise sessions are read.
- **Reminders** use WorkManager periodic jobs, which run at least every 15 minutes. Times are approximate and Android may batch them.
- **Supabase is not integrated.** The credentials provided were not used: the app is local-first, and no database password was given. A cloud backup would need an auth design (row-level security per user) and would only be added if you choose it.
- **Single user per device.** There is no multi-profile support.
- **The logo is a placeholder** until `fitdecoded_logo.png` is added. The launcher icon is a vector monogram.

## Security notes

- **The Gemini API key was shared in chat during development. Rotate it.**
- The key is built into debug and release APKs through `BuildConfig` when it is set in `local.properties`. That is convenient for personal builds. **For a public release, leave `gemini.api.key` empty** and have each user enter their own key in Settings, because any key inside an APK can be extracted.

## Manual smoke-test checklist

1. Fresh install → splash → onboarding (5 steps) → Home shows empty states.
2. Log weight by hand. Try entering the same weight twice and check the duplicate warning.
3. Fuel: add dal, roti and paneer; build a recipe; log it; check the Home totals.
4. Train: start a template plan, log sets, kill the app (swipe it away), reopen, and resume. The timer and sets should be kept. Finish and check the new PRs.
5. Coach: get a recommendation, then accept, edit and reject it.
6. Progress: add a measurement and a photo; compare; export the PDF and CSV.
7. Backup: create an encrypted backup → change some data → restore. Check that you're asked to confirm, that the data comes back, and that a wrong password is rejected.
8. Settings: biometric lock, then background the app and come back. It should lock again.
9. Turn on reminders and check that the notification permission prompt appears on Android 13 and later.
10. Health Connect: grant permissions and sync. Steps should not be counted twice alongside manual entries.
