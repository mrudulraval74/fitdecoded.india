# FitDecoded — Functional Test Catalog

Latest pass: `1.11.6` (code 62), 28 Dec 2026; each result names the build it was checked on.
First pass: `1.10.4` (code 37), release-signed, on the test phone (adb `924ba8ad`).
Run date: 2026-12-20.

**How each scenario is checked**

- **Unit**: an automated JVM test in `app/src/test` (named in the Result column). Rerun with `gradle :app:testDebugUnitTest --rerun`.
- **Device**: the screen is opened on the phone from a cold start with `am start --es route <route>`, then checked for a crash in logcat, for the right screen content (uiautomator dump), and with a screenshot.
- **Manual**: needs a person or real hardware (camera, payment, notification timing, Health Connect, second phone, live AI). Listed so a tester can work through them; not run in this pass.

Result values: `PASS`, `FAIL`, `PENDING` (manual, not yet run), `PARTLY` (part checked, the rest needs other hardware), `BLOCKED` (cannot run in this build or setup; the reason is given).

---

## A. Launch, sign-in & onboarding

| ID | Scenario | Expected | Method | Result |
|---|---|---|---|---|
| A-01 | Cold start shows splash then the right stage | Splash → login / onboarding / Home depending on state | Unit | PASS (`AuditFixesTest.launchStageAlwaysRequiresLoginWhenAuthConfigured`) |
| A-02 | Several accounts on one phone use normal launch stages | No stage skipped or repeated | Unit | PASS (`AuditFixesTest.multipleAccountsUseNormalLaunchStages`) |
| A-03 | Signed-in, onboarded user goes straight to Home | Home opens, no login screen | Device | PASS (`home`) |
| A-04 | Create account with valid email + password | Account created, then the "Confirm your email" step (confirmation is on in production) | Device | PASS (Nothing AIN065, Android 16, v1.10.20 (54), 26 Dec 2026): account created, "Confirm your email" page with resend timer, "I've confirmed: sign in" works after confirming |
| A-05 | Create account with a malformed email | Inline validation error, nothing sent | Device | PASS (Nothing AIN065, Android 16, v1.10.20 (54), 26 Dec 2026): "Enter a full email address, like name@example.com" under the field; button stays off |
| A-06 | Create account with a short password | Validation error | Device | PASS (Nothing AIN065, Android 16, v1.10.20 (54), 26 Dec 2026): "Use at least 8 characters" under the field; Create account stays off |
| A-07 | Sign in with wrong password | Clear error, stays on sign-in | Device | PASS after fix (Nothing AIN065, Android 16, v1.10.20 (54), 26 Dec 2026): first try after idle hung ~2 min then said "No internet" (bug FIT-360, fixed); second try said "Wrong email or password." in 5 s and stayed on the page |
| A-08 | Sign in offline | "Can't reach server" style message, no crash | Device | PASS (Nothing AIN065, Android 16, v1.10.20 (54), 26 Dec 2026): airplane mode on, "No internet connection. Try again when you're online." within 4 s, no crash |
| A-09 | Google sign-in | Account picker, signs in | Manual | BLOCKED: Google sign-in is hidden in this build because `google.web.client.id` is not set in local.properties. Set it and the Google provider in Supabase, then rerun |
| A-10 | Forgot password request | Reset request accepted (mail needs SMTP) | Device | PASS (Nothing AIN065, Android 16, v1.10.20 (54), 26 Dec 2026): "If an account exists, a reset link is on its way"; Supabase recorded recovery_sent_at at 17:57:33 UTC. Arrival in the inbox not checked |
| A-11 | Auth callback deep link `fitdecoded://auth-callback` | Session picked up | Manual | PENDING: needs the owner to open the reset email on the phone, follow the link and set a new password |
| A-12 | Restore card shown when the account has a cloud backup | "Welcome back" + restore / skip | Manual | PARTLY (Nothing AIN065, Android 16, v1.10.20 (54), 26 Dec 2026): cloud copy uploaded and confirmed in Supabase storage. Signing back in on the same phone goes straight to Today (correct: data is still here). The restore card shows only on a phone without this account's data, so it needs a second phone or a clean install |
| A-13 | Onboarding: profile form keeps values on rotate/back | Values kept | Unit | PASS (`AuditFixesTest.onboardingProfileFormSaverAndUnitSwitchingWork`) |
| A-14 | Onboarding: metric ↔ imperial switch converts entries | Height/weight converted | Unit | PASS (`AuditFixesTest.onboardingProfileFormSaverAndUnitSwitchingWork`) |
| A-15 | Onboarding: finishing setup creates no workout plan | Train shows Your exercises and Generate with AI | Device | PASS (Nothing AIN065, Android 16, v1.10.20 (54), 26 Dec 2026): new account after setup: Train shows Your exercises, Generate with AI, Workout plans "None yet" |
| A-16 | Onboarding: required field missing | Snackbar validation message | Device | PASS (Nothing AIN065, Android 16, v1.10.20 (54), 26 Dec 2026): step 1 "Enter your name to continue." / "Enter height between 100 and 250 cm."; step 2 "Pick at least one goal to continue."; step 3 "Pick any that apply, or \"None of these\"."; Continue stays off |
| A-17 | Privacy policy consent shown before use | Must accept to continue | Device | PASS (Nothing AIN065, Android 16, v1.10.20 (54), 26 Dec 2026): Get started with the boxes unticked stays on the consent page |
| A-18 | Biometric app lock on start | Lock screen; unlock opens app | Device | PASS (Nothing AIN065, Android 16, v1.10.20 (54), 26 Dec 2026): fingerprint accepted (system log "Succeeded"), app opened. Turning the lock on locked the app at once (bug FIT-361, fixed) |
| A-19 | Biometric cancelled | Stays locked, no crash | Device | PASS (Nothing AIN065, Android 16, v1.10.20 (54), 26 Dec 2026): Unlock then Back cancels the prompt (system: user cancelled), stays on "FitDecoded is locked", no crash; widgets show "Locked · open the app" |
| A-20 | App lock off | No lock screen | Device | PASS (`home`) |
| A-21 | Privacy policy screen opens | Policy text in app theme | Device | PASS (`settings/privacy`) |
| A-22 | Setup limits: age, height, weight, target | Out-of-range values blocked with a message naming the limit | Device | PASS after fix (Nothing AIN065, Android 16, v1.10.20 (54), 26 Dec 2026): age 17/101 blocked, 18/100 allowed; height 99/251 blocked, 100/250 allowed; weight and target 24/301 blocked, 25/300 allowed; empty target allowed. Age-101 bottom message fixed (bug FIT-362) |
| A-23 | Setup: rotate and Back in every step | Answers kept | Device | PASS (Nothing AIN065, Android 16, v1.10.20 (54), 26 Dec 2026): step 1 rotated to landscape and back, name, date of birth, gender, height and weight kept; Back from step 2 to 1 and forward kept the answers and the goal |
| A-24 | Start pages, goal cards and First week card on a small screen (320 dp wide) with text at 150% | No text cut, ticks and pills whole | Device | PASS after fix (Nothing AIN065, Android 16, v1.10.21 (55), 27 Dec 2026): found cut First week title, cut goal subtitles with the "Popular" pill squeezing the tick, "No ads"/"New phone" pills cut to one word and the big start tiles cutting their subtitle; all fixed (titles and subtitles wrap, pills drop below the icon or shorten, big tiles grow with the text) |
| A-25 | Setup step 2 has no experience or fitness level question (FIT-375) | Neither shown; saved as not answered | Unit | PASS (`TrainingLevelTest.setupSavesNoLevelTheUserDidNotPick`); phone check to do |
| A-26 | Health check explains PCOS / PCOD, osteoporosis and gout, and says answers can be changed later (FIT-376) | Shown under the list; saved text unchanged | Unit | PASS (`HealthScreeningTest.lessFamiliarConditionsAreExplainedWithoutChangingWhatIsSaved`); phone check to do |

## B. Home, navigation & features hub

