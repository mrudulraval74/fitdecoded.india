# FitDecoded – UX simplification tracker

**Record of an earlier analysis.** It describes the version and date named below, not the app today. Kept for the reasons behind the changes.

Walkthrough of every tab and all 51 tools on a real phone (v1.10.13, free account), 23 Dec 2026.
Goal: a new user should find any daily action in **one tap** and never meet more than **two levels of tabs**.

Status: ☐ to do · ◐ in progress · ☑ done · ✋ needs owner decision

---

## Round 1 done (24 Dec 2026, not yet released)

- Headers: at most two icons; everything else (and "Report a problem") in a labelled ⋯ menu.
- Hero photos ~30% shorter (same images).
- Today: no duplicate Snap/search/barcode row, one extra "Up next" card, Discover only for new users, daily challenge moved to Challenges, backup reminder under the meals, no sync toast on pull-down.
- PRO badges in + Log, Food (barcode, photo, Combos, Meal plan), Train (Coach, Transformation), Progress (Measure, Reports); Pro lock names the screen.
- Food: the search box opens food search (mic inside for "describe your meal"); meal cards have + and one ⋯ menu.
- Train: one row (Coach · Yoga · HYROX); Exercises, history and records in ⋯.
- Supplements stay Pro; a dose taken anywhere adds it to the Supplements meal and the other way round.
- Bugs: streak 3649/3650, 883/884 kcal, weight "to go", start weight, number formats, sleep format, plural, FitDecoded spelling, Privacy summary, AI allowance hidden for free users.

Still open: A9 (Food chips into one "More"). A4 and A13 were done with FIT-369.

## Part A – Big simplifications (the "too complex" feeling)

