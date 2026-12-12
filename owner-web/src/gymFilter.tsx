import { createContext, ReactNode, useContext, useEffect, useState } from "react";
import { supabase } from "./supabase";

/** "all" = every user, "direct" = users without a gym, otherwise a gym id. */
export type GymFilter = "all" | "direct" | string;
export type GymLite = { id: string; name: string };

const Ctx = createContext<{ filter: GymFilter; setFilter: (f: GymFilter) => void; gyms: GymLite[]; label: string }>({
  filter: "all", setFilter: () => {}, gyms: [], label: "All users",
});

export function GymFilterProvider({ children }: { children: ReactNode }) {
  const [filter, setF] = useState<GymFilter>(() => localStorage.getItem("gymFilter") || "all");
  const [gyms, setGyms] = useState<GymLite[]>([]);
  useEffect(() => { supabase.from("gyms").select("id,name").order("name").then(({ data }) => setGyms((data as GymLite[]) ?? [])); }, []);
  const setFilter = (f: GymFilter) => { localStorage.setItem("gymFilter", f); setF(f); };
  const label = filter === "all" ? "All users" : filter === "direct" ? "Direct users (no gym)" : gyms.find((g) => g.id === filter)?.name ?? "Gym";
  return <Ctx.Provider value={{ filter, setFilter, gyms, label }}>{children}</Ctx.Provider>;
}

export const useGymFilter = () => useContext(Ctx);

/** Adds the gym condition to a Supabase query on a table with a gym_id column. */
export function byGym<Q>(q: Q, filter: GymFilter): Q {
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  const x = q as any;
  if (filter === "direct") return x.is("gym_id", null);
  if (filter !== "all") return x.eq("gym_id", filter);
  return q;
}

/** The selector shown in the sidebar. */
export function GymFilterSelect() {
  const { filter, setFilter, gyms } = useGymFilter();
  return (
    <label className="gym-filter">
      <span>Showing</span>
      <select value={filter} onChange={(e) => setFilter(e.target.value)} aria-label="Filter by gym">
        <option value="all">All users</option>
        <option value="direct">Direct users (no gym)</option>
        {gyms.length > 0 && <optgroup label="Gyms">{gyms.map((g) => <option key={g.id} value={g.id}>🏋 {g.name}</option>)}</optgroup>}
      </select>
    </label>
  );
}
