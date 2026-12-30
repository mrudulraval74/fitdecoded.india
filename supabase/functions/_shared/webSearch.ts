// Internet search for typed foods that aren't in the app's list ("food_web"), through Gemini's Google Search tool.
// Pure functions, no Deno or database access, so they can be tested with plain Node (see webSearch.test.ts).
//
// Google's terms for searched answers: show them only to the person who asked, together with Google's search
// suggestions, and never keep them in a cache shared between users. So these answers skip ai_cache.

export const WEB_FEATURE = "food_web";
/** The same question without internet search. Its console switch and cache setting also apply to food_web. */
export const PLAIN_FEATURE = "food_text";

/** Google's price per search on Gemini 3 and newer: $14 per 1,000 after the free ones ("ai.web_search_usd"). */
export const DEFAULT_SEARCH_USD = 0.014;
/**
 * Lookups a month counted as free ("ai.web_search_free_lookups"). Google gives the project 5,000 free searches a
 * month; one lookup may run two or more, so this stays well below that.
 */
export const DEFAULT_FREE_LOOKUPS = 2000;

/**
 * Whether this request may search the internet. When it may not, the same question is still answered as a plain
 * estimate: a search costs far more than the answer itself, so it stops once an account's allowance is used up
 * or the month's budget is reached.
 */
export function mayUseWeb(feature: string, switchedOn: boolean, allowanceLeft: boolean, overBudget: boolean): boolean {
  return feature === WEB_FEATURE && switchedOn && allowanceLeft && !overBudget;
}

export interface WebResult { queries: number; sources: { title: string; uri: string }[]; searchHtml: string | null }

/** What a Gemini candidate says about its searches: how many ran, the websites used and Google's suggestions chip. */
export function webResult(candidate: unknown): WebResult {
  const m = ((candidate as Record<string, unknown> | null)?.groundingMetadata ?? {}) as Record<string, unknown>;
  const queries = Array.isArray(m.webSearchQueries)
    ? m.webSearchQueries.filter((q) => typeof q === "string" && q.trim()).length : 0;
  const seen = new Set<string>();
  const sources: { title: string; uri: string }[] = [];
  for (const c of Array.isArray(m.groundingChunks) ? m.groundingChunks : []) {
    const web = (c as { web?: { uri?: unknown; title?: unknown } } | null)?.web;
    if (typeof web?.uri !== "string" || !web.uri.startsWith("https://")) continue;
    const title = typeof web.title === "string" && web.title.trim() ? web.title.trim().slice(0, 80) : "Website";
    if (seen.has(title)) continue;
    seen.add(title);
    sources.push({ title, uri: web.uri });
    if (sources.length >= 5) break;
  }
  const html = (m.searchEntryPoint as { renderedContent?: unknown } | undefined)?.renderedContent;
  return { queries, sources, searchHtml: typeof html === "string" && html.length < 60_000 ? html : null };
}

/** Cost of the searches in one answer, in rupees: nothing while the month's free lookups last. */
export function searchCostInr(queries: number, lookupsThisMonth: number, freeLookups: number, usdPerSearch: number, usdInr: number): number {
  return lookupsThisMonth < freeLookups ? 0 : queries * usdPerSearch * usdInr;
}