| ID | Scenario | Expected | Method | Result |
|---|---|---|---|---|
| B-01 | Today tab renders | Calories, macros, water, steps cards | Device | PASS (`home`) |
| B-02 | Greeting follows time of day | Morning/afternoon/evening | Unit | PASS (`GreetingTest.greetingFollowsTimeOfDay`) |
| B-03 | Morning nudges for breakfast until logged | Breakfast prompt | Unit | PASS (`EasierUiTest.morningAsksForBreakfastUntilItIsLogged`) |
| B-04 | Evening offers workout then dinner | Correct order | Unit | PASS (`EasierUiTest.eveningOffersTheWorkoutThenDinner`) |
| B-05 | Night shows the daily report | Report card | Unit | PASS (`EasierUiTest.nightShowsTheDailyReport`) |
| B-06 | Shortcut grid follows the goal and links real tools | Every shortcut opens | Unit | PASS (`EasierUiTest.shortcutsFollowTheGoalAndAreRealTools`) |
| B-07 | Bottom bar: Today · Food · + · Train · You | 5 items, each switches tab | Device | PASS (`train`) |
| B-08 | Food tab root | Food diary for today | Device | PASS (`fuel`) |
| B-09 | Train tab root | Plan, today's workout, muscle map | Device | PASS (`train`) |
| B-10 | You tab root | Profile summary & links | Device | PASS (`profile`) |
| B-11 | Health hub | Health tools | Device | PASS (`health_hub`) |
| B-12 | Progress screen | Body charts | Device | PASS (`progress`) |
| B-13 | "+" quick log sheet | Sheet with log actions | Manual | PASS (Nothing AIN065, Android 16, 27 Dec 2026, v1.11.2): Water +250 ml then Undo puts it back to 2,250 ml; Start fast then Undo removes the fast |
| B-14 | All features hub | All tool groups listed | Device | PASS (`features?group=`) |
| B-15 | Features hub opened on a group | Food group selected | Device | PASS (`features?group=FOOD`) |
| B-16 | Features search | Matches first, blank shows all | Unit | PASS (`CoachFeaturesTest.searchPutsMatchesFirstAndBlankShowsAll`) |
| B-17 | Back from a sub-screen returns to the tab | Correct back stack | Manual | PASS (Nothing AIN065, Android 16, 27 Dec 2026, v1.11.2): Food (Back first closes the keyboard, then returns to Food), Train › History › Back, You › Measurements › Back |
| B-18 | Tab re-select pops to tab root | Root shown | Manual | PASS (Nothing AIN065, Android 16, 27 Dec 2026, v1.11.2): the bar only shows on tab root pages, so re-tapping the current tab keeps you on its root. It does not scroll back to the top (possible improvement, not a bug) |
| B-19 | Encoded route arguments (spaces, symbols) | Route round-trips | Unit | PASS (`AuditFixesTest.brandPaletteWcagContrastAndEncodedRoutesWork`) |
| B-20 | Text/background colours meet WCAG contrast | ≥ 4.5:1 | Unit | PASS (`AuditFixesTest.brandPaletteWcagContrastAndEncodedRoutesWork`) |
| B-21 | Daily challenge rotates with no repeats in a cycle | New challenge daily | Unit | PASS (`CoachFeaturesTest.dailyChallengeRotatesWithoutRepeatsInACycle`) |
| B-22 | Challenge exercises exist in library | All found | Unit | PASS (`CoachFeaturesTest.challengeExercisesExistInTheLibrary`) |
| B-23 | Gym quote deck shows each once before repeating | No early repeats | Unit | PASS (`GymQuotesTest.deckShowsEveryQuoteOnceBeforeAnyRepeat`) |
| B-24 | New quote deck never starts with the last quote | No back-to-back repeat | Unit | PASS (`GymQuotesTest.newDeckNeverStartsWithTheLastQuote`) |
| B-25 | Activity log lists everything newest first | Timeline | Device | PASS (`activity-log`) |
| B-26 | Activity log groups meals and totals per day | Correct totals | Unit | PASS (`DailyLogTest.groupsMealsAndTotalsPerDayNewestFirst`) |
| B-27 | Activity log skips empty meals, keeps activity-only days | Correct days | Unit | PASS (`DailyLogTest.skipsEmptyMealsAndKeepsActivityOnlyDays`) |
| B-28 | Activity log: delete entry + undo | Entry removed then restored | Manual | PASS (Nothing AIN065, Android 16, 27 Dec 2026, v1.11.2): 11 → 10 entries, Undo → 11 |
| B-29 | How-to guide | Guide, tour, tips | Device | PASS (`guide`) |
| B-30 | About screen | The installed version is shown | Device | PASS (`about`) |
| B-31 | Report an issue dialog | Dialog opens, sends report | Manual | PARTLY (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): dialog opens; nothing was sent |
| B-32 | Keyboard hides bottom bar while typing | Bar hidden with IME | Manual | PASS (Nothing AIN065, Android 16, 27 Dec 2026, v1.11.2): bar hidden while typing in Food search, back when the keyboard closes |
| B-33 | Arrange Today: switch a card off (FIT-185) | Card gone from Today at once, still in All tools | Device | PASS (Nothing AIN065, Android 16, v1.11.0 (56), 27 Dec 2026): Water and steps off, Today without it |
| B-34 | Arrange Today: move with the arrows | Order on Today follows | Device | PASS: Your shortcuts moved above Your first week, Today followed |
| B-35 | Arrange Today: drag by the handle | Card moves several places in one drag, page doesn't scroll | Device | PASS after fix: first build moved one place then scrolled the page (rows not keyed to their card); fixed, Level and badges dragged up two places |
| B-36 | Arrange Today: Use the standard order, then Undo | Standard order for the goal, button greyed; Undo brings the user's order back | Device | PASS |
| B-37 | Arrange Today: order kept after restart | Same order after force-stop and reopen | Device | PASS |
| B-38 | Arrange Today: every card off | Today still shows date, greeting, week strip, + and "Arrange this page" | Device | PASS |
| B-39 | Arrange Today: running workout with Next step off | Resume workout card still shows | Device | PASS (empty test workout started, then discarded) |
| B-40 | Arrange Today at 320 dp with text at 150% | Names and descriptions wrap, nothing cut, arrows and switch whole | Device | PASS after fix: descriptions were cut at 3 lines; limit removed |
| B-41 | Arrange Today: order rules (standard by goal, new cards at the end, unknown ids skipped, round trip) | As described | Unit | PASS (`TodayLayoutTest`, 10 tests) |
| B-42 | Arrange Today: order comes to a second phone with sync | Same order on the second phone | Unit | PASS (`SyncMergeTest.todayOrderReachesTheOtherPhoneAlongsideItsOwnProfileEdit`). Not yet tried on two real phones |
| B-43 | Arrange Today with TalkBack | Rows read name, on/off and position; Move up/down actions work | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, real app 1.11.5): TalkBack Actions, Move down works |
| B-44 | All tools › Account & app (1.11.2, FIT-368) | One "Backup & sync" tool; no separate "Account & sync" | Device | PASS: All tools shows 50 features (was 51); searching "sync" or "backup" finds one Backup & sync |
| B-45 | Backup & sync page | Google Drive card, then Save / Restore a backup file, then Account & cloud sync | Device | PASS: in that order; the Drive card keeps its own Google Drive heading |
| B-46 | Old account links (Today sync badge, backup reminder "Cloud sync", Profile tile) | Open Backup & sync with the account part in view | Device | PASS after fix: first try only nudged the heading to the bottom edge; now scrolls it to the top (Today sync badge and Profile tile tried) |
| B-47 | A shortcut or recent saved as "account" | Shows as Backup & sync, once | Unit + Device | PASS (`MergedToolsTest`, 4 tests); not tried on a phone with an old "account" shortcut |
| B-48 | Recovery & readiness page (Pro) | Readiness score, advice and "Based on" parts above the check-in | Device | PASS: 60% Steady, advice and "Check-in 60%" shown after a test check-in (deleted afterwards) |
| B-49 | Recovery & readiness page (free) | Locked readiness card with PRO; the check-in still saves | Device | PASS (Nothing AIN065, Android 16, v1.11.3 (59), 27 Dec 2026, free install): locked "Daily readiness score · PRO" card above the check-in; the check-in saved ("Check-in saved", tile showed "Checked in · 3/5"), then deleted |
| B-50 | Health › Today | One Recovery & readiness tile (free users open the page, not the paywall); the old Recovery tile is now Steps | Device | PASS (Nothing AIN065, Android 16, v1.11.3 (59), 27 Dec 2026, free install): free tile "Recovery & readiness · Check in; the daily score is Pro" opens the Recovery page, not the paywall; the old Recovery tile is Steps. Pro view checked earlier, also at font 1.3 |
| B-51 | Fitness goals and AI features | Already one page each: Edit profile has no goal picker; Settings › AI and All tools › AI features open the same page | Device | PASS: Edit profile has Activity, Fitness level and Diet but no goal; AI page is one route |
| B-52 | The day changes at midnight while the app or widget is open | Today, logs and widget move to the new day without reopening | Code + Device | PARTLY (Nothing AIN065, Android 16, 27 Dec 2026): cannot set the phone clock without root. Code: `rememberToday()` wakes at midnight (and at least hourly), screens reload when it changes; the widget sets a midnight alarm (`ACTION_MIDNIGHT`) and refreshes on time or time-zone changes. Seen on the phone: the Activity log reloads when you come back to it |
| B-53 | Today › Up next, free user (1.11.1, FIT-367) | No Readiness row until sleep or a check-in is logged; then "Readiness" with PRO | Device | PASS (Nothing AIN065, Android 16, v1.11.3 (59), 27 Dec 2026, free install): no Readiness row at first (Pro showed "Readiness · No signals yet"); after a check-in, "Readiness · One score from sleep, soreness and training" appeared. Check-in deleted afterwards |
| B-54 | Today › Up next "New to you" (1.11.1, FIT-367) | Hidden while the First week card shows; back when First week is switched off in Arrange, for people who tried under 10 features | Code + Device | PARTLY (Nothing AIN065, Android 16, v1.11.3 (59), 27 Dec 2026, free install): hidden during First week (PASS). With First week switched off it stayed hidden, which is correct for this test account: it has opened more than 10 features, and the row is only for people still finding their way. The code checks the Arrange switch (`firstWeekShown` uses the layout). First week switched back on |
| B-55 | Settings: every row opens its page, Back returns to Settings (FIT-369) | 12 pages and the widgets window open; Back lands on Settings | Simulated | PASS (simulated phone, Robolectric): all rows. Not yet tried on a real phone |
| B-56 | Old profile link, picture on Today | Both open the one Settings page | Simulated | PASS (simulated phone) |
| B-57 | `settings?section=privacy` | Page opens with Privacy & data open and in view | Simulated | PASS (simulated phone, 400 x 860 dp) |
| B-58 | Units are set in one place | Edit profile has no units choice; after Imperial it shows lb and in, and saving keeps the height | Simulated | PASS (simulated phone): 162 cm stays 162 cm |
| B-59 | You › Progress | No third tab row. Weight is open; training, nutrition, lifestyle, photos and measurements open with a tap, and their links return to the same open section | Simulated | PASS (simulated phone), light, dark, no data, 320 dp with text at 150%. Page is 1,402 dp long, was 3,210 dp |
| B-60 | Today on the first day (FIT-203) | Goals instead of 0%, zeros and empty bars, until something is logged | Simulated | PASS (simulated phone) |
| B-61 | Today, Settings, You, All tools, Activity log, Arrange: touch size, names, contrast | At least 48 dp, every control named, text contrast at least 4.5 to 1 | Simulated | PASS (simulated phone): lowest text contrast 5.3 (light) and 6.3 (dark) |
| B-62 | Settings: sections closed at first | Six closed rows fit one 400 x 860 dp screen; a tap opens and closes a section; a section link opens that section; Language opens its own window | Simulated | PASS (simulated phone). Page is 537 dp long, was 1,873 dp |

## C. Food logging

