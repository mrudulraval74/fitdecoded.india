// Run with: node --test supabase/functions/_shared/allowance.test.ts   (Node 22.6+ strips the types)
import { test } from "node:test";
import assert from "node:assert/strict";
import {
  amountsFrom, decide, DEFAULT_AMOUNTS, isLeftoverTestPro, monthStart, nextMonthStart, stopMessage, summary, tierOf, underFreeCeiling,
  usePremium, weekStart, windowFor, type AccountState,
} from "./allowance.ts";

const DAY = 86_400_000;
// 20 Dec 2026, 12:00 IST (a Sunday) = 06:30 UTC
const NOW = Date.UTC(2026, 11, 20, 6, 30);
const none: AccountState = { paidUntil: null, paidPlan: null, trialUntil: null, trialDays: 3 };

test("amounts default and accept console overrides", () => {
  assert.deepEqual(amountsFrom(undefined), DEFAULT_AMOUNTS);
  assert.deepEqual(amountsFrom({ trial: 2, paid: 60, free: "x", weekly: -1 }), { trial: 2, free: 5, weekly: 10, paid: 60 });
});

test("tier: paid beats trial beats free; weekly plan is its own tier", () => {
  assert.equal(tierOf(none, NOW), "free");
  assert.equal(tierOf({ ...none, trialUntil: NOW + DAY }, NOW), "trial");
  assert.equal(tierOf({ ...none, trialUntil: NOW - 1 }, NOW), "free");
  assert.equal(tierOf({ ...none, trialUntil: NOW + DAY, paidUntil: NOW + DAY, paidPlan: "yearly" }, NOW), "paid");
  assert.equal(tierOf({ ...none, paidUntil: NOW + DAY, paidPlan: "weekly" }, NOW), "weekly");
  assert.equal(tierOf({ ...none, paidUntil: NOW - 1, paidPlan: "monthly" }, NOW), "free");
});

test("India-time month and week boundaries", () => {
  assert.equal(new Date(monthStart(NOW)).toISOString(), "2026-11-30T18:30:00.000Z"); // 1 Dec 00:00 IST
  assert.equal(new Date(nextMonthStart(NOW)).toISOString(), "2026-12-31T18:30:00.000Z"); // 1 Jan 00:00 IST
  assert.equal(new Date(weekStart(NOW)).toISOString(), "2026-12-13T18:30:00.000Z"); // Mon 14 Dec 00:00 IST
  // Just after midnight IST on 1 Jan is already the new month.
  const jan1 = Date.UTC(2026, 11, 31, 18, 31);
  assert.equal(monthStart(jan1), Date.UTC(2026, 11, 31, 18, 30));
  // Monday 00:00 IST starts a new week.
  const mon = Date.UTC(2026, 11, 20, 18, 30);
  assert.equal(weekStart(mon), mon);
});

test("windows: trial counts from trial start without reset; paid and free monthly; weekly weekly", () => {
  const trial = windowFor({ ...none, trialUntil: NOW + DAY }, DEFAULT_AMOUNTS, NOW);
  assert.equal(trial.limitInr, 3); assert.equal(trial.since, NOW + DAY - 3 * DAY); assert.equal(trial.resetsAt, null);
  const yearly = windowFor({ ...none, paidUntil: NOW + 300 * DAY, paidPlan: "yearly" }, DEFAULT_AMOUNTS, NOW);
  assert.equal(yearly.limitInr, 40, "yearly gets ₹40 a month, not ₹480 at once"); assert.equal(yearly.period, "month");
  const weekly = windowFor({ ...none, paidUntil: NOW + DAY, paidPlan: "weekly" }, DEFAULT_AMOUNTS, NOW);
  assert.equal(weekly.limitInr, 10); assert.equal(weekly.resetsAt! - weekly.since, 7 * DAY);
  assert.equal(windowFor(none, DEFAULT_AMOUNTS, NOW).limitInr, 5);
});

