# Where each kind of data is kept and sent (FIT-123)

App version 1.11.19 plus the FIT-123 changes · checked in the code on 1 January 2027

## 1. Every table and its copies

Cloud sync, the backup file and the Drive backup all copy the **whole database file and the photos folder**, so every table is in all three. This is tested with two simulated phones (`SyncTwoPhonesTest`), which compares the number of rows in every table.

| Table | Cloud sync | Backup file | Drive backup (off at launch) | CSV export |
|---|---|---|---|---|
| user_profile, fitness_goals, nutrition_targets | Yes | Yes | Yes | Yes, new: profile, goals, targets |
| weight_entries, body_measurements | Yes | Yes | Yes | Yes |
| progress_photos | Yes, with pictures | Yes, with pictures | Yes, with pictures | List only, new. Pictures are in the backup file |
| food_items | Yes | Yes | Yes | Own foods only, new. The built-in list isn't personal data |
| food_categories, muscle_groups | Yes | Yes | Yes | No: built-in lists |
| meals, meal_items | Yes | Yes | Yes | Yes |
| recipes, recipe_ingredients | Yes | Yes | Yes | Yes, new |
| saved_meals, saved_meal_items, grocery_items | Yes | Yes | Yes | Yes, new |
| exercises | Yes | Yes | Yes | Own exercises only, new |
| workout_plans, plan_days, plan_day_exercises | Yes | Yes | Yes | Yes, new: one file |
| workout_sessions, workout_exercises, workout_sets, personal_records | Yes | Yes | Yes | Yes |
| water_entries, sleep_entries, recovery_entries, activity_entries | Yes | Yes | Yes | Yes (water as a total for each day) |
| supplements, supplement_purchases | Yes | Yes | Yes | Yes, new |
| supplement_intake | Yes | Yes | Yes | Yes |
| challenges, habit_logs, reminders | Yes | Yes | Yes | Yes, new |
| health_metrics, fasting_sessions, biomarkers, cycle_logs | Yes | Yes | Yes | Yes |
| medical_profile, medications, medication_intake, item_schedules | Yes | Yes | Yes | Yes |
| coach_messages, ai_recommendations | Yes | Yes | Yes | Yes, new |

### Settings that are not in the database

| Setting | Before | Now |
|---|---|---|
| Running transformation program, weeks of each plan | In no copy: lost with the phone | In all three. Comes back on a restore; on a phone that joins sync it's added if that phone has no workout plans yet |
| AI meal plan, pinned tools, tips already seen | Drive backup only | In all three |
| Step goal, units, cycle tracking, training-day calories, activity calories | In no copy | In all three; used on a restore |
| App lock, theme, AI and other consents, Health Connect | In no copy | Still in no copy, on purpose: they belong to one phone, and a consent is asked again |

Known limit: while two phones stay in sync, a *change* of these settings on one phone isn't copied to the other. Only database changes are.

## 2. Everything the app sends

| To | What | When | In the policy |
|---|---|---|---|
| Supabase sign-in | Email, password or Google token | Sign-up, sign-in, reset | Section 2 |
| Supabase storage | One file, encrypted on the phone | Sync is on: about 5 s after a change, and a check every 30 s with the app open | Section 2 |
| Supabase `app-sync` hello | Install ID, hashed device ID, app and Android version, phone model, language, Pro status, account email if signed in, gym code | The app opens | Section 5b |
| Supabase `app-sync` consent, trial, purchase, gym code | Install ID and the event | The person does it | 5a, 5b, 5c |
| Supabase `app-sync` crash, problem report, AI report | The report the person agreed to send | The person taps Send | 3, 5a |
| Supabase `app-sync` usage counts | Feature, day, opens, one-tap logs | Only if switched on | 5b |
| Supabase `ai-proxy`, then Google Gemini | The photo or text, and the health summary for the coach, plans and recipes | After consent, on each tap | 3 |
| Google Search through Gemini | The food text and diet type | Tap on Search with AI | 3 |
| Open Food Facts | The barcode number | After consent, on a scan | 5 |
| GitHub | Request for an exercise picture | The exercise is opened | 5 |
| Google ML Kit | Language pack download; technical data about the tool, not photos or texts | Scanning or translating | 5, **was missing** |
| Google Play Billing | The purchase | Buying Pro | 5a |
| Google Drive | The encrypted backup | Only if Drive backup is switched on later | **To add** when it's switched on (FIT-168) |
| YouTube, in the browser | The exercise or recipe name | Tap on Watch | 5, **was missing** |
| Own Ollama server | The same as Gemini, to the person's own address | Not offered in the launch build's pages | Not needed |

## 3. Answers to the seven questions

1. **When can data still be lost?** A phone lost with no sync and no backup file; a forgotten sync passphrase or backup password (nobody can open the copy); the app removed without a backup. A failed restore is safe: the file is checked first and a copy of the current data is kept. The running program, the AI meal plan and the settings above were lost too; that is fixed here.
2. **Do people understand the three sync choices?** Not tested yet: five people are needed. **Combine both** happens by itself, so most people never see the question.
3. **What isn't in sync?** Only the settings listed above, and only changes made while two phones are already in sync.
4. **Does the policy match the code?** Four things didn't and are corrected: seven languages instead of two, the technical data of ML Kit, the YouTube links, and the Medical ID and medicines in the list of stored data.
5. **India's DPDP Act:** the rules were published on 14 November 2025. The duties of an app like this one start on 13 May 2027. The policy now has the rights, the way to complain, the answer within 90 days, the Data Protection Board and the promise to report an incident. Still to do by the owner: name who reads the privacy mailbox, and have a lawyer read the page. The app is for adults only and setup refuses an age under 18, so no consent of a parent is needed.
6. **Are the translations good enough?** Translation is made by a machine on the phone. Nobody who speaks the seven languages has read the medical texts. The first aid pages should be read before the launch in the languages that are advertised.
7. **Drive backup at launch?** Recommended: leave it off for the first release. Free users have the backup file and the reminder on Today; Drive needs its own login client, a consent page at Google, a policy section and a test with the version from Google Play. The owner decides in FIT-168.

## Sources

- [ML Kit: Android data disclosure](https://developers.google.com/ml-kit/android-data-disclosure), last changed by Google on 14 May 2025
- [DPDP Rules 2025, rule 14](https://dpdpa.com/dpdparules/rule14.html) and [government note on the rules](https://pib.gov.in/PressReleasePage.aspx?PRID=2190655)