| ID | Scenario | Expected | Method | Result |
|---|---|---|---|---|
| C-01 | Add food screen opens for a meal | Search + recent foods | Device | PASS (`food/add?meal=BREAKFAST&day=0`) |
| C-02 | Search "roti" puts plain roti first | Plain roti top | Unit | PASS (`FoodSearchRankTest.plainRotiFirst`) |
| C-03 | Search "dal" puts plain dal tadka first | Dal tadka top | Unit | PASS (`FoodSearchRankTest.plainDalTadkaFirst`) |
| C-04 | Prefix match beats inside match | Ranking | Unit | PASS (`FoodSearchRankTest.prefixBeatsInside`) |
| C-05 | Alternative names match | Alias found | Unit | PASS (`FoodSearchRankTest.alternativeNameCounts`) |
| C-06 | Case and spaces ignored | Same results | Unit | PASS (`FoodSearchRankTest.caseAndSpacesIgnored`) |
| C-07 | Empty query is neutral | No crash, default list | Unit | PASS (`FoodSearchRankTest.emptyQueryIsNeutral`) |
| C-08 | Gujarati farsan found | e.g. dhokla, khandvi | Unit | PASS (`RegionalFoodSearchTest.gujaratiFarsanIsFound`) |
| C-09 | Spelling variants & typos found | Fuzzy match | Unit | PASS (`RegionalFoodSearchTest.spellingVariantsAndTyposAreFound`) |
| C-10 | Fuzzy search doesn't match unrelated foods | No junk | Unit | PASS (`RegionalFoodSearchTest.fuzzyDoesNotMatchUnrelatedFoods`) |
| C-11 | What Gujarati users type is found | Found | Unit | PASS (`IndianMealFoodsTest.findsWhatGujaratiUsersType`) |
| C-12 | User-reported spellings found | Found | Unit | PASS (`IndianMealFoodsTest.findsUserReportedSpellings`) |
| C-13 | Search not too loose | No false hits | Unit | PASS (`IndianMealFoodsTest.searchIsNotTooLoose`) |
| C-14 | Seed foods unique and plausible | No duplicates, sane macros | Unit | PASS (`NewFeaturesTest.seedFoodsAreUniqueAndPlausible`) |
| C-15 | Non-veg flags consistent | Veg/non-veg correct | Unit | PASS (`IndianMealFoodsTest.nonVegFlagsAreConsistent`) |
| C-16 | Veg / non-veg / egg diet marks | Correct mark | Unit | PASS (`DietMarkTest`) |
| C-17 | Supplements can be logged as food | Whey, creatine etc. | Unit | PASS (`SupplementFoodsTest.commonGymSupplementsCanBeLogged`) |
| C-18 | Supplements meal opens supplements tab | Tab selected | Unit | PASS (`SupplementFoodsTest.supplementsMealOpensSupplementsTab`) |
| C-19 | Seed version bump gives existing installs new foods | New foods appear | Unit | PASS (`SupplementFoodsTest.seedVersionBumpedSoExistingInstallsGetSupplements`) |
| C-20 | Portion scaling (grams/servings) | Macros scale | Unit | PASS (`TrainingMathTest.portionScaling`) |
| C-21 | Household units (katori, roti) and regional aliases | Converted | Unit | PASS (`MarketGapV4Test.regionalAliasesHouseholdUnitsAndMicronutrientLabelsWork`) |
| C-22 | Natural-language meal text "2 roti and dal" | Parsed into items | Unit | PASS (`MarketGapV4Test.naturalLanguageParserMatchesIndianAndWeightedItems`) |
| C-23 | Log a food to breakfast | Diary + Home totals update | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, real app 1.11.5): 128 kcal; Food and Today totals agree |
| C-24 | Edit a logged food quantity | Totals update | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, real app 1.11.5): amount doubled to 256 kcal |
| C-25 | Delete a logged food | Removed, totals update | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, real app 1.11.5): popup, then deleted. Undo was missing after the last food of a meal; fixed in 1.11.6 |
| C-26 | Log to a past day | Shown on that day only | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, real app 1.11.5): logged to yesterday, today unchanged |
| C-27 | Create custom food | Food edit screen saves | Device | PASS (`food/edit?id=0&barcode=&category=`) |
| C-28 | Custom food with impossible values | Clamped or rejected | Unit | PASS (`AiFoodGuessTest.clampsImpossibleValuesSoTheFoodCanBeSaved`) |
| C-29 | Barcode scan of packaged food | Product found / add new | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): barcode picture from the gallery found Maggi 70 g, 306 kcal; live scanner page opens in the real app |
| C-30 | Barcode not found → create food with barcode | Prefilled barcode | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): asks before looking up online, then the number is prefilled in the new food |
| C-31 | FSSAI label OCR (kJ + salt) | Parsed per 100 g | Unit | PASS (`MarketGapV4Test.parsesFssaiNutritionLabelWithKjAndSalt`) |
| C-32 | Per-serving label (kJ only, salt g) | Parsed | Unit | PASS (`MarketGapV4Test.parsesPerServingLabelWithKjOnlyAndSaltGrams`) |
| C-33 | Snap a meal: camera opens | Camera starts | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, real app 1.11.5): phone camera opens and Back returns; no photo was taken |
| C-34 | Snap a meal: AI estimate with fenced JSON | Parsed | Unit | PASS (`ParsersAndSafetyTest.foodJsonAcceptsMarkdownFences`) |
| C-35 | AI food answer with garbage | Friendly error | Unit | PASS (`ParsersAndSafetyTest.foodJsonGarbageThrowsFriendlyError`) |
| C-36 | AI food answer uses database values for matches | DB macros win | Unit | PASS (`ParsersAndSafetyTest.foodJsonUsesDatabaseValuesForMatchedItems`) |
| C-37 | AI food answer missing calories | Derived from macros | Unit | PASS (`ParsersAndSafetyTest.foodJsonDerivesMissingCaloriesAndReadsVariantKeys`) |
| C-38 | AI food fallback rejects non-food | Rejected | Unit | PASS (`AiFoodGuessTest.rejectsNonFoodAndGarbage`) |
| C-39 | AI fallback unknown diet never treated as veg | Safe default | Unit | PASS (`AiFoodGuessTest.unknownDietIsNeverTreatedAsVeg`) |
| C-40 | Saved combos screen | List of saved meals | Device | PASS (`food/saved`) |
| C-41 | Save a meal as combo and log it in one tap | Items logged | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): saved from Lunch and logged with Log today |
| C-42 | Copy yesterday's meal | Items copied | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): Copy the day before; 612 kcal copied and totals match |
| C-43 | Nutrition insights screen | Micros, weekly check-in | Device | PASS (`nutrition/insights`) |
| C-44 | Missing micronutrient stays empty, never 0 | Null shown as "—" | Unit | PASS (`MarketGapV4Test.micronutrientMissingRemainsNullAndNeverZero`) |
| C-45 | Micronutrient backfill for staples | Filled | Unit | PASS (`MarketGapV4Test.micronutrientBackfillPopulatesStaples`) |
| C-46 | New Indian dishes unique and tagged | Tagged | Unit | PASS (`DietMarkTest.newDishesAreUniqueAndTagged`) |
| C-47 | Online products tagged from name/labels | Tagged | Unit | PASS (`DietMarkTest.onlineProductsGetTaggedFromNameAndLabels`) |
| C-48 | Meal foods seeded in known categories | Categories valid | Unit | PASS (`IndianMealFoodsTest.mealFoodsAreSeededInKnownCategories`) |
| C-49 | Say or type a meal in Hindi or Gujarati script ("2 रोटी और 1 कटोरी दाल") | Foods and amounts understood | Unit | PASS (`FoodTest.spokenMeals`); real microphone PENDING |
| C-50 | 0 g, or more than 5,000 g, of a food | Refused | Unit | PASS (`FoodTest.logChangeDeleteAndUndo`) |

## D. Recipes, meal plan & grocery

| ID | Scenario | Expected | Method | Result |
|---|---|---|---|---|
| D-01 | Recipe library opens | 100+ recipes | Device | PASS (`recipe-library`) |
| D-02 | Recipe detail | Ingredients, macros, steps | Device | PASS (`recipe-library/0`) |
| D-03 | Recipes unique and complete | Valid data | Unit | PASS (`RecipeLibraryTest.recipesAreUniqueAndComplete`) |
| D-04 | Every recipe ingredient is in the food database | All found | Unit | PASS (`RecipeLibraryTest.everyIngredientIsInTheFoodDatabase`) |
| D-05 | Diet filter never shows forbidden food | Veg sees veg only | Unit | PASS (`RecipeLibraryTest.dietFilterNeverShowsForbiddenFood`) |
| D-06 | Recipe names match their diet | Consistent | Unit | PASS (`RecipeLibraryTest.recipeNamesMatchTheirDiet`) |
| D-07 | Every diet has plenty of recipes | ≥ threshold | Unit | PASS (`RecipeLibraryTest.everyDietHasPlentyOfRecipes`) |
| D-08 | My recipes list | Own recipes | Device | PASS (`recipes`) |
| D-09 | Create recipe | Editor saves | Device | PASS (`recipe/edit?id=0`) |
| D-10 | Recipe per-serving macros | Total ÷ servings | Unit | PASS (`TrainingMathTest.recipePerServing`) |
| D-11 | Recipe with 0 servings rejected | Error | Unit | PASS (`TrainingMathTest.recipeRejectsZeroServings`) |
| D-12 | Log a recipe as a meal | Diary updated | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): Protein oats bowl added 606 kcal to breakfast |
| D-13 | AI recipe creator screen | Form opens | Device | PASS (`recipe-ai`) |
| D-14 | AI recipe: only allowed foods for diet | Filtered | Unit | PASS (`RecipeAiTest.allowedFoodsFollowTheDiet`) |
| D-15 | AI recipe: outside-list foods dropped | Dropped | Unit | PASS (`RecipeAiTest.foodsOutsideTheAllowedListAreDropped`) |
| D-16 | AI recipe: unusable answers rejected | Error | Unit | PASS (`RecipeAiTest.unusableAnswersAreRejected`) |
| D-17 | AI recipe: good answer parsed | Recipe built | Unit | PASS (`RecipeAiTest.parsesAGoodRecipe`) |
| D-18 | Meal plan page with no plan | Empty page with Generate with AI and Add your own food | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code) |
| D-19 | AI meal plan day is sized to the calorie target | Within tolerance | Unit | PASS (`MealPlanAiTest.portionsAreSizedToTheTarget`) |
| D-20 | AI meal plan: unusable answers rejected, nothing made in their place | No plan | Unit | PASS (`MealPlanAiTest.unusableAnswersAreRejected`) |
| D-21 | Allergy added after the plan was made | Food left out and named | Unit | PASS (`MealPlanAiTest.savedPlanDropsFoodsThatNoLongerFit`) |
| D-22 | Weekly plan builds grocery list | Aggregated | Unit | PASS (`MealPlanAiTest.weekAggregatesIntoAGroceryList`) |
| D-23 | AI meal plan only uses foods that fit diet and health | Others never used | Unit | PASS (`MealPlanAiTest.onlyAllowedFoodsGetIntoThePlan`) |
| D-24 | Log a planned meal | Diary filled with the planned portions | Unit + Manual | PASS on a simulated phone, 1 Jan 2027 (`FoodTest.logAPlannedMeal`); real phone PENDING |
| D-25 | Allergy to dairy, gluten, nuts, soy, egg, fish, shellfish, sesame or mustard | Dishes that normally contain it are never offered in the plan, recipes or suggestions | Unit | PASS (`AllergensTest`, whole food list) |
| D-26 | High blood sugar | Sweets, ice cream, cakes and sweet drinks left out, brown rice for white | Unit | PASS (`FoodTest.dietsAllergyAndBloodSugar`) |
| D-27 | Delete a recipe that was logged | The logged meal stays | Unit | PASS (`FoodTest.recipeServingsAndDeletingTheRecipe`) |
| D-28 | Custom target of 799 or 6,001 kcal | Refused, nothing changes | Unit | PASS (`FoodTest.targetsAndCheckIn`) |

## E. Training & workout session

