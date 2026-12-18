import { createClient } from "@supabase/supabase-js";

const url = import.meta.env.VITE_SUPABASE_URL as string | undefined;
const key = import.meta.env.VITE_SUPABASE_ANON_KEY as string | undefined;

export const configured = !!url && !!key;
export const supabase = createClient(url ?? "https://example.supabase.co", key ?? "missing");

/** Turns low-level browser and Supabase errors into a sentence the owner can act on. */
export function friendlyError(message: string): string {
  if (/failed to fetch|networkerror|load failed|fetch failed|network request failed/i.test(message))
    return "Can't reach the server. Check your internet connection and try again.";
  if (/invalid login credentials/i.test(message)) return "That email and password don't match. Try again, or reset your password.";
  if (/jwt expired|invalid jwt|refresh token/i.test(message)) return "Your session has expired. Sign out and sign in again.";
  if (/rate limit|too many requests/i.test(message)) return "Too many attempts. Wait a minute and try again.";
  return message;
}

/** Throws the Supabase error so pages can show it. */
export function must<T>(r: { data: T | null; error: { message: string } | null }): T {
  if (r.error) throw new Error(friendlyError(r.error.message));
  return r.data as T;
}