| # | Area | What a user sees now | Simpler version | Status |
|---|------|----------------------|-----------------|--------|
| A1 | **Today tab is too long** | 13 sections: hero, week strip, backup warning, Right now, calories, Snap/search/barcode row, meals, water/steps/readiness, top tools, Discover, Up next (5 cards), Level & rewards, Daily challenge. Takes 4 full scrolls. | Keep 6: greeting + week strip · **one** "Right now" card · calories & macros · meals · water / steps / sleep tiles · Up next (max 2 cards). Move Level & rewards and Daily challenge to Challenges (one small row on Today). Hide Discover after 14 days. Drop the Snap/search/barcode row (the + button and Right now already do it). | ☑ |
| A2 | **Too many icons in headers** | Today: search, history, share, profile, bug (5). Food: search, insights, recipes, share, bug (5). Train: search, history, trophy, bug. Icon-only; users can't tell what they do. | Max 2 icons per header: search + profile/more (⋯). Everything else goes into the ⋯ menu with text labels. | ☑ |
| A3 | **"Report an issue" bug icon on every screen** | A bug icon in every header, next to real actions. Looks like the app is broken / in beta. | One "Help & feedback" row in You › Settings, plus in the ⋯ menu. Remove it from headers. | ☑ |
| A4 | **Three levels of tabs in You** | You → Progress / Health → Overview / Body & Photos / Performance (and Today / Meds & ID / Wellness) → 7D / 30D / 90D / 1Y / All. Under the tab bar there's a second big title ("Progress", "Health") with its own icons. | Max two levels: You → Progress / Health. Inside, use plain sections you scroll through (no 3rd tab bar). Remove the repeated title row. | ☑ FIT-369: Progress / Health only; weight is open, the other sections open with a tap |
| A5 | **Pro surprises** | Many entries look free and open a paywall on tap: Log sheet's Snap a meal, Barcode, Saved combo, Supplements, Vitals, Cycle, Breathing; Today's "Start a transformation", "Ask your coach"; Food's Combos and Meal plan chips. Only some show a PRO badge. | Every Pro entry shows the same small PRO badge everywhere (Log sheet, chips, Up next, All tools). Free users see at most one Pro upsell card per screen. | ☑ |
| A6 | **Supplements live in 5 places that don't sync** | Food › "Log supplements" (saved as food) vs + Log "Take …", Health "Take", Medicines schedule, Supplements screen (saved as doses). Logging in one doesn't tick the other. | One supplement record. Logging a tracked supplement as food also ticks the dose, and taking a dose adds it to the Supplements meal (so whey's protein counts). Remove "Log supplements" from the Food tab; keep the Take buttons. | ☑ stays Pro, now synced |
| A7 | **Food search bar isn't a search** | The box saying "2 roti, dal, bhindi…" opens a "describe or speak your meal" panel, not food search. Users expect search. | Make the box open real food search (with a mic icon for describe/speak inside search). | ☑ |
| A8 | **Food meal cards have 6 actions each** | Every meal card: + , collapse, Photo, Barcode, Quick add, Save combo, Delete meal, swipe-to-delete hint. Repeated for 6 meals. | Each meal card: just "+ Add". Photo / barcode / quick add / save combo / delete go in the meal's ⋯ menu. Show the swipe hint once, not on every card. | ☑ |
| A9 | **Food chips row** | Copy a day · Combos · Meal plan · More food tools (+ 2 header icons for insights and recipes). | One "More" button opening a sheet: Copy a day, Combos, Meal plan, Recipes, Insights, Targets. | ◐ PRO marks; chips kept |
| A10 | **Train tab has many equal buttons** | Start workout + Empty, Train/Muscles tabs, Coach pick, Exercises, HYROX, Yoga & mobility, Transformation card, plan list, recent workouts, "All training tools", plus history and trophy icons that repeat "See all" and Muscles & PRs. | Start workout (big) · today's plan · "Other workouts" row (Blank, Coach, Yoga, HYROX) · Recent. Move Exercises, Transformation, PRs into ⋯ / All training tools. | ☑ |
| A11 | **Hero images take ~40% of the first screen** on Today, Food, Train, Progress, Health | Real content starts halfway down. | Make the hero area shorter (same images, unchanged; only the height). | ☑ approved |
| A12 | **Duplicate tools in All tools** (51 features, now 50) | "Train" (is the tab itself), Fitness goals vs Profile goals, Before & after vs Progress photos, Recovery & readiness vs Health › Today, AI features vs Settings › AI, Account & sync vs Backup. | Merge into ~42 clearly different tools. | ☑ Train & Before/after merged; 1.11.2: Account & sync + Backup into Backup & sync, readiness onto the Recovery page; goals and AI were already one page each (FIT-368) |
| A13 | **Settings in 3 places** | Avatar → Profile / Settings / Data tabs; You header gear; All tools › Settings. Units appear in both Profile and Settings; Reminders and AI appear in several. | One Settings page with sections: Profile · Preferences (language, theme, units) · Reminders · Privacy & data · Account & Pro · Help & about. | ☑ FIT-369: one Settings page with these six sections, each opens with a tap |
| A14 | **Toasts covering content** | "Turn on cloud sync in Account to sync your devices" toast sat over the calorie card on Today. Backup warning card also sits at the very top every day. | Backup/sync reminder: one dismissible card, at most once a week, below the calories card. No toast for it. | ☑ |

---

## Part B – Every feature (51 tools)

Taps = taps from the tab bar to do the main action. Pro = locked for free users today.

### Food

| Feature | Where | Pro | Taps | Issue | Fix | Status |
|---|---|---|---|---|---|---|
| Search & log food | Food, + Log, Today | | 3 | Food tab's search box opens "describe meal" instead (A7) | A7 | ☐ |
| Snap a meal | Food, + Log, Today | Pro | 2 | No PRO badge in + Log sheet (A5) | A5 | ☐ |
| Barcode scanner | Food, + Log, Today, meal cards | Pro | 2 | Shown in 4 places; no PRO badge in Log sheet | A5, A8 | ☐ |
| Saved combos | Food chip, + Log, meal card | Pro | 2 | Lock says "Recipe library & AI recipes" (wrong name) | Correct lock name | ☐ |
| 7-day meal plan | Food chip | Pro | 2 | Chip has no PRO badge | A5 | ☐ |
| Recipe library | Food header icon (book) | Pro | 2 | Icon only, no label | A2 | ☐ |
| My recipes | All tools | | 3 | "1 saved recipes" | Plural | ☐ |
| AI recipe creator | Recipes | Pro | 3 | – | – | ☑ |
| Nutrition insights | Food header icon | Pro | 2 | Icon only | A2 | ☐ |
| Calorie & macro targets | All tools | | 3 | "1988 kcal", "2653 ml" without commas; water target not rounded | Number format; round stored water | ☐ |
| Meal diary | Food | | 1 | Breakfast shows **884 kcal** on Food but **883 kcal** on Today | Same rounding everywhere | ☐ |

### Train

| Feature | Where | Pro | Taps | Issue | Fix | Status |
|---|---|---|---|---|---|---|
| Start today's workout | Train, Today | | 2 | OK | – | ☑ |
| Your exercises | Train | | 2 | Was "Empty", then "Blank workout" (fixed, unreleased) | – | ☑ |
| Coach pick | Train | Pro | 2 | Label cut off as "Coach pi…" (fixed to "Coach", unreleased) | – | ☑ |
| Exercise library | Train | | 2 | OK | A10 | ☐ |
| Workout plans | Train › Manage | | 2 | OK after walkthrough fixes | – | ☑ |
| Transformation program | Train, Today | Pro | 2 | No PRO badge on either card | A5 | ☐ |
| AI plan builder | Plans | Pro | 3 | – | – | ☑ |
| Workout history | Train icon, See all | | 2 | Two ways in (icon + See all) | A10 | ☐ |
| Personal records | Train icon, Muscles & PRs tab, Today top tools | | 2 | Three ways in | A10 | ☐ |
| HYROX race sim | Train, + Log | | 2 | OK | – | ☑ |
| Yoga & mobility | Train | | 2 | Not in All tools list | Add to All tools | ☐ |
| Steps & cardio | + Log, Today tile | | 2 | Shows "–" not "0" when nothing logged | Show 0 | ☐ |

### Body

| Feature | Where | Pro | Taps | Issue | Fix | Status |
|---|---|---|---|---|---|---|
| Weight | You, + Log, Today top tools | | 2 | "(-0.8 kg to go)" has a minus sign; start 79.4 here vs 79.3 on Progress | Positive "to go"; one start weight | ☐ |
| Body measurements | You › Measure, + Log | Pro | 2 | No PRO badge on "Measure" | A5 | ☐ |
| Progress photos | You › Add photo, header icon, + Log | Pro | 2 | Three ways in, none marked Pro | A5 | ☐ |
| Before & after | All tools | Pro | 3 | Separate tool from Photos | A12: merge into Photos | ☐ |
| Reports | You › Reports | Pro | 2 | No PRO badge | A5 | ☐ |
| Fitness goals | All tools, Profile | | 3 | Two places to edit goals | A12 | ☐ |
| Progress overview | You › Progress | | 1 | 3 tab levels; "Goal date – off track" with no hint what to do | A4; add one line of advice | ☐ |

### Health

| Feature | Where | Pro | Taps | Issue | Fix | Status |
|---|---|---|---|---|---|---|
| Water | Today tile, + Log, Health | | 1 | "2653 ml", no comma; Health tile shows "–  ml / 2653" when 0 | Round + format; show "0 ml of 2,650 ml" | ☐ |
| Sleep | + Log, Health | | 2 | "8h 36m" and "8.0 h" on one screen | One format (8h 36m) | ☐ |
| Supplements | 5 places | Pro screen, free logging | 1–3 | Don't sync; lock says "Labs, breathwork & cycle" | A6 | ✋ |
| Medicines | Health › Meds & ID, + Log | | 3 | Creatine listed in the medicines area | Supplements only in their own section | ☐ |
| Recovery & readiness | Health, + Log | Score Pro | 2 | Duplicates Health › Today | A12 | ☐ |
| Fasting | + Log, All tools | | 2 | OK (streak logic correct) | – | ☑ |
| Vitals & blood tests | + Log, Health | Pro | 2 | No PRO badge in Log sheet | A5 | ☐ |
| Medical ID | Health header icon | | 2 | Icon only | A2 | ☐ |
| Breathing & stretching | + Log, Health › Wellness | Pro | 2 | No PRO badge in Log sheet | A5 | ☐ |
| Cycle tracker | + Log, Health › Wellness | Pro | 2 | No PRO badge in Log sheet | A5 | ☐ |
| Watch & Health Connect | All tools | Pro | 3 | – | – | ☑ |
| Health & first aid | Health header icon, Discover | | 2 | Icon only in Health header | A2 | ☐ |

### Coach, account & app

| Feature | Where | Pro | Taps | Issue | Fix | Status |
|---|---|---|---|---|---|---|
| AI coach | Today Up next, All tools | Pro | 2 | No PRO badge on "Ask your coach" | A5 | ☐ |
| Challenges & habits | Today (2 big cards), All tools | | 1 | Streak shows **3649** at top of Today and **3650** in Level & rewards | One streak number | ☐ |
| Activity log | Today header icon | | 1 | Icon only | A2 | ☐ |
| How to use the app | About, All tools | | 3 | OK | – | ☑ |
| Profile / Settings | Avatar, gear, All tools | | 2 | Settings in 3 places, units twice | A13 | ☐ |
| Reminders | Settings, All tools | | 3 | OK | – | ☑ |
| Account & sync | Settings, All tools | | 3 | Overlaps Backup & restore | A12 | ☐ |
| FitDecoded Pro | Settings, paywalls | | 2 | Spelled "FITDECODED" | "FitDecoded" | ☐ |
| AI features | Settings | | 3 | Free user sees "₹34.10 AI left this month" but every AI feature is Pro | ✋ hide for free users? | ✋ |
| Backup & restore | Settings, Today card | | 3 | OK | A14 for the reminder | ☐ |
| Privacy & delete data | Settings | | 3 | Claims are out of date: says data leaves only when you trigger it and the server keeps only consents; mentions API keys that no longer exist | Rewrite the list to match what the app really sends | ☐ |
| About | Settings | | 3 | "FITDECODED" spelling | – | ☐ |

---

## Part C – Order of work

1. **Bugs & wrong info** (no design change): streak 3649/3650, 883/884 kcal, weight "to go" sign and start weight, Privacy screen text, lock names, plural, number formatting, sleep format, FitDecoded spelling.
2. **Supplements in one place** (A6), after the free/Pro decision.
3. **Consistent PRO badges** (A5).
4. **Cleaner headers** (A2, A3) and **Food tab** (A7–A9).
5. **Shorter Today** (A1, A14).
6. **You tab to two levels** (A4) and **one Settings** (A13).
7. **Train tab** (A10) and **merged tools** (A12).
8. Hero height (A11), only if approved.

Bottom bar stays Today · Food · + · Train · You. Hero images stay unchanged.

## End-to-end flow pass on v47 (23 Dec 2026)

Real flows run on the phone, with all test data removed afterwards: food log → edit count → delete; water; weight; blank workout → PR → summary; sleep; fasting; dose take/undo across Health, Today and Food; paywall → Play sheet (cancelled); report a problem; share today. All passed. Fixes for what they found:

- Food search now opens with the keyboard focused (from Food and the + sheet).
- Weight: the keyboard ✓ saves the weigh-in.
- Activity log meal kcal rounds instead of truncating (883 → 884).
- Back from a workout summary no longer reopens the cooldown.
- Bodyweight sets read "12 reps", not "× 12".
- Sleep header says "Last night" only for last night; older entries show their date.
- Today shows a running fast (elapsed, goal, tap to end).
- Ending a fast under 15 minutes discards it instead of saving "0.0 h".
- Fasting stats show units ("16.2h"); history shows "16h 12m".
- Dose summary grammar: "Today's dose is logged ✔" for one dose.

Not covered: sign-in/sync, Drive restore, camera/barcode, onboarding, reminders (notifications off on the test phone).

## Sign-up, reset/restore, reminders, multiple accounts (23 Dec 2026, phone on v47)

Passed: Drive backup → restore (identical data, 41 photos, still signed in); local encrypted file backup → app reset → sign-up flow (existing email handled: switches to Sign in) → onboarding (consent gate, validation, targets, home bodyweight plan, trial step, tour) → second account on the same phone keeps separate data across sign-out/in → real account restored from the file with identical data; reminder notifications deliver and open the right screen.

Fixed:
- Reminders fired early (1 h 49 min on the test phone): WorkManager UPDATE kept the old enqueue time. Now re-enqueued; water starts at the next slot.
- After a restore or reset, reminder switches stayed on but nothing was queued. Missing reminder work is queued on app start.
- Onboarding pre-selected Muscle gain, so a tap on General fitness also planned a surplus. New users now start with no goal and must pick one.
- Starter plans ignored the chosen days per week (3-day template at 4 days). Template days now repeat to fill the week.
- Free users' empty meal card opened the Pro photo paywall; it now opens food search.
- Tips and guide pointed at header icons that moved into the ⋯ menu.

Notes: an app reset also revokes the notification permission and forgets the Drive connection and backup password (expected; user reconnects Drive). Cloud sync not testable on a free account.

## Screen-size pass (24 Dec 2026)

Checked all 57 screens on a small phone (360 dp wide, font size 130%, harder than an S24 at default settings) and key screens at Galaxy Tab A9+ size (800 dp, content capped at 720 dp).

Fixed:
- Buttons, top-bar titles and segment tabs shrink a little, then wrap to 2 lines instead of cutting words (new `FitText`).
- Rows of tiles and buttons (Today tiles, Train Coach/Yoga/HYROX, water quick-add) drop to a new row when they don't fit (new `FitRow`).
- The shortcut grid picks its column count from the screen width and font size.
- Chip rows wrap instead of cutting (language, blood group, sleep dates, activity-log filters, onboarding footer).
- KPI tiles widen with large fonts. KeyValue values no longer overlap their labels. PRO badge no longer squeezed.
- Hero text stays readable over images in the light theme (cover cards, headers, banners).
- The emergency number buttons fit "Emergency" and "Tele-MANAS" on one line.
- Debug builds can open any screen by route, for screenshot testing.