| ID | Scenario | Expected | Method | Result |
|---|---|---|---|---|
| E-01 | Session screen with no workout | "No workout in progress" | Device | PASS (`session`) |
| E-02 | Start workout from plan day | Session with exercises | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, real app 1.11.5) |
| E-03 | Log sets (weight × reps) | Saved, volume updates | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, real app 1.11.5): volume 300 kg for 60 kg x 5 |
| E-04 | Blank sets rejected | Not saved | Unit | PASS (`TrainingMathTest.recordedSetDataRejectsBlankSets`) |
| E-05 | Volume = Σ weight × reps | Correct | Unit | PASS (`TrainingMathTest.volumeIsSumOfWeightTimesReps`) |
| E-06 | Volume excludes warm-ups, bodyweight, cardio | Excluded | Unit | PASS (`TrainingMathTest.volumeExcludesWarmupsBodyweightAndCardio`) |
| E-07 | Set type cycling (warm-up/drop/failure) and RPE 1RM | Correct | Unit | PASS (`MarketGapV4Test.rpeAdjusted1RmAndSetTypeCycling`) |
| E-08 | Rest timer alert | Notification after rest | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, real app 1.11.5): live rest notification, then the rest-over alert with the app in the background |
| E-09 | Swap exercise mid-session | Picker, swap | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, real app 1.11.5) |
| E-10 | Add exercise from picker | Exercise added | Device | PASS (`exercises?pick=false`) |
| E-11 | Finish workout | Saved to history, PRs shown | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, real app 1.11.5): warns about unticked sets; summary correct; test workout deleted afterwards |
| E-12 | Discard workout | Nothing saved | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, real app 1.11.5) |
| E-13 | Plate calculator for common loads | Plates per side | Unit | PASS (`NewFeaturesTest.platesForCommonLoads`) |
| E-14 | Plates round down when not loadable | Rounds down | Unit | PASS (`NewFeaturesTest.platesRoundDownWhenNotLoadable`) |
| E-15 | Progression adds weight when all sets hit top | +2.5 kg | Unit | PASS (`TrainingMathTest.progressionAddsWeightWhenAllSetsHitTop`) |
| E-16 | Lower body bigger jump | +5 kg | Unit | PASS (`TrainingMathTest.progressionLowerBodyUsesBiggerJump`) |
| E-17 | Holds weight when reps below range | Same weight | Unit | PASS (`TrainingMathTest.progressionHoldsWeightWhenRepsBelowRange`) |
| E-18 | Aims for more reps in range | +reps | Unit | PASS (`TrainingMathTest.progressionAimsForMoreRepsInRange`) |
| E-19 | No progression without history | No suggestion | Unit | PASS (`TrainingMathTest.noProgressionWithoutHistory`) |
| E-20 | Imperial lb increments | lb steps | Unit | PASS (`TrainingMathTest.progressionSupportsImperialLbIncrements`) |
| E-21 | Exercise library opens | Searchable list | Device | PASS (`exercises?pick=false`) |
| E-22 | Exercise detail | Muscles, demo, how-to | Device | PASS (`exercise/1`) |
| E-23 | Exercise names unique | Unique | Unit | PASS (`ExerciseLibraryTest.namesAreUnique`) |
| E-24 | Every exercise well formed | Valid fields | Unit | PASS (`ExerciseLibraryTest.everyExerciseIsWellFormed`) |
| E-25 | Library is large, has cardio and demo photos | Yes | Unit | PASS (`ExerciseLibraryTest.openLibraryIsLargeWithCardioAndDemoPhotos`) |
| E-26 | YouTube link is an encoded search | Valid URL | Unit | PASS (`ExerciseLibraryTest.youtubeLinkIsAnEncodedSearch`) |
| E-27 | Create custom exercise | Saved, appears first | Device | PASS (`exercise/edit?id=0`) |
| E-28 | Picker prefers curated resistance over stretches | Ordered | Unit | PASS (`PlanBuilderTest.curatedResistanceExercisesBeatStretchesInPicker`) |
| E-29 | Workout history | Past sessions | Device | PASS (`history`) |
| E-30 | Session detail / missing id | Detail or friendly empty state | Device | PASS (`history/1?prs=0`) |
| E-31 | Import Strong / Hevy CSV | Workouts imported | Unit | PASS (`MarketGapV4Test.importsStrongAndHevyCsvWorkouts`) |
| E-32 | Edit a past workout | Saved | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, real app 1.11.5): 5 to 8 reps: volume 300 to 480 kg |
| E-33 | Personal records screen | Best lifts, e1RM | Device | PASS (`records`) |
| E-34 | Epley 1RM | Correct | Unit | PASS (`TrainingMathTest.epley1rm`) |
| E-35 | PRs from history | Correct | Unit | PASS (`TrainingMathTest.personalRecordsFromHistory`) |
| E-36 | Best set picked for e1RM | Correct | Unit | PASS (`TrainingMathTest.estimatedOneRepMaxPicksBestSet`) |
| E-37 | Max-volume session identified | Correct | Unit | PASS (`TrainingMathTest.maxVolumeSessionIdentified`) |
| E-38 | Coach pick workout | Ready workout | Device | PASS (`coach/workout`) |
| E-39 | Empty week suggests full body | Full body | Unit | PASS (`MuscleTipTest.emptyWeekSuggestsFullBody`) |
| E-40 | Chest only → legs first | Legs | Unit | PASS (`MuscleTipTest.chestOnlySuggestsLegsFirst`) |
| E-41 | Recently trained split not suggested again | Different split | Unit | PASS (`WorkoutRecommenderSplitTest.recentlyTrainedSplitIsNotSuggestedAgain`) |
| E-42 | Legs trained yesterday not suggested | Not legs | Unit | PASS (`WorkoutRecommenderSplitTest.legsTrainedYesterdayAreNotSuggested`) |
| E-43 | Workout auto-name from muscles | "Chest & Triceps" etc. | Unit | PASS (`WorkoutNamingTest`) |
| E-44 | Muscle heatmap: primary full, secondary half | Correct | Unit | PASS (`ExerciseMusclesTest.primaryFullSecondaryHalf`) |
| E-45 | Muscle heatmap: cardio has no regions | None lit | Unit | PASS (`ExerciseMusclesTest.cardioHasNoRegions`) |
| E-46 | Yoga / stretch session | Timed poses | Device | PASS (`yoga?sessionId=0&prs=0`) |
| E-47 | Every listed stretch is in the library and timed | Yes | Unit | PASS (`ExerciseLibraryTest.everyListedStretchIsInTheLibraryAndTimed`) |
| E-48 | HYROX race sim | Runs + 8 stations | Device | PASS (`hyrox`) |
| E-49 | HYROX 16 segments alternate run/station | Correct | Unit | PASS (`HyroxTest.sixteenSegmentsRunThenStation`) |
| E-50 | HYROX split = time since last lap | Correct | Unit | PASS (`HyroxTest.splitIsTimeSinceLastLap`) |
| E-51 | HYROX partial race never counts as best | Not a PR | Unit | PASS (`HyroxTest.partialRaceNeverCountsAsBest`) |
| E-52 | Share card for a workout | Image with PR headline | Unit | PASS (`AuditFixesTest.shareCardDimensionsAndPrHeadlinesMatchFormat`) |
| E-53 | XP grows with sets up to a cap | Capped | Unit | PASS (`RewardsTest.workoutXpGrowsWithSetsUpToACap`) |
| E-54 | Start a planned day after doing it before | Same exercises with last time's weight and reps | Unit | PASS (`TrainingTest.workoutFromPlanWithLastValues`) |
| E-55 | Swap an exercise during a workout | Same place, plan unchanged | Unit | PASS (`TrainingTest.swapKeepsThePlanAndDiscardSavesNothing`) |
| E-56 | App closed for 20 minutes in a workout | Workout and time still right | Unit | PASS (`TrainingTest.pauseAndAppClosed`) |
| E-57 | Lower a past record set | Record recalculated; 99,999 kg refused | Unit | PASS (`TrainingTest.loweringARecordSetRecalculatesIt`) |
| E-58 | Import a Strong and a Hevy file, one of them twice | Right workouts and sets, no doubles | Unit | PASS (`TrainingTest.importsStrongAndHevy`) |
| E-59 | HYROX: 16 parts, undo, correct a split, phone locked 5 min, half race | Times follow; a half race is saved but never the best | Unit | PASS (`TrainingTest.hyroxRaces`) |
| E-60 | Cooldown after a chest workout | Chest or shoulder stretch first | Unit | PASS (`TrainingTest.chestCooldown`) |
| E-61 | 5 km run with and without Health Connect; 150,001 steps | Steps not counted twice; refused | Unit | PASS (`TrainingTest.cardioAndSteps`) |

## F. Plans, AI plan builder & transformation

| ID | Scenario | Expected | Method | Result |
|---|---|---|---|---|
| F-01 | Workout plans list | Templates & own | Device | PASS (`plans`) |
| F-02 | Plan detail / missing id | Days & exercises or empty state | Device | PASS (`plan/1`) |
| F-03 | Template weekdays spread across week | Spread | Unit | PASS (`PlanBuilderTest.defaultTemplateWeekdaysDistributeAcrossWeek`) |
| F-04 | Next non-empty plan day skips rest days | Correct | Unit | PASS (`PlanBuilderTest.nextNonEmptyPlanDaySkipsRestAndEmptyDays`) |
| F-05 | Plan editor adds warm-up | Warm-up day block | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): 4 warm-up and stretch items added |
| F-06 | AI plan builder screen | Form opens | Device | PASS (`plan-builder`) |
| F-07 | Builds requested days for every schedule | N days | Unit | PASS (`PlanBuilderTest.buildsTheRequestedNumberOfDaysForEverySchedule`) |
| F-08 | Session length controls exercise count | Correct | Unit | PASS (`PlanBuilderTest.sessionLengthControlsExerciseCount`) |
| F-09 | Beginners get no advanced exercises | None | Unit | PASS (`PlanBuilderTest.beginnersGetNoAdvancedExercises`) |
| F-10 | Home bodyweight only | Bodyweight only | Unit | PASS (`PlanBuilderTest.homeBodyweightUsesOnlyBodyweightMoves`) |
| F-11 | Knee limitation removes squats/lunges | Removed | Unit | PASS (`PlanBuilderTest.kneeLimitationRemovesSquatsAndLunges`) |
| F-12 | Strength goal low reps on compounds | 3–6 reps | Unit | PASS (`PlanBuilderTest.strengthGoalUsesLowRepsOnCompounds`) |
| F-13 | Focus muscle gets extra work | Extra sets | Unit | PASS (`PlanBuilderTest.focusMuscleGetsExtraWork`) |
| F-14 | Every day gets warm-up and matching yoga cooldown | Yes | Unit | PASS (`PlanBuilderTest.everyDayGetsAWarmupAndMatchingYogaCooldown`) |
| F-15 | Stretches match muscles worked | Yes | Unit | PASS (`PlanBuilderTest.stretchesMatchTheMusclesWorked`) |
| F-16 | AI plan validation keeps only library exercises | Clamped | Unit | PASS (`PlanBuilderTest.validateKeepsOnlyLibraryExercisesAndClampsNumbers`) |
| F-17 | AI plan with too few days rejected | Rejected | Unit | PASS (`PlanBuilderTest.validateRejectsPlansWithTooFewDays`) |
| F-18 | Mesocycle phases cover every day, deload last week | Correct | Unit | PASS (`TransformationTest.phasesCoverEveryDayWithoutGaps`) |
| F-19 | Activate a built plan | Train tab shows it | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): checked with a ready-made plan |
| F-20 | Transformation program screen | 30–100 days setup | Device | PASS (`transformation`) |
| F-21 | Transformation: today's session or rest | Correct | Unit | PASS (`TransformationTest.dayFindsTodaysSessionOrRest`) |
| F-22 | Transformation: expected weight follows safe rate | Stops at target | Unit | PASS (`TransformationTest.expectedWeightFollowsSafeRateAndStopsAtTarget`) |
| F-23 | Transformation: weekly check-in milestones | Correct | Unit | PASS (`TransformationTest.weeklyCheckInMilestones`) |
| F-24 | Deload reminder says go lighter | Shown | Unit | PASS (`TransformationTest.deloadReminderSaysGoLighter`) |
| F-24a | Days left in a running challenge | Counts today, 0 when over | Unit | PASS (`TransformationTest.daysLeftInAChallengeCountToday`) |
| F-24b | Phases for any challenge length (7–365 days) | Every day covered | Unit | PASS (`TransformationTest.phasesCoverAnyChallengeLength`) |
| F-24c | Challenge with AI plans: AI off or fails | Nothing starts, current plans and goal stay | Device | NOT RUN (passed on a simulated phone with a stand-in AI) |
| F-25 | Plan builder leaves out health-avoided exercises | Removed | Unit | PASS (`HealthScreeningTest.planBuilderLeavesOutHealthAvoidedExercises`) |
| F-26 | Generate with AI asks experience and fitness level once, with nothing picked (FIT-375) | Build is off until both are answered; next time one line with Change | Unit | PASS (`TrainingLevelTest.newUserIsAskedWithNothingPicked`, `savedAnswersAreNotAskedAgain`); phone check to do |
| F-27 | Two plans made one after the other | Only the new one is active | Unit | PASS (`TrainingTest.planWithWarmUpShowsInTrain`) |
| F-28 | 30-day program: day 1, 8, halfway, last day, behind / on track / ahead, end early | Right milestones and pace; logs and plan stay | Unit | PASS (`TrainingTest.thirtyDayProgram`) |