test("running out: paid users go cheap, trial and free users stop", () => {
  const paid = windowFor({ ...none, paidUntil: NOW + DAY, paidPlan: "monthly" }, DEFAULT_AMOUNTS, NOW);
  assert.deepEqual(decide(paid, 12.5), { action: "full", leftInr: 27.5, spentInr: 12.5 });
  assert.deepEqual(decide(paid, 40), { action: "cheap", leftInr: 0, spentInr: 40 });
  assert.equal(decide(windowFor({ ...none, paidUntil: NOW + DAY, paidPlan: "weekly" }, DEFAULT_AMOUNTS, NOW), 11).action, "cheap");
  assert.equal(decide(windowFor(none, DEFAULT_AMOUNTS, NOW), 5.01).action, "stop");
  assert.equal(decide(windowFor({ ...none, trialUntil: NOW + DAY }, DEFAULT_AMOUNTS, NOW), 3).action, "stop");
});

test("premium model only for paid users with allowance, listed features, and not over budget", () => {
  const paid = windowFor({ ...none, paidUntil: NOW + DAY, paidPlan: "monthly" }, DEFAULT_AMOUNTS, NOW);
  const trial = windowFor({ ...none, trialUntil: NOW + DAY }, DEFAULT_AMOUNTS, NOW);
  const premium = ["food_photo", "workout_plan"];
  assert.equal(usePremium(paid, decide(paid, 1), "food_photo", premium, false), true);
  assert.equal(usePremium(paid, decide(paid, 1), "coach", premium, false), false);
  assert.equal(usePremium(paid, decide(paid, 40), "food_photo", premium, false), false);
  assert.equal(usePremium(paid, decide(paid, 1), "food_photo", premium, true), false);
  assert.equal(usePremium(trial, decide(trial, 0), "food_photo", premium, false), false);
});

test("free/trial monthly ceiling never holds back paid users", () => {
  assert.equal(underFreeCeiling("free", 499, 500), true);
  assert.equal(underFreeCeiling("trial", 500, 500), false);
  assert.equal(underFreeCeiling("paid", 10_000, 500), true);
  assert.equal(underFreeCeiling("weekly", 10_000, 500), true);
  assert.equal(underFreeCeiling("free", 10_000, 0), true, "0 = no ceiling");
});

test("messages and summary for the app", () => {
  const free = windowFor(none, DEFAULT_AMOUNTS, NOW);
  assert.match(stopMessage(free), /1 Jan/);
  assert.match(stopMessage(windowFor({ ...none, trialUntil: NOW + DAY }, DEFAULT_AMOUNTS, NOW)), /free trial/);
  const s = summary(free, decide(free, 1.234));
  assert.equal(s.left_inr, 3.77); assert.equal(s.tier, "free"); assert.equal(s.period, "month"); assert.equal(s.cheap_mode, false);
  assert.equal(s.spent_inr, 1.23);
  const u = summary(free, decide(free, 1.234), { requests: 4, inputTokens: 1200, outputTokens: 300 });
  assert.equal(u.requests, 4); assert.equal(u.input_tokens, 1200); assert.equal(u.output_tokens, 300);
});


test("an ended trial gets the free allowance, not the paid one", () => {
  const w = windowFor({ ...none, trialUntil: NOW - 1 }, DEFAULT_AMOUNTS, NOW);
  assert.equal(w.tier, "free"); assert.equal(w.limitInr, 5);
});

test("a leftover test purchase stops counting as paid; real purchases always count", () => {
  const t = { device_id: "a", provider: "test" }, real = { device_id: "a", provider: "google_play" };
  assert.equal(isLeftoverTestPro("a", [t], false, true), true, "test mode switched off");
  assert.equal(isLeftoverTestPro("a", [t], true, false), true, "no longer a tester");
  assert.equal(isLeftoverTestPro("a", [t], true, true), false, "still testing");
  assert.equal(isLeftoverTestPro("a", [t, real], false, false), false);
  assert.equal(isLeftoverTestPro("a", [], false, false), false, "nothing known: keep Pro");
  assert.equal(isLeftoverTestPro("b", [t], false, false), false, "another install's payment");
});
