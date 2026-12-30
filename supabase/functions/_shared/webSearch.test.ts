// Run with: node --test supabase/functions/_shared/webSearch.test.ts   (Node 22.6+ strips the types)
import { test } from "node:test";
import assert from "node:assert/strict";
import { mayUseWeb, searchCostInr, webResult } from "./webSearch.ts";

test("only food_web searches, and only with allowance and budget left", () => {
  assert.equal(mayUseWeb("food_web", true, true, false), true);
  assert.equal(mayUseWeb("food_text", true, true, false), false);
  assert.equal(mayUseWeb("food_web", false, true, false), false);
  assert.equal(mayUseWeb("food_web", true, false, false), false);
  assert.equal(mayUseWeb("food_web", true, true, true), false);
});

test("reads queries, distinct sources and the suggestions chip", () => {
  const r = webResult({ groundingMetadata: {
    webSearchQueries: ["mamra calories", " "],
    searchEntryPoint: { renderedContent: "<div>chip</div>" },
    groundingChunks: [
      { web: { uri: "https://a.example/1", title: "tarladalal.com" } }, { web: { uri: "https://a.example/2", title: "tarladalal.com" } },
      { web: { uri: "javascript:alert(1)", title: "bad" } }, { web: { uri: "https://b.example" } }, null,
    ],
  } });
  assert.equal(r.queries, 1);
  assert.deepEqual(r.sources.map((s) => s.title), ["tarladalal.com", "Website"]);
  assert.equal(r.searchHtml, "<div>chip</div>");
});

test("an answer without a search has no sources", () => {
  assert.deepEqual(webResult({}), { queries: 0, sources: [], searchHtml: null });
  assert.deepEqual(webResult(undefined), { queries: 0, sources: [], searchHtml: null });
});

test("searches are free up to the monthly lookups, then cost per query", () => {
  assert.equal(searchCostInr(2, 1999, 2000, 0.014, 84), 0);
  assert.ok(Math.abs(searchCostInr(2, 2000, 2000, 0.014, 84) - 2.352) < 1e-9);
});