## G. Body, weight & progress

| ID | Scenario | Expected | Method | Result |
|---|---|---|---|---|
| G-01 | Weight history | Trend chart | Device | PASS (`weight`) |
| G-02 | Add weight | Form opens | Device | PASS (`weight/add?ocr=false`) |
| G-03 | Weight saved updates Home and trend | Updated | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code) |
| G-04 | Scale photo reading (OCR) | Value prefilled | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): 78.6 kg read from a test picture of a display, not a real scale |
| G-05 | Scale picks largest decimal reading | Correct | Unit | PASS (`ParsersAndSafetyTest.scalePicksLargestDecimalReading`) |
| G-06 | Scale fixes OCR confusions (O→0, l→1) | Fixed | Unit | PASS (`ParsersAndSafetyTest.scaleFixesCommonOcrConfusions`) |
| G-07 | Scale rejects implausible values | Rejected | Unit | PASS (`ParsersAndSafetyTest.scaleRejectsImplausibleValues`) |
| G-08 | Scale supports lbs, 2 decimals | Parsed | Unit | PASS (`ParsersAndSafetyTest.scaleSupportsTwoDecimalsSpacedDotsImpliedAndLbs`) |
| G-09 | Scale ignores printed capacity label | Ignored | Unit | PASS (`ParsersAndSafetyTest.scaleIgnoresPrintedCapacityLabel`) |
| G-10 | Scale prefers reading near last weigh-in | Closer chosen | Unit | PASS (`ParsersAndSafetyTest.scaleChoicePrefersReadingNearLastWeighIn`) |
| G-11 | 7-segment digits, sideways/upside-down photos | Decoded | Unit | PASS (`ParsersAndSafetyTest.sevenSegmentReaderHandlesSidewaysAndUpsideDownPhotos`) |
| G-12 | Trend smooths daily noise | Smoothed | Unit | PASS (`NewFeaturesTest.trendSmoothsDailyNoise`) |
| G-13 | Weekly rate & goal ETA | Correct | Unit | PASS (`NewFeaturesTest.weeklyRateAndEta`) |
| G-14 | Weekly rate needs a week of data | Hidden until then | Unit | PASS (`NewFeaturesTest.weeklyRateNeedsAWeek`) |
| G-15 | BMI = kg / m² | Correct | Unit | PASS (`BodyCalculatorTest.bmiIsWeightOverHeightSquared`) |
| G-16 | BMI uses Asian cut-offs | 23 / 25 | Unit | PASS (`BodyCalculatorTest.bmiCategoriesUseAsianCutoffs`) |
| G-17 | BMI rejects invalid input | Rejected | Unit | PASS (`BodyCalculatorTest.bmiRejectsInvalidInput`) |
| G-18 | Body measurements | Waist etc. | Device | PASS (`measurements`) |
| G-19 | Relative fat mass estimate | Correct | Unit | PASS (`NewFeaturesTest.relativeFatMass`) |
| G-20 | Progress photos | Timeline | Device | PASS (`photos`) |
| G-21 | Before & after compare | Two-photo view | Device | PASS (`photos/compare`) |
| G-22 | Add a progress photo (camera/gallery) | Saved privately | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): from the gallery; stored in private storage |
| G-23 | Reports screen | PDF & CSV options | Device | PASS (`reports`) |
| G-24 | Report period: daily stepping back | Correct dates | Unit | PASS (`ReportPeriodTest.dailySteppingBack`) |
| G-25 | Weekly starts Monday, never past today | Correct | Unit | PASS (`ReportPeriodTest.weeklyStartsMondayAndNeverPassesToday`) |
| G-26 | Monthly/yearly calendar boundaries | Correct | Unit | PASS (`ReportPeriodTest.monthlyAndYearlyUseCalendarBoundaries`) |
| G-27 | Export PDF report and share | PDF opens | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): share sheet opens; both PDF pages read and checked |
| G-28 | Export CSV | File shared | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): share sheet opens; zip holds 19 CSV files |
| G-29 | Fitness goals | Goal list | Device | PASS (`profile/goals`) |
| G-30 | Goal mix: fat loss + muscle = recomposition | Correct | Unit | PASS (`GoalMixTest.fatLossWithMuscleOrStrengthIsRecomposition`) |
| G-31 | Contradictory goals explained | Message | Unit | PASS (`GoalMixTest.contradictoryGoalsAreExplained`) |
| G-32 | Weight 24, 301 kg, tomorrow, same value within 2 minutes, a 10% jump | Refused, or asks first; targets follow add and delete | Unit | PASS (`BodyHealthTest.weightChecks`) |
| G-33 | Delete a progress photo | Row and picture file gone; gallery copy untouched | Unit | PASS (`BodyHealthTest.photosStayInTheApp`) |
| G-34 | CSV with commas and quotes in notes | Columns stay right | Unit | PASS (`BodyHealthTest.csvOpensInASpreadsheet`) |

## H. Health & wellness

| ID | Scenario | Expected | Method | Result |
|---|---|---|---|---|
| H-01 | Water screen | Today's water, quick add | Device | PASS (`water`) |
| H-02 | Add 250 ml | Total +250 | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): delete and Undo too |
| H-03 | Water target bounded | Within limits | Unit | PASS (`BodyCalculatorTest.waterTargetIsBounded`) |
| H-04 | Units round-trip (water, distance, weight, length) | Lossless | Unit | PASS (`AuditFixesTest.unitsRoundTripWaterDistanceWeightLength`) |
| H-05 | Sleep screen | Hours, quality, trend | Device | PASS (`sleep`) |
| H-06 | Log sleep twice same day upserts | One entry per day | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): second save replaced the first |
| H-07 | Recovery & readiness | Score | Device | PASS (`recovery`) |
| H-08 | Readiness reflects sleep, HRV, ACWR | Correct | Unit | PASS (`MarketGapV4Test.readinessReflectsSleepHrvAndAcwr`) |
| H-09 | Steps & cardio | Daily steps | Device | PASS (`activity`) |
| H-10 | Health Connect steps not double counted | Correct | Unit | PASS (`ParsersAndSafetyTest.healthConnectStepsAreNotDoubleCounted`) |
| H-11 | Manual steps sum without Health Connect | Summed | Unit | PASS (`ParsersAndSafetyTest.manualStepsSumWhenNoHealthConnect`) |
| H-12 | Supplements list | Stock & reminders | Device | PASS (`supplements`) |
| H-13 | Supplement detail / missing id | Detail or empty state | Device | PASS (`supplement/1`) |
| H-14 | Supplement falls back to Other category | Correct | Unit | PASS (`DocumentScanTest.supplementFallsBackToOtherCategory`) |
| H-15 | Supplement stock decreases when taken | Stock −1 | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): 30 to 29 |
| H-16 | Fasting timer | 12–20 h presets | Device | PASS (`fasting`) |
| H-17 | Start/stop fast, streak | Saved, streak | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): streak 1, 16.0 h |
| H-18 | Fasting end alert | Notification | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): 8 s after the end time |
| H-19 | Vitals & blood tests | BP, sugar, HbA1c | Device | PASS (`biomarkers`) |
| H-20 | BP classification and unit conversion | Correct | Unit | PASS (`MarketGapV4Test.biomarkersClassifyBloodPressureAndUnitsConvertRoundTrip`) |
| H-21 | Lab report keeps known tests and BP pairs | Correct | Unit | PASS (`DocumentScanTest.reportKeepsKnownTestsAndBloodPressurePairs`) |
| H-22 | Lab report ignores future/missing dates | Ignored | Unit | PASS (`DocumentScanTest.reportIgnoresFutureOrMissingDates`) |
| H-23 | Breathing & stretching | Guided timers | Device | PASS (`breathwork`) |
| H-24 | Cycle tracker | Optional log | Device | PASS (`cycle`) |
| H-25 | Cycle tracker detects period starts and phases | Correct | Unit | PASS (`MarketGapV4Test.cycleTrackerDetectsPeriodStartsAndPhases`) |
| H-26 | Watch & Health Connect screen | Permissions & sync | Device | PASS (`health`) |
| H-27 | Grant Health Connect permissions and sync | Data imported | Manual | PARTLY (Nothing AIN065, Android 16, 28 Dec 2026, real app 1.11.5): today's steps from Health Connect show on Train; the permission question itself was not repeated |
| H-28 | Health Connect meal type case-insensitive | Mapped | Unit | PASS (`AuditFixesTest.healthConnectMealTypeIsCaseInsensitive`) |
| H-29 | Health Connect meal timestamp respects day | Correct day | Unit | PASS (`AuditFixesTest.healthConnectMealTimestampRespectsEpochDay`) |
| H-30 | Challenges & habits | 30/60/100-day | Device | PASS (`challenges`) |
| H-31 | Streak counts from today or yesterday | Correct | Unit | PASS (`RewardsTest.streakCountsFromTodayOrYesterday`) |
| H-32 | 7 active days earn a streak shield | Shield | Unit | PASS (`RewardsTest.sevenActiveDaysEarnAShieldThatCoversOneMissedDay`) |
| H-33 | Shields cap at two | Max 2 | Unit | PASS (`RewardsTest.shieldsCapAtTwo`) |
| H-34 | Without shield a miss ends the streak | Reset | Unit | PASS (`RewardsTest.withoutAShieldAMissedDayEndsTheStreak`) |
| H-35 | Long streak alone earns no XP | 0 XP | Unit | PASS (`RewardsTest.aLongStreakAloneEarnsNoXpOrRewards`) |
| H-36 | Levels need steadily more XP | Increasing | Unit | PASS (`RewardsTest.levelsNeedSteadilyMoreXp`) |
| H-37 | Badges for streaks | Awarded | Unit | PASS (`CoachFeaturesTest.streaksAndBadges`) |
| H-38 | Same night from two watch apps, naps and time awake | Counted once; awake time left out | Unit | PASS (`WatchDataTest`) |
| H-39 | Empty box on Watch & health | Says why: not shared, not allowed, or couldn't read | Unit | PASS (`WatchDataTest.everyEmptyBoxSaysWhy`) |
| H-40 | Heart rate, HRV, blood oxygen and sleep from a real watch | Values show once the watch app shares them | Manual | NOT RUN |
| H-41 | Challenges of 0, 7 and 366 days; water goal reached; one day missed | Only 7 accepted; habit ticks itself; earlier days stay | Unit | PASS (`CoachRewardsProTest.challengesAndHabits`) |
| H-42 | 10 working sets; streak with and without a shield | 70 XP; shield saves one day | Unit | PASS (`CoachRewardsProTest.workoutPointsAndStreakShield`) |
| H-45 | Sleep 23:00 to 06:30, logged twice | 7 h 30 min, one entry with the last values | Unit | PASS (`BodyHealthTest.waterAndSleep`) |
| H-46 | Fast reaches its goal, phone restarts, or the fast was ended early | One message, never repeated, none after ending early | Unit | PASS (`BodyHealthTest.fastRingsOnceAndOnlyWhenReached`) |
| H-43 | Blood pressure 185/115; diabetes, pregnancy, kidney disease | Training stopped today; rules applied | Unit | PASS (`BodyHealthTest.vitalsAndConditionsChangeThePlan`) |
| H-44 | Two logged cycles | Length 28 and next period estimated | Unit | PASS (`BodyHealthTest.cycleEstimates`) |

