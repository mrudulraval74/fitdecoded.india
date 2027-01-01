import { ReactNode, useCallback, useEffect, useState } from "react";
import { friendlyError } from "./supabase";

export const inr = (n: number | string | null | undefined, digits = 0) => {
  const v = Number(n ?? 0);
  return (v < 0 ? "−₹" : "₹") + Math.abs(v).toLocaleString("en-IN", { minimumFractionDigits: digits, maximumFractionDigits: digits });
};
export const date = (s: string | null | undefined) => (s ? new Date(s).toLocaleDateString("en-IN", { day: "2-digit", month: "short", year: "numeric" }) : "—");
export const dateTime = (s: string | null | undefined) =>
  s ? new Date(s).toLocaleString("en-IN", { day: "2-digit", month: "short", hour: "2-digit", minute: "2-digit" }) : "—";
export const isoDay = (d: Date) => d.toISOString().slice(0, 10);
export const daysAgo = (n: number) => { const d = new Date(); d.setDate(d.getDate() - n); return isoDay(d); };

/** Loads data with an async function; reload() re-runs it. */
export function useLoad<T>(fn: () => Promise<T>, deps: unknown[] = []) {
  const [data, setData] = useState<T | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const reload = useCallback(() => {
    setLoading(true);
    fn().then((d) => { setData(d); setError(null); }).catch((e) => setError(friendlyError(String(e.message ?? e)))).finally(() => setLoading(false));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, deps);
  useEffect(reload, [reload]);
  return { data, error, loading, reload };
}

/** The app's own hero photos, one per area of the console (copies; the app's files are untouched). */
const HEROES: [RegExp, string, string][] = [
  [/^dashboard$/, "hero_home_today", "Overview"],
  [/^installs/, "hero_profile_identity", "People"],
  [/^(gyms|gym\/|payouts|commissions)/, "hero_train_workout", "Partners"],
  [/^(income|plans|refunds)/, "hero_progress_transform", "Money"],
  [/^expenses/, "hero_fasting_habits", "Money"],
  [/^(ai|usage)/, "hero_coach_ai", "App"],
  [/^(logs|crashes|issues)/, "hero_health_wellness", "App health"],
  [/^settings/, "hero_onboarding_setup", "App"],
];
export function heroFor(page: string): { img: string; label: string } {
  const hit = HEROES.find(([re]) => re.test(page));
  return { img: `/heroes/${hit?.[1] ?? "hero_home_today"}.webp`, label: hit?.[2] ?? "FitDecoded" };
}

export function Page({ title, sub, actions, children, heroImage, heroLabel, help }: {
  title: string; sub?: ReactNode; actions?: ReactNode; children: ReactNode; heroImage?: string; heroLabel?: string;
  /** Plain-language "what is this page for / what do I do here", shown in a box the owner can hide. */
  help?: { what: ReactNode; steps?: ReactNode[] };
}) {
  const page = location.hash.replace("#/", "") || "dashboard";
  const hero = heroImage ? { img: heroImage, label: heroLabel ?? "FitDecoded" } : heroFor(page);
  // The dashboard puts its photo behind the profit headline instead.
  const photo = page !== "dashboard";
  return (
    <div className="page">
      <div className={"page-head" + (photo ? " page-hero" : "") + (heroImage ? " page-hero-custom" : "")} style={photo ? { backgroundImage: `url(${hero.img})` } : undefined}>
        <div>
          {photo && <div className="eyebrow">{hero.label}</div>}
          <h1>{title}</h1>{sub && <div className="sub">{sub}</div>}
        </div>
        <div className="row">{actions}</div>
      </div>
      {help && <HelpBox id={page.split("/")[0]} {...help} />}
      {children}
    </div>
  );
}

/** "What is this page for?" box. Hiding it is remembered on this computer; a small link brings it back. */
function HelpBox({ id, what, steps }: { id: string; what: ReactNode; steps?: ReactNode[] }) {
  const key = "help-hidden:" + id;
  const [hidden, setHidden] = useState(() => localStorage.getItem(key) === "1");
  const set = (h: boolean) => { setHidden(h); h ? localStorage.setItem(key, "1") : localStorage.removeItem(key); };
  if (hidden) return <div><button className="link-btn small" onClick={() => set(false)}>ⓘ What is this page for?</button></div>;
  return (
    <div className="helpbox">
      <div className="helpbox-text">
        <b>What is this page for?</b>
        <div>{what}</div>
        {steps && steps.length > 0 && <ul>{steps.map((st, i) => <li key={i}>{st}</li>)}</ul>}
      </div>
      <button className="ghost small" onClick={() => set(true)}>Got it, hide</button>
    </div>
  );
}

export function Status({ error, loading }: { error: string | null; loading: boolean }) {
  if (error) return <div className="alert error">{error}</div>;
  if (loading) return <div className="loading"><span className="spinner" />Loading…</div>;
  return null;
}

export function Stat({ label, value, sub, tone, icon, iconTone, spark, sparkColor }: {
  label: string; value: ReactNode; sub?: ReactNode; tone?: "good" | "bad"; icon?: IconName; iconTone?: "good" | "bad" | "warn";
  /** Daily values for a small trend line under the number. */
  spark?: number[]; sparkColor?: string;
}) {
  return (
    <div className="stat">
      <div className="stat-top">
        <div className="stat-label">{label}</div>
        {icon && <div className={"stat-icon " + (iconTone ?? "")}><Icon name={icon} /></div>}
      </div>
      <div className={"stat-value " + (tone ?? "")}>{value}</div>
      {sub && <div className="stat-sub">{sub}</div>}
      {spark && spark.length > 1 && <Sparkline values={spark} color={sparkColor ?? "var(--series-1)"} />}
    </div>
  );
}

/** Tiny trend line with a soft fill; decorative (the number above carries the value). */
export function Sparkline({ values, color }: { values: number[]; color: string }) {
  const W = 200, H = 34, max = Math.max(...values), min = Math.min(...values), span = max - min || 1;
  const pts = values.map((v, i) => [(i / (values.length - 1)) * W, H - 3 - ((v - min) / span) * (H - 6)]);
  const line = pts.map(([x, y], i) => `${i ? "L" : "M"}${x.toFixed(1)},${y.toFixed(1)}`).join(" ");
  const id = "sg" + Math.abs(values.reduce((a, v, i) => a + v * (i + 1), 0)).toFixed(0) + values.length;
  return (
    <svg className="spark" viewBox={`0 0 ${W} ${H}`} preserveAspectRatio="none" aria-hidden="true">
      <defs><linearGradient id={id} x1="0" x2="0" y1="0" y2="1"><stop offset="0" stopColor={color} stopOpacity=".28" /><stop offset="1" stopColor={color} stopOpacity="0" /></linearGradient></defs>
      <path d={`${line} L${W},${H} L0,${H} Z`} fill={`url(#${id})`} />
      <path d={line} fill="none" stroke={color} strokeWidth="2" vectorEffect="non-scaling-stroke" strokeLinejoin="round" strokeLinecap="round" />
    </svg>
  );
}

/** A row of joined buttons for picking one option, e.g. a date range. */
export function Segmented<T extends string | number>({ value, options, onChange, label }: {
  value: T; options: { value: T; label: string }[]; onChange: (v: T) => void; label: string;
}) {
  return (
    <div className="segmented" role="radiogroup" aria-label={label}>
      {options.map((o) => (
        <button key={String(o.value)} role="radio" aria-checked={o.value === value} className={o.value === value ? "on" : ""} onClick={() => onChange(o.value)}>{o.label}</button>
      ))}
    </div>
  );
}

/** Ranked rows with a proportional bar and share of the total. */
export function BarList({ rows, fmt, color = "var(--series-1)" }: { rows: [string, number][]; fmt: (n: number) => string; color?: string }) {
  const total = rows.reduce((a, [, v]) => a + v, 0) || 1;
  const max = Math.max(...rows.map(([, v]) => v), 1);
  return (
    <div className="barlist">
      {rows.map(([k, v]) => (
        <div key={k} className="barlist-row">
          <div className="barlist-bar" style={{ width: `${(v / max) * 100}%`, background: color }} />
          <span className="barlist-name">{k.replace(/_/g, " ")}</span>
          <span className="barlist-val">{fmt(v)} <span className="muted">· {Math.round((v / total) * 100)}%</span></span>
        </div>
      ))}
    </div>
  );
}

export function Modal({ title, onClose, children }: { title: string; onClose: () => void; children: ReactNode }) {
  useEffect(() => {
    const k = (e: KeyboardEvent) => e.key === "Escape" && onClose();
    window.addEventListener("keydown", k);
    return () => window.removeEventListener("keydown", k);
  }, [onClose]);
  return (
    <div className="modal-bg" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <div className="modal" role="dialog" aria-label={title}>
        <div className="modal-head"><h2>{title}</h2><button className="ghost" onClick={onClose} aria-label="Close">✕</button></div>
        {children}
      </div>
    </div>
  );
}

export function Field({ label, hint, children }: { label: string; hint?: string; children: ReactNode }) {
  return (
    <label className="field">
      <span>{label}</span>
      {children}
      {hint && <small className="muted">{hint}</small>}
    </label>
  );
}

export function Badge({ children, tone }: { children: ReactNode; tone?: "good" | "warn" | "bad" | "info" }) {
  return <span className={"badge " + (tone ?? "")}>{children}</span>;
}

/** Runs an async action with a busy flag and shows errors with alert(). */
export function useAction() {
  const [busy, setBusy] = useState(false);
  const run = async (fn: () => Promise<unknown>) => {
    setBusy(true);
    try { await fn(); return true; } catch (e) { alert(String((e as Error).message ?? e)); return false; } finally { setBusy(false); }
  };
  return { busy, run };
}

export function downloadCsv(name: string, rows: Record<string, unknown>[]) {
  if (!rows.length) return;
  const cols = Object.keys(rows[0]);
  const esc = (v: unknown) => { const s = v == null ? "" : typeof v === "object" ? JSON.stringify(v) : typeof v === "string" && /^[=+\-@]/.test(v) ? "'" + v /* a spreadsheet must not run it as a formula */ : String(v); return /[",\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s; };
  const csv = [cols.join(","), ...rows.map((r) => cols.map((c) => esc(r[c])).join(","))].join("\n");
  const a = document.createElement("a");
  a.href = URL.createObjectURL(new Blob([csv], { type: "text/csv" }));
  a.download = name; a.click();
}

/** Simple line icons (24×24, stroke = currentColor). */
const ICONS = {
  dashboard: "M3 13h8V3H3zM13 21h8v-8h-8zM3 21h8v-6H3zM13 11h8V3h-8z",
  users: "M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM22 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75",
  gym: "M6.5 6.5v11M17.5 6.5v11M3 9v6M21 9v6M6.5 12h11",
  handshake: "M12 1v22M17 5H9.5a3.5 3.5 0 0 0 0 7h5a3.5 3.5 0 0 1 0 7H6",
  income: "M3 17l6-6 4 4 8-8M14 7h7v7",
  expenses: "M3 7l6 6 4-4 8 8M14 17h7v-7",
  ai: "M12 3l1.9 5.1L19 10l-5.1 1.9L12 17l-1.9-5.1L5 10l5.1-1.9zM19 15l.9 2.1L22 18l-2.1.9L19 21l-.9-2.1L16 18l2.1-.9z",
  bug: "M8 2l1.9 1.9M16 2l-1.9 1.9M9 7.1V6a3 3 0 0 1 6 0v1.1M12 20c-3.3 0-6-2.7-6-6v-3a4 4 0 0 1 4-4h4a4 4 0 0 1 4 4v3c0 3.3-2.7 6-6 6zM12 20v-9M6 13H2M22 13h-4M6.5 8.5L3 6M17.5 8.5L21 6M6.5 17.5L3 20M17.5 17.5L21 20",
  settings: "M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z",
  wallet: "M20 12V8H6a2 2 0 0 1 0-4h12v4M4 6v12a2 2 0 0 0 2 2h14v-4M18 12a2 2 0 0 0 0 4h4v-4z",
  receipt: "M4 2v20l3-2 3 2 3-2 3 2 3-2 2 2V2l-2 2-3-2-3 2-3-2-3 2-3-2zM8 8h8M8 12h8M8 16h5",
  profit: "M12 2v20M17 7l-5-5-5 5",
  download: "M12 3v12M7 10l5 5 5-5M5 21h14",
  activity: "M22 12h-4l-3 9L9 3l-3 9H2",
  star: "M12 2l3.1 6.3 6.9 1-5 4.9 1.2 6.8L12 17.8 5.8 21l1.2-6.8-5-4.9 6.9-1z",
  link: "M10 13a5 5 0 0 0 7.5.5l3-3a5 5 0 0 0-7-7l-1.7 1.7M14 11a5 5 0 0 0-7.5-.5l-3 3a5 5 0 0 0 7 7l1.7-1.7",
  logout: "M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4M16 17l5-5-5-5M21 12H9",
} as const;
export type IconName = keyof typeof ICONS;
export function Icon({ name }: { name: IconName }) {
  return (
    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d={ICONS[name]} />
    </svg>
  );
}
