# Today page and navigation: analysis (FIT-53)

**Record of an earlier analysis.** It describes the version and date named below, not the app today. Kept for the reasons behind the changes.

Desk and phone analysis, 27 Dec 2026, on version 1.11.0 (Nothing AIN065, Android 16), with a test account.
It answers the five questions in FIT-53 and proposes what to change. The owner decides, then each accepted change
becomes its own story.

## Summary

- The everyday actions are short: **water, a due dose and a planned workout take 1 tap**; food, a supplement and a fast
  take 2–3. Weight takes 4, one more than needed.
- **Usage data is too thin to drop any feature.** Only 3 of the 60 installs share usage, from 20 to 25 Dec, and they
  look like our own test phones. Keep every feature for now. Merge the duplicate tools listed below, and look again
  after the closed test.
- **Today is about two screens long** (the first screen plus two scrolls) at both the default display size and the
  owner's smaller one. That is down from about four screens on 23 Dec. For a new user it is still a lot: up to 8 blocks
  under the header.
- **The three ways to find things overlap.** + Log, All tools and Jump to each have their own search box with almost
  the same example text. The same page is called "All features" in two places and "All tools" in three.
- **The new look (PR 34, merged)** fixed the length of Today, the header icons and the Pro surprises. It did not fix
  the naming or the overlapping searches.

## 1. Taps for the most common actions

Taps are counted from the Today tab. Typing and the camera shutter are not counted.

| Action | Fastest way now | Taps | Other ways | Proposed |
|---|---|---|---|---|
| Add water (250 ml) | Today › Water › "+250 ml" | **1** | + › Water (2) | Keep |
| Log a food by search | + › Search food › type › Log button on the result | **3** | Food › search box › Log (3); Today big card when it says "Log lunch" (2) | Keep |
| Snap a meal (Pro) | Today big card "Snap a meal" (Pro accounts) | **1** | + › Snap a meal (2) | Keep |
| Scan a barcode (Pro) | + › Barcode | **2** | Food › meal ⋯ › Barcode (3) | Keep |
| Log weight | + › Weight › tap the field › type › Save | **4** | Shortcuts › Weight › … (4) | **3**: put the cursor in the weight field when the page opens |
| Take a due medicine | Today › Up next › Take (next due dose only) | **1** | + › "Took …" (2) | Keep |
| Take a supplement (Pro) | + › "Take …" | **2** | Supplements page (3) | Keep |
| Start today's planned workout | Today › workout tile "In your plan, tap to start" | **1** | Train › Start (2) | Keep |
| Start a workout without a plan | Train › Your exercises | **2** | + › Workout › … (3) | Keep |
| Log last night's sleep | + › Sleep › Save (times pre-filled) | **3** | Shortcuts › Sleep (if pinned) (2–3) | Keep |
| Start or end a fast | + › Start fast | **2** | Shortcuts › Fasting (3) | Keep |
| Steps | Automatic with Health Connect | **0** | + › Steps & cardio (manual, 3+) | Keep |

Only weight is worth changing. Everything else is already at or near the minimum.

## 2. Features almost nobody opens

**What the data says.** Owner console, Feature usage, all days:

- 3 installs share usage, out of 60 registered installs. The first day is 20 Dec and the last is 25 Dec.
- 51 tools were opened at least once.
- Most opened: Exercises (81 opens), Train (79), Settings (31), Food search (30), Plan builder (13), Backup (14),
  Water (12).
- Opened once, on one install: Breathing, AI recipe, Records, App guide, Vitals, Meal plan, AI coach, Barcode,
  Medicines.

**What it means.** Three installs over six days, most likely our own phones during testing, can't show what real users
ignore. Removing a feature on this data would be a guess.

**Proposal**

| Decision | Tools | Why |
|---|---|---|
| **Keep** | All 52 tools for now | Not enough data |
| **Merge** (open from UX tracker A12) | Fitness goals into Profile goals · Recovery & readiness into Health › Today · AI features into Settings › AI · Account & sync with Backup & restore | Two entries for one thing; this needs no usage data |
| **Look again** | Everything opened by fewer than 10% of sharing installs | After the 14-day closed test (12+ testers). Ask testers to turn on *Share usage analytics* |
| **Hide or remove** | None yet | — |

## 3. Is there too much on Today for a new user?

Today in the standard order, from the top:

1. Header: greeting, calories left, streak, search, ⋯
2. Week strip
3. AI credit chip
4. Main cards: next step (big), calories eaten, workout
5. Water and steps
6. Protein, carbs, fat and fibre
7. Your first week (new users, up to 14 days)
8. Your shortcuts (4 tools plus All features)
9. Up next: up to 3 rows (coach or program, Readiness, one feature "New to you")
10. Level and badges
11. Arrange this page

**Findings**

- The first screen answers "how is my day going, and what next": calories left, the big card, water and steps.
- A new user sees blocks 7 to 10 together. That is four "things to try" in a row: First week, shortcuts, Up next with
  "Try …", and rewards. The First week card already leads them step by step.
- Up next shows **Readiness with a PRO badge** to free users every day. That is a daily upsell on the main page.
- Since 1.11.0 users can hide and reorder cards themselves (FIT-185), so the default matters most for people who never
  open Arrange.

**Proposal**

- While the First week card shows, hide the "New to you" row in Up next, because the First week steps do the same job.
- Show the Readiness row to free users only once they have logged sleep or recovery, so it means something.
- Keep Level and badges, but below Up next, as it is now.

## 4. Do people understand + Log, All tools and Jump to?

| Entry | Where | What it does | Search box text |
|---|---|---|---|
| **+ Log** | Middle of the bottom bar | Log something: 4 one-tap items, 20 pages to log in, Activity log, All features | "Search, e.g. water, creatine, BP" |
| **All tools** | "All features" in Today's shortcuts and in + Log; "All tools" on the profile and on Progress | Every page in the app, grouped like the tabs, with pinning | "Search tools, e.g. creatine, sleep, PDF" |
| **Jump to** | Magnifier in every tab header | Opens any feature by name | "Any feature, e.g. water, HbA1c, recipes" |

**Findings**

- **One page, two names.** "All features" (Today, + Log) and "All tools" (page title, profile, Progress, help text).
- **Three searches look the same.** All three take "water" or "creatine" and lead to almost the same places. A user
  can't tell why there are three.
- **The magnifier on Today looks like food search.** On the Food tab the search box searches food; on Today the
  magnifier searches features.
- + Log is clear: its title is "Log", and its first section, "One tap", says what it is for.

**Proposal**

- Call it **All tools** everywhere: rename the two "All features" buttons.
- Keep + Log for logging, and make its search find only things to log. The example text should match, e.g.
  "Search what to log, e.g. water, weight, BP".
- Keep Jump to as the one way to find a feature by name. Make its example text clearly about pages:
  "Find a page, e.g. recipes, reports, settings".
- Remove the search box at the top of All tools, or make it open Jump to, so there is one feature search.

## 5. Does the new look (PR 34) solve these points?

| Point from the UX tracker | Status after PR 34 and later fixes |
|---|---|
| A1 Today too long (13 sections, 4 scrolls) | **Solved**: about 2 screens; Daily challenge moved to Challenges; Discover only for new users |
| A2 Too many header icons | **Solved**: at most 2 icons plus a labelled ⋯ |
| A5 Pro surprises | **Solved**: PRO badges everywhere |
| A4 Three levels of tabs in You | **Open**: third tab row still there |
| A9 Food chips row | **Open**: chips kept |
| A12 Duplicate tools | **Partly**: Train and Before & after merged; 4 pairs left (see section 2) |
| A13 Settings in 3 places | **Open** |
| New: naming and three searches | **Open** (section 4) |

## Proposed changes for the owner to agree

| # | Change | Size | Owner decision |
|---|---|---|---|
| 1 | Weight page: cursor in the weight field on open (4 → 3 taps) | Small | ☐ |
| 2 | Call it "All tools" everywhere | Small | ☐ |
| 3 | One feature search (Jump to); + Log searches only things to log; clearer example texts | Small | ☐ |
| 4 | Hide "New to you" in Up next while the First week card shows | Small | ☐ |
| 5 | Readiness row for free users only after sleep or recovery is logged | Small | ☐ |
| 6 | Merge the 4 duplicate tool pairs (A12) | Medium | ☐ |
| 7 | One Settings page (A13) and two tab levels in You (A4) | Large | ☐ (already in the UX tracker) |
| 8 | Look at usage again after the closed test, then decide what to hide | — | ☐ |

## Not done yet

- **Watching 5 people do three simple tasks** needs real people. It can be done together with the 5-person setup test
  in FIT-364. Suggested tasks: log a glass of water, log what you ate for lunch, find your weight trend.