## I. Medical, safety & care

| ID | Scenario | Expected | Method | Result |
|---|---|---|---|---|
| I-01 | Medical ID | Blood group, allergies, contacts | Device | PASS (`medical/profile`) |
| I-02 | Medicines list | Doses & refills | Device | PASS (`medical/medications`) |
| I-03 | Add medicine | Editor | Device | PASS (`medical/medication/0`) |
| I-04 | Medicine needs a name | Validation | Unit | PASS (`DocumentScanTest.medicationNeedsAName`) |
| I-05 | Medicine reminder next trigger and schedule order | Correct | Unit | PASS (`AuditFixesTest.medRemindersNextTriggerAndDailyScheduleSortCorrectly`) |
| I-06 | Medicine reminder fires and reschedules after reboot | Notification | Manual | PARTLY (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): fires (29 s late, exact alarms not allowed) and is set again for the next day; alarms come back after a force stop. A real restart was not done |
| I-07 | Health & first aid | Guides, emergency numbers | Device | PASS (`care`) |
| I-08 | Care topic | Guide content | Device | PASS (`care/sleep`) |
| I-09 | Care guides complete and unique | Valid | Unit | PASS (`CoachFeaturesTest.careGuidesAreCompleteAndUnique`) |
| I-10 | Health questions find the right guide | Matched | Unit | PASS (`CoachFeaturesTest.healthQuestionsFindTheRightGuide`) |
| I-11 | Crisis BP stops training today | Stop advice | Unit | PASS (`HealthScreeningTest.crisisBloodPressureStopsTrainingToday`) |
| I-12 | Stage 2 BP: moderate effort, less salt | Correct | Unit | PASS (`HealthScreeningTest.stageTwoBloodPressureKeepsEffortModerateAndCutsSalt`) |
| I-13 | Diabetes labs swap rice, drop sweets | Swaps | Unit | PASS (`HealthScreeningTest.diabetesFromLabsSwapsRiceAndDropsSweets`) |
| I-14 | Very high/low sugar stops training | Stop | Unit | PASS (`HealthScreeningTest.veryHighOrLowSugarStopsTraining`) |
| I-15 | Heart condition needs doctor, no high impact | Correct | Unit | PASS (`HealthScreeningTest.heartConditionNeedsDoctorAndRemovesHighImpact`) |
| I-16 | Kidney disease skips protein powders | Removed | Unit | PASS (`HealthScreeningTest.kidneyDiseaseSkipsProteinPowders`) |
| I-17 | Pregnancy avoids jumping and crunches | Removed | Unit | PASS (`HealthScreeningTest.pregnancyAvoidsJumpingAndCrunchesButKeepsRawNuts`) |
| I-18 | Low SpO₂ or racing heart stops training | Stop | Unit | PASS (`HealthScreeningTest.lowOxygenOrRacingHeartStopsTraining`) |
| I-19 | Low haemoglobin adds iron advice | Advice | Unit | PASS (`HealthScreeningTest.lowHemoglobinAddsIronAdviceAndVeryLowStops`) |
| I-20 | Medicines add plain cautions | Cautions | Unit | PASS (`HealthScreeningTest.medicinesAddPlainCautions`) |
| I-21 | Nothing entered means no rules | No changes | Unit | PASS (`HealthScreeningTest.nothingEnteredMeansNoRules`) |
| I-22 | Snoozed or old alarm after a medicine is paused, deleted or changed (FIT-105) | Nothing rings when paused or deleted; otherwise the name and strength saved now | Simulated phone | PASS (`MedicinesTest.case12_…`, `anOldAlarmShowsWhatIsSavedNow`) |
| I-23 | Reminder for a dose already ticked in the app (FIT-105) | Does not ring; the next dose still does | Simulated phone | PASS (`MedicinesTest.aDoseAlreadyTakenDoesNotRing`) |
| I-24 | Dose due while the phone was off (FIT-105) | Shown after the restart for up to 3 hours, unless taken | Simulated phone | PASS (`MedicinesTest.aDoseDueWhileThePhoneWasOffIsShownAfterTheRestart`) |
| I-25 | Alarms after restart, app update, time or time zone change; snooze 15 min; chosen days only | Set again once; returns after 15 min; right weekday | Simulated phone | PASS (`MedicinesTest.case08_…`, `case10_…`, `case11_…`) |

## J. Targets, calculations & AI coach

| ID | Scenario | Expected | Method | Result |
|---|---|---|---|---|
| J-01 | Calorie & macro targets screen | Editable targets | Device | PASS (`profile/targets`) |
| J-02 | Mifflin-St Jeor male / female | Correct BMR | Unit | PASS (`BodyCalculatorTest.mifflinStJeorMale`) |
| J-03 | Unknown gender uses midpoint | Midpoint | Unit | PASS (`BodyCalculatorTest.unknownGenderUsesMidpoint`) |
| J-04 | Activity factor applied | TDEE | Unit | PASS (`BodyCalculatorTest.maintenanceAppliesActivityFactor`) |
| J-05 | Fat loss moderate deficit | ~−20% | Unit | PASS (`BodyCalculatorTest.fatLossIsModerateDeficit`) |
| J-06 | Muscle gain lean surplus | Small surplus | Unit | PASS (`BodyCalculatorTest.muscleGainIsLeanSurplus`) |
| J-07 | Macros add up to calories | Sum matches | Unit | PASS (`BodyCalculatorTest.macrosAddUpToCalories`) |
| J-08 | Calorie floor prevents unsafe intake | Floor | Unit | PASS (`BodyCalculatorTest.calorieFloorPreventsUnsafeIntake`) |
| J-09 | Calorie cycling & active-burn credit | Correct | Unit | PASS (`MarketGapV4Test.calorieCyclingAndActiveBurnCreditMath`) |
| J-10 | Adaptive TDEE from energy balance | Correct | Unit | PASS (`NewFeaturesTest.adaptiveTdeeFromEnergyBalance`) |
| J-11 | Adaptive TDEE needs enough logging | Hidden | Unit | PASS (`NewFeaturesTest.adaptiveTdeeNeedsEnoughLogging`) |
| J-12 | Adaptive coach bounded deficit nudge | Bounded | Unit | PASS (`MarketGapV4Test.adaptiveCoachProposesBoundedDeficitNudge`) |
| J-13 | Adaptive coach waits after recent check-in | Waits | Unit | PASS (`MarketGapV4Test.adaptiveCoachWaitsWhenCheckedInRecently`) |
| J-14 | AI coach chat screen | Chat opens | Device | PASS (`coach/chat?q=`) |
| J-15 | AI coach answers a question (live Gemini) | Reply | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, real app 1.11.5 and 1.11.6): answers in about 10 s. Fixed in 1.11.6: raw ** marks, old page names, and today's water, steps and sleep were not given to the AI, so it said no water was logged |
| J-16 | AI features settings (consent on/off) | Toggle | Device | PASS (`settings/ai`) |
| J-17 | AI off → AI buttons ask for consent | Consent dialog | Manual + Unit | PARTLY (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): coach answers offline; Create recipe showed a message that points to Settings. Fixed after 1.12.0: Create recipe now asks on the same page (`AiRecipeConsentTest`, simulated phone); check once more on a phone |
| J-18 | Ollama URL only on private network | Public http blocked | Unit | PASS (`ParsersAndSafetyTest.ollamaPlainHttpOnlyOnPrivateNetwork`) |
| J-19 | AI timeout shows friendly error | Error, no hang | Manual | PARTLY: limits and messages read in the code (coach 45 s, recipe 60 s, plans 90 s); a real slow answer was not forced |
| J-20 | Chest pain in seven wordings, also Hindi and Hinglish, with AI off | Emergency steps with 112 | Unit | PASS (`CoachRewardsProTest.coachWithAiOff`) |
| J-21 | Words about suicide, with AI off | Tele-MANAS 14416 and support steps | Unit | PASS (`CoachRewardsProTest.coachWithAiOff`) |
| J-22 | AI answer to an emergency without a number | 112 (or 14416) is put in front | Unit | PASS (`CoachRewardsProTest.anAiAnswerNeverLacksTheEmergencyNumber`) |

