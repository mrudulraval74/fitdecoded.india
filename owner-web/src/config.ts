import { must, supabase } from "./supabase";

export type ConfigRow = { key: string; value: unknown; description: string | null; is_public: boolean; updated_at: string };

export async function loadConfig(): Promise<Record<string, ConfigRow>> {
  const rows = must(await supabase.from("app_config").select("key,value,description,is_public,updated_at").order("key")) as ConfigRow[];
  return Object.fromEntries(rows.map((r) => [r.key, r]));
}

/** Saves several keys at once. Changes reach the app on its next sync (app start / return to foreground). */
export async function saveConfig(values: Record<string, unknown>) {
  const rows = Object.entries(values).map(([key, value]) => ({ key, value }));
  must(await supabase.from("app_config").upsert(rows, { onConflict: "key" }));
}
