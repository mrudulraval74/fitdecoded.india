# Owner console and server: risks before real payments

Version 1.0, 1 January 2027 (FIT-144). Checked on a copy of the database and a pretend server, not on live data.

## Answers in short

| Question | Answer | Decision |
|---|---|---|
| 1. Can a gym or a normal user reach owner pages or tables? | No. All 30 tables and views were tried with no login, a normal login and a gym login. | No change. The check runs with `qa/db/run.sh`. |
| 2. Do the amounts agree everywhere? | The rules agree, but five display faults were found and fixed (below). | Fixed in this work. |
| 3. What does the server cost? | About ₹2,340 a month for Supabase up to 10,000 active users; AI is the part that grows. | Use the Supabase Pro plan from launch day. |
| 4. What if the server stops for a day? | Logging, plans, reminders, reports and Pro keep working. AI, sign-in, sync and gym codes wait. | No change. |
| 5. Who hears about crashes or a budget alert? | Only the console shows them, unless the alert email is set up. Budget alerts can be emailed; crashes cannot. | Owner looks at Home daily and sets up the alert email. |
| 6. Is a second login with fewer rights needed? | Not for launch. The accountant can use the exported income and expense files. | Later, if someone else works in the console. |
| 7. How are refunds handled without the app button? | Users ask Google Play or write to support. The owner refunds on the Refunds or Money in page. | Keep. See refunds below. |

## Who can reach what

| Data | No login | Normal user | Gym login | Owner | Server |
|---|---|---|---|---|---|
| Payments, commissions, payouts, expenses | No | No | Own gym's totals, through the portal only | Read and change | Read and change |
| Installations, usage, AI use, crashes, problem reports | No | No | Count of own members, no names | Read; some changes | Read and change |
| Gyms, commission rules | No | No | Own gym name, code and rule | Read and change | Read |
| Settings (`app_config`) | No | Only settings the app needs | Only settings the app needs | Read and change | Read |
| Owner list, change history | No | No | No | Owner | No |
| Cloud backup file | No | Own file only | Own file only | No | No |
| Payout, dashboard and AI summary actions | No | No | No | Yes | No |

## Worked example

One day: a gym member buys Yearly, another person buys Monthly. The gym earns 10% of what is left after Google's fee.

| Step | Amount |
|---|---|
| Customers paid: ₹599 + ₹79 | ₹678.00 |
| Google Play fee, 15%: ₹89.85 + ₹11.85 | − ₹101.70 |
| Net income | ₹576.30 |
| Gym commission: 10% of ₹509.15 | − ₹50.92 |
| Hosting bill entered that day | − ₹100.00 |
| AI cost that day | − ₹5.50 |
| **Profit on Home** | **₹419.88** |

- Gym portal and Pay gyms both show ₹50.92 due. After the payout they show ₹0 due and ₹50.92 paid, with the reference.
- A test payment of ₹599 on the same day changes none of these amounts.
- **Refund before the payout:** the payment leaves income and the commission is cancelled.
- **Refund after the payout:** the payment leaves income, but the ₹50.92 already sent to the gym stays as a cost. Pay gyms opens
  on last month for this reason: most refunds have happened by then. If it still happens, agree with the gym to take it off the next payout.

## Faults found and fixed

1. The server returns at most 1,000 rows per request. Past that, Money in, Pay gyms, the gym page, the "one gym" view of Home and
   the AI part of Money out would have shown too little, and a gym would have been paid too little. They now read every row.
2. "Paid" on the Gyms and Installs pages counted test money.
3. AI cost used ₹84 a dollar. On 1 January 2027 a dollar was [₹93.58](https://tradingeconomics.com/india/currency), so cost and
   budget alerts were about 10% too low. The rate becomes ₹94. Change it under AI when the dollar moves by more than ₹3.
4. A bill marked monthly or yearly never reminded anyone. Home now lists it when it is due.
5. A note starting with "=" could run as a formula in the exported spreadsheet. It is now plain text.

Points 2 and 3 need the migration `20270101000000_console_money_fixes.sql` on the live database.

## Monthly cost at three sizes

Assumptions: 1 in 10 active users pays, a paying user brings ₹79 a month, 5 server calls a day on 10 days, 1 dollar = ₹93.58.
"AI at most" means every person uses their whole allowance (₹40 paid; all free and trial users together at most ₹500).

| Active users | Supabase | AI at most | Total cost | Income after 15% fee | Left in the worst case |
|---|---|---|---|---|---|
| 100 | ₹2,340 | ₹850 | ₹3,190 | ₹672 | − ₹2,518 |
| 1,000 | ₹2,340 | ₹4,500 | ₹6,840 | ₹6,715 | − ₹125 |
| 10,000 | ₹2,807 (next larger computer) | ₹40,500 | ₹43,307 | ₹67,150 | ₹23,843 |

- Supabase Pro is $25 a month and includes 100,000 monthly users, 8 GB database, 250 GB traffic and 2 million function calls.
  At 10,000 users the app makes about 500,000 calls. Source: [Supabase prices](https://supabase.com/pricing.md).
- The free Supabase plan stops a project after one week without use and has a 500 MB database. Don't launch on it.
- AI prices checked: gemini-3.1-flash-lite $0.25 in and $1.50 out, gemini-3.5-flash-lite $0.30 and $2.50, per million tokens, the
  same as in our settings. gemini-3.5-flash could not be checked. Source: [Google prices](https://aistudio.google.com/docs/pricing).
- Google Play takes 15% of a subscription in India today. A new rate of 10% plus 5% for Google's billing is announced for the
  [rest of the world](https://support.google.com/googleplay/android-developer/answer/16954621) on 30 September 2027; that page does not name India. With Google's billing the total stays 15%.
- A Yearly buyer brings ₹599 × 85% ÷ 12 = ₹42.43 a month, and may use ₹40 of AI. After a 10% gym commission that is a loss of
  about ₹1.80 a month for someone who uses all of it. Normal use is far lower. Watch the AI page in the first month.
- GST and income tax are not in any of these numbers. Ask an accountant who pays GST on Play sales before the first payout.

## When the server is down

| Works | Waits or fails, with what the user sees |
|---|---|
| Food, water, workouts, weight, medicines, reminders, reports, backup to a file | AI answers: the phone's own food and plan tools take over |
| Pro that is already active (kept on the phone and by Google Play) | Sign-in and new accounts: "can't reach the server" |
| Buying Pro through Google Play; the report to the server is sent later | Cloud sync: tries again later, nothing is lost |
| | Gym codes, server free trial, problem reports: error, the user tries again |

## Who hears about a problem

- **AI budget:** one alert at 70%, 90% and 100% each month, on Home in the console at once. By email too, only if the Brevo key
  and the alert address are set (AI page). Neither could be checked from here.
- **Crashes:** counted on Home for the last 7 days. Nobody gets an email. Play Console sends its own crash alerts, so turn those on.
- **Refund requests, problem reports, gyms to pay, bills due:** on Home.

## Left for the owner

1. Put the live project on Supabase Pro before launch.
2. Set the alert email and the Brevo key, and turn on crash alerts in Play Console.
3. Ask the accountant about GST.
4. Live console checks R-03, R-04, R-05, R-07, R-14, R-15 and R-16 with test data.