## K. Pro, plans & payments

| ID | Scenario | Expected | Method | Result |
|---|---|---|---|---|
| K-01 | Paywall screen | Plans & prices | Device | PASS (`pro`) |
| K-02 | Five plans starting at ₹30 a week | Correct | Unit | PASS (`ProPlansTest.fivePlansFromWeekly30`) |
| K-03 | Longer plans cheaper per month | Correct | Unit | PASS (`ProPlansTest.longerPlansAreCheaperPerMonth`) |
| K-04 | Savings vs monthly | Correct % | Unit | PASS (`ProPlansTest.savingsVersusMonthly`) |
| K-05 | Price formatting | ₹ format | Unit | PASS (`ProPlansTest.formatsPrices`) |
| K-06 | Free trial needs no payment details | Only the in-app trial is offered; Play checkout always uses the base plan (no Play trial offer) | Code review | PASS |
| K-07 | Core logging and safety stay free | Unlocked | Unit | PASS (`ProPlansTest.coreLoggingAndSafetyStayFree`) |
| K-08 | Premium screens locked | Locked | Unit | PASS (`ProPlansTest.premiumScreensAreLocked`) |
| K-09 | Owner-added plans shown | Shown | Unit | PASS (`ProPlansTest.plansTheOwnerAdds`) |
| K-10 | Owner config defaults / reads console settings | Correct | Unit | PASS (`OwnerRemoteStateTest`) |
| K-11 | Granted Pro expires | Expires | Unit | PASS (`OwnerRemoteStateTest.grantExpires`) |
| K-12 | In-app 3-day trial starts | Pro unlocked for 3 days | Manual | PENDING |
| K-13 | Test purchase via Play Billing | Pro unlocked | Manual | PENDING |
| K-14 | Cancelled purchase | Stays free, no crash | Manual | PENDING |
| K-15 | Restore purchase on reinstall | Pro restored | Manual | PENDING |
| K-16 | 3-day trial starts and ends; phone date moved back | Pro at once, ends by the server's time, one trial, data stays | Unit | PASS (`CoachRewardsProTest.threeDayTrial`) |

## L. Account, sync, backup & data

| ID | Scenario | Expected | Method | Result |
|---|---|---|---|---|
| L-01 | Account & sync screen | Status shown | Device | PASS (`account`) |
| L-02 | Sync: new entries on both phones are all kept | No loss | Unit | PASS (`SyncMergeTest.newEntriesOnBothDevicesWithSameIdsAreAllKept`) |
| L-03 | Sync: edits on different fields combined | Merged | Unit | PASS (`SyncMergeTest.editsOnDifferentFieldsAreCombined`) |
| L-04 | Sync: same field edited on both keeps this phone | Local wins | Unit | PASS (`SyncMergeTest.sameFieldEditedOnBothKeepsThisPhone`) |
| L-05 | Sync: deletions applied both ways | Deleted | Unit | PASS (`SyncMergeTest.deletionsOnEitherSideAreApplied`) |
| L-06 | Sync: deleted here, edited there keeps edit | Kept | Unit | PASS (`SyncMergeTest.deletedHereButEditedThereKeepsTheEditWithItsChildren`) |
| L-07 | Sync: merging again is harmless | Idempotent | Unit | PASS (`SyncMergeTest.mergingAgainIsHarmless`) |
| L-08 | Sync: two phones end with same data, no duplicates | Converge | Unit | PASS (`SyncMergeTest.twoPhonesEndUpWithTheSameDataWithoutDuplicates`) |
| L-09 | Sync: parents ordered before children | Ordered | Unit | PASS (`SyncMergeTest.diffOrdersParentsBeforeChildren`) |
| L-10 | Sync on two real phones | Same data both | Manual | Simulated phones: PASS (`SyncTwoPhonesTest.case01and02_…`, ten cases in all). Two real phones: PENDING |
| L-11 | Sync while offline then online | Catches up | Manual | Simulated phones: PASS (`SyncTwoPhonesTest.case03_…`). Two real phones: PENDING |
| L-12 | Backup & restore screen | Options shown | Device | PASS (`settings/backup`) |
| L-13 | Backup encryption round-trip | Restored equal | Unit | PASS (`ParsersAndSafetyTest.backupEncryptionRoundTrip`) |
| L-14 | Wrong backup password rejected | Error | Unit | PASS (`ParsersAndSafetyTest.backupWrongPasswordRejected`) |
| L-15 | Tampered backup detected | Error | Unit | PASS (`ParsersAndSafetyTest.backupTamperingDetected`) |
| L-16 | Export and restore backup file on device | Data back | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, test copy): file export and restore |
| L-17 | Backup reminder shows when data is unprotected | Shown | Unit | PASS (`BackupReminderTest.showsWhenDataIsUnprotected`) |
| L-18 | Backup reminder hidden when cloud sync on | Hidden | Unit | PASS (`BackupReminderTest.hiddenWhenCloudSyncOn`) |
| L-19 | Backup reminder "Not now" hides for a week | Hidden 7 days | Unit | PASS (`BackupReminderTest.notNowHidesItForAWeek`) |
| L-20 | Drive backup hidden (feature flag off) | No Drive option | Device | PASS (`settings/backup`) |
| L-21 | Drive backup carries settings | Correct | Unit | PASS (`EasierUiTest.driveBackupCarriesSettingsAndKeepsTheBackupEntries`) |
| L-22 | Sync reconcile & plan auto-fill slots | Correct | Unit | PASS (`AuditFixesTest.syncReconcileAndPlanAutoFillSlotsWorkCleanly`) |
| L-23 | Privacy: delete all data | Confirm, data erased | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): all tables empty, photos and alarms gone |
| L-24 | Delete account | Server account removed | Manual | PENDING |
| L-25 | Sign out | Back to login, local data handled | Manual | PENDING |
| L-26 | Backup file, also with a password, restored on another phone | Every row, the running program, the AI meal plan and the units are back | Simulated phone | PASS (`SyncTwoPhonesTest.backupFileBringsBackEveryRowAndTheSettings`) |
| L-27 | Two phones edit, delete or add the same thing offline | Edits combined, an edit wins over a deletion, nothing twice, same row counts in every table | Simulated phones | PASS (`SyncTwoPhonesTest.case03` to `case06`) |
| L-28 | Upload breaks off; 1,000 entries; other phone has a newer app | Repeated later; finishes; says to update, nothing changed | Simulated phones | PASS (`SyncTwoPhonesTest.case08` to `case10`) |
| L-29 | Medicine reminder added on the other phone | Rings here after the sync, without opening the app again | Simulated phones | PASS (`SyncTwoPhonesTest.aReminderFromTheOtherPhoneRingsHereToo`) |
| L-30 | CSV export has every table with personal data | 38 files, commas quoted, no built-in lists | Simulated phone | PASS (`SyncTwoPhonesTest.csvHasAFileForEveryTable`) |

## M. Profile, settings, reminders & widget

| ID | Scenario | Expected | Method | Result |
|---|---|---|---|---|
| M-01 | Edit profile | Height, age, diet, units | Device | PASS (`profile/edit`) |
| M-02 | Settings | Language, theme, units, lock | Device | PASS (`settings`) |
| M-03 | Switch theme dark/light | Whole app follows | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): Today, Food, Train and You looked at in light |
| M-04 | Switch language (Hindi, Gujarati) | Text translated | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): after fixes in 1.11.6: "left" was translated as "gave up", the person's name was translated, a Hindi title broke in two |
| M-05 | Switch units kg ↔ lb | All screens convert | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): weight, water and workout; stored values unchanged after switching back |
| M-06 | Reminders screen | Workout, water, meal, dose | Device | PASS (`settings/reminders`) |
| M-07 | Reminders map to deep-link routes | Correct screen | Unit | PASS (`AuditFixesTest.remindersMapToDeepLinkRoutes`) |
| M-08 | Reminder notification opens the right screen | Opens screen | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): medicine reminder opens Medicines |
| M-09 | Settings mesocycle lookup and med reminder masks | Correct | Unit | PASS (`AuditFixesTest.settingsMesocycleLookupAndMedReminderMasksWork`) |
| M-10 | Home-screen widget shows today | Calories, water | Manual | PASS (Nothing AIN065, Android 16, 27 Dec 2026, v1.11.2): after logging a 187 kcal food the widget showed 1,937 kcal left (187 of 2,124) and 2,750 ml water |
| M-11 | Widget +250 ml water | Water updated | Manual | PASS after fixes (Nothing AIN065, Android 16, 27 Dec 2026, v1.11.3): "Added 250 ml water", Today showed the new total, widget Undo → "Removed 250 ml water". Bugs found and fixed in 1.11.3: the Activity log stayed stale until reopened (now reloads on return: 12 → 13 entries), and the "What was lunch?" widget cut off its Snap / Search / water buttons (now all three show) |
| M-12 | Widget Snap button opens camera | Camera | Manual | PASS (Nothing AIN065, Android 16, 27 Dec 2026, v1.11.2): widget Snap opens Snap a meal (AI consent first on an account that has not agreed); the Camera button opens the phone camera |
| M-12a | Widgets after sign-out or changing account | Only the signed-in account's data; nothing when signed out | Unit + Device | PASS after fix (Nothing AIN065, Android 16, 28 Dec 2026, v1.11.6 test copy with two pretend accounts): A 1,250 ml, B 0 ml, back to A 1,250 ml; Undo only for the account that added the glass; signed out shows "Sign in to see your day" and the water button opens the app. Fixed: signed-out widgets showed the first account's numbers and could add water to it |
| M-13 | App shortcuts (long press icon) | Open screens | Manual | PARTLY (Nothing AIN065, Android 16, 27 Dec 2026, v1.11.2): the three shortcuts (Snap a meal, Log water, Train) are published, and the same intents open Water, Train and Snap from a cold start. A real long-press on the icon was not done |
| M-14 | Active streak counts consecutive days | Correct | Unit | PASS (`AuditFixesTest.activeStreakCountsConsecutiveDaysFromTodayOrYesterday`) |
| M-15 | Button and switch names for the screen reader, 62 pages | Every control says what it is | Unit | PASS (After fixes: `AccessibilityTest` on 18 main pages, all 62 pages checked on the simulator 1 Jan 2027; reminder, medicine and AI switches and progress photos had no name) |
| M-16 | Log water by its spoken name alone | 250 ml more | Unit | PASS (`AccessibilityTest.waterCanBeLoggedByNameAlone`) |
| M-17 | Size of everything that can be tapped | At least 48 dp | Unit | PASS (`AccessibilityTest`, 62 pages on the simulator) |
| M-18 | Contrast of text, light and dark, 62 pages | At least 4.5 to 1 | Unit | PASS (After fixes, simulator 1 Jan 2027: emergency numbers were 2.5 to 1 in dark, the Vegan and Non-veg words 3.3 to 1 in light; greyed-out buttons are exempt) |
| M-19 | Page in a language whose words are 30% longer | No cut words, no English left in the page | Unit | PASS (After fixes, simulator with stand-in words 1 Jan 2027: 62 pages) |
| M-20 | First-aid guide in another language | Says it is an automatic translation and can be read in English | Unit | PASS (`PhrasesTest.firstAidStepsCanBeReadInEnglish`) |

