# Sign-up and setup analysis (FIT-51)

**Record of an earlier analysis.** It describes the version and date named below, not the app today. Kept for the reasons behind the changes.

Date: 26 Dec 2026. Build: 1.10.20 (54) plus the FIT-202 start pages. Phone: Nothing AIN065, Android 16.

This is a desk review: the flow was walked through on the phone with a new account, the code was read, and the FIT-52 test results were used. The task also asks for **5 people who don't know the app** and a comparison with 2–3 other fitness apps. Those parts are still open (see "Still to do"). Each question below has a **proposed** decision for the owner to agree or change.

## The flow today

| # | Page | Required | Optional |
|---|---|---|---|
| 0 | Welcome (new): Get started / Sign in, what you get, language | — | language |
| 1 | Email sign-up, then "Confirm your email" | email, password ×2, opening the email link | — |
| 2 | Privacy consent | 2 ticks | Restore from Google Drive |
| 3 | Step 1 About you | name, date of birth, height, current weight | units, gender, target weight |
| 4 | Step 2 Training | at least one goal | experience and fitness level (preset), training notes |
| 5 | Step 3 Health check | conditions (or "None of these") | other conditions, injuries, medicines, vitals |
| 6 | Step 4 Nutrition | diet (preset to Vegetarian) | allergies and food preferences |
| 7 | Step 5 Targets | — (review) | 30-day challenge, evening reminder, gym code; free trial when offered |

The real minimum is **about 9 answers and 7 taps of Continue**, plus leaving the app to confirm the email.

## Findings and proposed decisions

### 1. Sign-in is needed before anything can be tried. Should people be able to look around first?

* **Evidence:** every account's data is kept separately on the phone, sync and the free trial are tied to the account, and the consent record is stored against the account. Letting people in without an account would need a guest space and moving its data across later. That's a large change with the most risk in the data layer.
* The new welcome page (FIT-202) now shows what the app does ("What you get", Private, No ads) **before** sign-in, which answers most of "what is this?".
* **Proposed decision: KEEP** sign-in first for launch. Look again after the closed test, using the installs vs signed-in numbers (see "Still to do").

### 2. How long do the setup steps take, and which questions could move to later?

* **Evidence:** on the test run, with every value typed in, the five steps needed 9 required answers. The slow parts were the date picker (year scrolling; the text entry mode is quicker) and the health check list (15 options).
* Already optional and folded away: training notes, allergies, vitals, medicines.
* Questions that could move to later without hurting the first targets: **training experience and fitness level** (only used for workout plans, which the user creates later), and the **gym code** (also in Settings).
* **Proposed decision: CHANGE (small).** Move experience and fitness level into the "Generate with AI" plan flow, where they matter; keep everything else. New story needed if agreed.

### 3. Is it clear which questions are optional?

* **Evidence:** every optional field says "(optional)" in its label, and optional groups are folded behind a "(optional)" header. Continue stays off until the required answers are given, and a message above it names the missing field (A-16 pass).
* One gap: step 2's experience and fitness level have a preset answer, so it isn't clear whether they need attention.
* **Proposed decision: KEEP.** If question 2's change is agreed, the gap goes away.

### 4. Email confirmation: risk of wrong addresses, and does password reset work?

* **Finding: confirmation is ON in production**, not off as the task assumed (seen on 26 Dec: new sign-ups had to confirm). The app handles it: a "Confirm your email" page with a resend timer, and "I've confirmed: sign in" (A-04 pass).
* With confirmation on, a mistyped address can't become a stuck account: it is never confirmed. The new inline check (A-05) also catches addresses without a domain before anything is sent.
* Password reset: the request works and Supabase records the email as sent (A-10 pass). Whether it **arrives** depends on the email sender: the built-in Supabase sender allows only a few emails an hour, which is too few for a launch.
* **Proposed decision: KEEP confirmation on**, and **set up a custom SMTP sender** (the Brevo DNS records already exist on veriqontechnologies.in) before the closed test. Then run A-11 (reset link opens the app) by hand.

### 5. Is the health check understood by someone without medical knowledge?

* **Evidence:** the list uses everyday words ("Heart condition", "Dizziness or fainting", "Diabetes / high sugar"), explains why it asks ("So we never suggest a workout or meal that isn't safe for you"), and offers "None of these". The note at the bottom says it is a safety filter, not a diagnosis.
* Possible stumbling points for a lay person: "PCOS / PCOD", "Gout / high uric acid" and "Osteoporosis" have no explanation, and nothing says that an answer can be changed later.
* **Proposed decision: KEEP**, with one small change: add "You can change these later in Health" under the list. Confirm with the 5-person test.

## Owner decisions (27 Dec 2026)

All five proposals were agreed (comment on FIT-51). What was done:

| # | Decision | Status |
|---|---|---|
| 1 | Keep sign-in first | Nothing to change; look again with closed test numbers |
| 2 | Move experience and fitness level into "Generate with AI": ask once, save, preselect nothing | FIT-375 |
| 3 | Keep the optional labels | Nothing to change; decision 2 closes the gap |
| 4 | Keep email confirmation on, send through Brevo | FIT-158. The owner confirmed on 28 Dec that password reset and sign-up emails arrive |
| 5 | "You can change these later in Health" under the list, and short explanations of PCOS / PCOD, gout and osteoporosis | FIT-376 |

The gym link wording ("This phone is linked to …") went out in 1.10.21 for setup, and Settings now says the same.

## Other observations

* **Gym link is per phone, not per account.** A new account on a phone that was already linked to a gym shows "✓ Linked to MP Fiteness" at step 5. That's on purpose: the server ties the gym code to the install, so a new account can't reopen the code window. The owner may want it worded as "This phone is linked to …".
* **Bugs found and fixed while testing** (all in the next build): FIT-360 (first sign-in after idle hung 2 minutes and said "No internet"), FIT-361 (turning on App lock locked the app at once), FIT-362 (age over 100 message).

## Still to do (needs the owner)

1. Run setup with **5 people who don't know the app**; note where they stop or ask, and time each step.
2. Compare the steps with 2–3 popular fitness apps.
3. In the owner console, compare **installs** with **signed-in users** once the closed test has users.
4. ~~Agree or change the decisions above.~~ Done, see "Owner decisions".
