import { must, supabase } from "./supabase";

export type ConfigRow = { key: string; value: unknown; description: string | null; is_public: boolean; updated_at: string };

export async function loadConfig(): Promise<Record<string, ConfigRow>> {
  const rows = must(await supabase.from("app_config").select("key,value,description,is_public,updated_at").order("key")) as ConfigRow[];
  return Object.fromEntries(rows.map((r) => [r.key, r]));
}

/**
 * Saves several settings at once. Changes reach the app on its next sync (app start / return to foreground).
 * Keys listed in [privateKeys] stay on the server (never sent to the app); other keys keep the visibility they have.
 *
 * The two groups are saved separately: in one bulk upsert every row gets the same columns, so a row without
 * is_public would be sent as null and the database would refuse the whole save.
 */
export async function saveConfig(values: Record<string, unknown>, privateKeys: string[] = []) {
  const entries = Object.entries(values);
  const privateRows = entries.filter(([key]) => privateKeys.includes(key)).map(([key, value]) => ({ key, value, is_public: false }));
  const otherRows = entries.filter(([key]) => !privateKeys.includes(key)).map(([key, value]) => ({ key, value }));
  if (privateRows.length) must(await supabase.from("app_config").upsert(privateRows, { onConflict: "key" }));
  if (otherRows.length) must(await supabase.from("app_config").upsert(otherRows, { onConflict: "key" }));
}