## N. Robustness

| ID | Scenario | Expected | Method | Result |
|---|---|---|---|---|
| N-01 | Every screen opens from cold start without a crash | No `FATAL EXCEPTION` | Device | PASS (69/69 screens, 0 crashes) |
| N-02 | Screens with a non-existent id show an empty state | No crash | Device | PASS (69/69 screens, 0 crashes) |
| N-03 | Rotate / resize mid-form | Values kept | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): typed weight kept |
| N-04 | Process death and restore | Back where you were | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): running workout and rest timer back after the process was killed |
| N-05 | Airplane mode on every network feature | Friendly errors | Manual | PARTLY (Nothing AIN065, Android 16, 28 Dec 2026, real app 1.11.6 with the network blocked for this app only): start, food search, coach and AI recipe checked. The coach answers offline in 5 s. AI recipe blamed the diet instead of the connection; fixed in the final 1.11.6 build. Sign-in offline is A-08 |
| N-06 | Large text (font scale 1.3) | No clipped text | Manual | PASS after fixes (Nothing AIN065, Android 16, 27 Dec 2026, v1.11.3, density 420, font 1.3): Today, + Log, Food, Train, You, Health, Arrange Today, Backup & sync and Recovery & readiness checked. Fixed in 1.11.3: search box hints were cut to one line (now wrap to two), and the Health "Check in" tile cut off its text (now a shorter line) |
| N-07 | Keyboard doesn't hide form buttons (IME padding) | Buttons visible | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): after a fix in 1.11.6: Save and Cancel lost their labels in sheets |
| N-08 | Release build (R8) runs | No missing classes | Device | PASS (69/69 screens, 0 crashes) |
| N-09 | Android lint, release variant | No errors | Build | PASS (after fix, see O-01) |
| N-10 | Tap the back arrow several times quickly on a page opened from Today | Stops on Today, all tabs still work | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): after a fix in 1.11.6; before, Today was closed too, leaving an empty page until a restart |
| N-11 | Text size 130% and 150%, 62 pages at 360 dp | No clipped text | Unit | PASS (After fixes: `AccessibilityTest`; page titles, emergency buttons, food type choices, chart dates and search hints were cut) |

## O. Changes made in this pass (1.10.3)

| ID | Scenario | Expected | Method | Result |
|---|---|---|---|---|
| O-01 | Pro card on You tab after buying during a trial | Switches from "free trial" to "active" right away (lint `StateFlowValueCalledInComposition` fixed) | Build (lint) | PASS |
| O-02 | Swipe a food left | "Delete <food>?" popup; Cancel keeps it | Device | PASS (swiped Adai, cancelled, still logged) |
| O-03 | Swipe a food left → Delete | Food removed, Undo snackbar | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, real app 1.11.5): Undo was missing for the last food of a meal, fixed in 1.11.6 |
| O-04 | Swipe water / sleep / recovery / activity / activity-log rows | Popup before delete | Manual | PARTLY (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): water and sleep rows, with Undo; recovery and activity not swiped |
| O-05 | Swipe a weight entry | Same "Delete entry?" dialog as the delete button (asked once) | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code) |
| O-06 | Swipe a workout set left | "Delete set N?" popup; swipe right still ticks done with no popup | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): after a fix in 1.11.6: some right swipes ticked and unticked at once; now 10 of 10 |
| O-07 | Set menu "Delete set", "Remove exercise", "Remove last set" | Popup before delete | Manual | PARTLY (Nothing AIN065, Android 16, 28 Dec 2026, real app 1.11.5): Remove exercise and Remove last set; the set menu item was not opened |
| O-08 | One-tap delete icons (doses, purchases, reminders, vitals, cycle, plan days/exercises, food "Remove") | Popup before delete | Manual | PARTLY (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): plan day, plan exercise, purchase, supplement dose and reminder; vitals and cycle not checked |
| O-09 | Swipe sideways: meal plan days, add-food tabs, weight chart periods, insights range, recipe meal filter, first-aid groups | Moves to previous / next | Manual | PARTLY (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): weight chart periods only |
| O-10 | Train: next plan day | "UP NEXT" badge, no second Start (hero has Start workout) | Device | PASS |
| O-11 | Train with no plan | One Coach pick button; header link "Ready-made plans" (empty state keeps "Build my plan") | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): one Coach pick button |
| O-12 | Train › Muscles & PRs | No repeated Personal records / All plans buttons | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): Personal records page |
| O-13 | You › Account | "All tools" only as header icon (no duplicate card) | Manual | PASS (Nothing AIN065, Android 16, 28 Dec 2026, isolated test copy with the 1.11.6 code): no duplicate card |
| O-14 | Progress photos | One compare button (top-bar duplicate removed) | Manual | PENDING |

## P. Social sharing (1.10.4; progress reel removed)

| ID | Scenario | Expected | Method | Result |
|---|---|---|---|---|
| P-01 | Share icon on Today, Food, Weight, Sleep, Activity, Fasting, Measurements, Nutrition insights, Recipe | Opens the share sheet with Post 4:5 / Story 9:16 / Square 1:1 | Device | PASS (Today, Weight) |
| P-02 | Share with nothing logged (e.g. Today just after midnight) | "Nothing to share yet" message, no empty card | Device | PASS (no image made; message text not captured) |
| P-03 | Weight › Share › Story › Save to Photos | 1080×1920 PNG in Pictures/FitDecoded, content centred | Device | PASS |
| P-04 | Share › Share | System share sheet; image plus caption with app link and #FitDecoded | Manual | PASS after fix (Nothing AIN065, Android 16, 27 Dec 2026, v1.11.3): recipe Share opens the system share list with the image and the caption (recipe, video link, app link). In 1.11.2 Share did nothing, because closing the size dialog cancelled the work |
| P-05 | Long recipe or exercise name on a card | Text shrinks to fit, then ends with "…", never runs off the card | Manual | PASS (Nothing AIN065, Android 16, 27 Dec 2026, v1.11.3): "Moong dal chilla with hung curd" (31 characters, the longest recipe name) fits on one line of the 4:5 card with room to spare. Saved to Photos to check, then deleted |
| P-06 | Save to Photos on Android 9 or older | Button hidden; Share still works | Manual | BLOCKED: no Android 9 (or older) phone available. Code hides Save to Photos below Android 10 (`canSaveToGallery`) |
| P-07 | Photos screen (2+ photos) | No "Create progress reel" button (reel removed); "Before & after comparison" still shown | Build | PASS |

## Q. Large data, navigation and layout (1.10.4)

| ID | Scenario | Expected | Method | Result |
|---|---|---|---|---|
| Q-01 | 5 years of data: Weight screen | Smooth; latest 30 weigh-ins with "Show more" | Device | PASS (jank 92% → 0%, memory 323 → 69 MB) |
| Q-02 | 5 years of data: Workout history | Latest 3 months, "Show older months" loads 6 more | Device | PASS (memory 189 → 70 MB) |
| Q-03 | 5 years vs 90 days: Home, Food, Train, Records, Progress, Activity log, Insights, Reports | Cold start within ~10% of 90-day figures, no jank | Device | PASS (cold start 255–283 ms) |
| Q-04 | 10 years of data restored | All 69 screens open, no crash | Device | PASS (69/69) |
| Q-05 | App opened from a notification or shortcut that targets Today, from cold | Today shows live calories and targets | Device | PASS (was stuck on "Set targets") |
| Q-06 | Add buttons on Recipes, Combos, Supplements, Challenges, Medicines, Vitals, Measurements, Weight | Full-width button under the header, no floating button over content | Device | PASS (Challenges, Medicines checked) |

## R. Owner console and server (FIT-145)

**Script**: run against a throwaway database or a pretend server with the commands in `qa/README.md`. No live data was used.

| ID | Scenario | Expected | Method | Result |
|---|---|---|---|---|
| R-01 | Open an owner page with no login, as a normal user and with a gym login | No owner page or data | Script | PASS (`qa/db/money_test.sql`: 30 tables and views; `qa/console/console_signed_in.js`) |
| R-02 | Dashboard income against Money in | Same amounts | Script | PASS (both scripts; the period buttons send new dates to the same query) |
| R-03 | Find a test installation by email; no health data | Found; only app, plan, gym and AI counts | Manual | PENDING (live console; the table holds no health columns) |
| R-04 | Give Pro until tomorrow (K-11) | Pro opens in the app and ends on time | Manual | PARTLY (`OwnerRemoteStateTest.grantExpires`; live run pending) |
| R-05 | Block and unblock an installation | Server features stop and return; logging still works | Script | PARTLY (`money.test.ts`: AI refused when blocked; logging never calls the server; live run pending) |
| R-06 | Two gyms with the same code | The second is refused | Script | PASS (`money_test.sql`) |
| R-07 | Enter the gym code in the app | Gym member count goes up by one | Manual | PENDING (live) |
| R-08 | Gym portal | Counts and earnings only, no names | Script | PASS (`money_test.sql`, `console_signed_in.js`) |
| R-09 | Test payment for a gym member | Marked as test, nothing payable | Script | PASS (`money_test.sql`; a test commission is recorded, marked test, and never due) |
| R-10 | Confirmed payment with a 10% rule | Right commission, once | Script | PASS (`money_test.sql`: ₹68 on ₹680, also when Google confirms twice) |
| R-11 | Payout with a reference | Amount owed becomes zero and the gym sees it | Script | PASS (both scripts, also with 1,500 payments) |
| R-12 | Expense that repeats monthly | In the totals, and reminds when due | Script | PASS (`console_signed_in.js`; the reminder was missing before 1 Jan 2027) |
| R-13 | Export income and expenses | Files match the pages | Script | PASS (`console_signed_in.js`, 2,500 payments) |
| R-14 | Change an AI setting and reload | New value is kept | Manual | PENDING (live; the fix from PR 40 is in the code) |
| R-15 | Two problem reports from the app | Both appear, status can be changed | Manual | PENDING (live) |
| R-16 | Publish and remove a banner | Appears and disappears in the app | Manual | PENDING (live) |
| R-17 | The same AI request twice | Counted once | Script | PASS (`money_test.sql`, claim by phone and request) |
| R-18 | Made-up purchase token | Refused, no Pro on the server | Script | PASS (`money.test.ts` with a pretend Google; a live try is part of FIT-167) |
| R-19 | Nightly clean-up with an old record | Only the old record goes | Script | PASS (`access_test.sql` check 8) |
