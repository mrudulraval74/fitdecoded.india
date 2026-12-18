import { friendlyError, supabase } from "./supabase";

/** Calls an edge function as the signed-in owner and turns its error body into a readable message. */
export async function callFunction<T = Record<string, unknown>>(name: string, body: Record<string, unknown>): Promise<T> {
  const { data, error } = await supabase.functions.invoke(name, { body });
  if (error) {
    let msg = error.message;
    const ctx = (error as { context?: Response }).context;
    if (ctx && typeof ctx.json === "function") { try { msg = (await ctx.json())?.error ?? msg; } catch { /* keep message */ } }
    throw new Error(friendlyError(msg));
  }
  return data as T;
}
