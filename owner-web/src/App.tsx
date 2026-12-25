import { lazy, Suspense, useEffect, useState, type ComponentType } from "react";
import type { Session } from "@supabase/supabase-js";
import { configured, friendlyError, supabase } from "./supabase";
import { Icon, type IconName } from "./ui";
import type { Portal } from "./pages/GymPortal";
import { GymFilterProvider, GymFilterSelect } from "./gymFilter";
import { loadAttention, type Badges } from "./attention";
import { AiCredit } from "./AiCredit";

const Dashboard = lazy(() => import("./pages/Dashboard"));
const Installs = lazy(() => import("./pages/Installs"));
const Gyms = lazy(() => import("./pages/Gyms"));
const Commissions = lazy(() => import("./pages/Commissions"));
const Income = lazy(() => import("./pages/Income"));
const Expenses = lazy(() => import("./pages/Expenses"));
const Refunds = lazy(() => import("./pages/Refunds"));
const Plans = lazy(() => import("./pages/Plans"));
const Ai = lazy(() => import("./pages/Ai"));
const Settings = lazy(() => import("./pages/Settings"));
const Crashes = lazy(() => import("./pages/Crashes"));
const Issues = lazy(() => import("./pages/Issues"));
const Usage = lazy(() => import("./pages/Usage"));
const Logs = lazy(() => import("./pages/Logs"));
const Payouts = lazy(() => import("./pages/Payouts"));
const GymDetail = lazy(() => import("./pages/GymDetail"));
const GymPortal = lazy(() => import("./pages/GymPortal"));

/** Menu: plain names, a one-line hint each, and the rarely needed pages under "More (advanced)". */
const PAGES: { id: string; label: string; hint: string; el: ComponentType; icon: IconName; group: string }[] = [
  { id: "dashboard", label: "Home", hint: "To-do list and how the app is doing", el: Dashboard, icon: "dashboard", group: "Start here" },
  { id: "installs", label: "Users", hint: "Everyone who installed the app", el: Installs, icon: "users", group: "People" },
  { id: "gyms", label: "Gyms", hint: "Partner gyms and their members", el: Gyms, icon: "gym", group: "People" },
  { id: "income", label: "Money in", hint: "Every payment received", el: Income, icon: "income", group: "Money" },
  { id: "expenses", label: "Money out", hint: "Your costs, plus AI cost", el: Expenses, icon: "expenses", group: "Money" },
  { id: "payouts", label: "Pay gyms", hint: "Commission owed to gyms", el: Payouts, icon: "wallet", group: "Money" },
  { id: "plans", label: "Pro prices", hint: "What Pro costs in the app", el: Plans, icon: "star", group: "Money" },
  { id: "refunds", label: "Refund requests", hint: "Users asking for money back", el: Refunds, icon: "receipt", group: "Money" },
  { id: "issues", label: "User problems", hint: "Bugs and feedback users sent", el: Issues, icon: "bug", group: "App" },
  { id: "crashes", label: "App crashes", hint: "When the app closed by itself", el: Crashes, icon: "bug", group: "App" },
  { id: "ai", label: "AI coach", hint: "AI use, cost and limits", el: Ai, icon: "ai", group: "App" },
  { id: "usage", label: "Popular features", hint: "What people use most and least", el: Usage, icon: "activity", group: "App" },
  { id: "settings", label: "Settings", hint: "Payments, update notice, banner", el: Settings, icon: "settings", group: "App" },
  { id: "commissions", label: "Commission rules", hint: "How much each gym earns", el: Commissions, icon: "handshake", group: "More (advanced)" },
  { id: "logs", label: "Server logs", hint: "Technical: every server call", el: Logs, icon: "receipt", group: "More (advanced)" },
];
const ADVANCED = "More (advanced)";

function usePage() {
  const read = () => location.hash.replace("#/", "") || "dashboard";
  const [page, setPage] = useState(read);
  useEffect(() => { const h = () => setPage(read()); addEventListener("hashchange", h); return () => removeEventListener("hashchange", h); }, []);
  return page;
}

export default function App() {
  const [session, setSession] = useState<Session | null | undefined>(undefined);
  const [admin, setAdmin] = useState<boolean | null>(null);
  const [portal, setPortal] = useState<Portal | null>(null);
  const [recovering, setRecovering] = useState(false);
  const page = usePage();
  const [menuOpen, setMenuOpen] = useState(false);
  useEffect(() => setMenuOpen(false), [page]);
  const [badges, setBadges] = useState<Badges>({});
  const [showAdvanced, setShowAdvanced] = useState(false);

  useEffect(() => {
    supabase.auth.getSession().then(({ data }) => setSession(data.session));
    const { data } = supabase.auth.onAuthStateChange((e, s) => { setSession(s); if (e === "PASSWORD_RECOVERY") setRecovering(true); });
    return () => data.subscription.unsubscribe();
  }, []);

  useEffect(() => {
    if (!session) { setAdmin(null); setPortal(null); return; }
    // The very first sign-in after setup becomes the owner; afterwards this only reports whether you are one.
    // Anyone else may be a gym partner: gym_portal() returns their gym's summary, or null.
    (async () => {
      const { data, error } = await supabase.rpc("claim_first_admin");
      const isAdmin = !error && data === true;
      if (!isAdmin) { const g = await supabase.rpc("gym_portal"); setPortal(!g.error && g.data ? g.data as Portal : null); }
      setAdmin(isAdmin);
    })();
  }, [session?.user.id]);

  if (!configured) return <Centered><h1>Setup needed</h1><p>Copy <code>.env.example</code> to <code>.env.local</code> and fill in your Supabase URL and anon key, then restart.</p></Centered>;
  if (session === undefined) return <Centered><p className="muted">Loading…</p></Centered>;
  if (!session) return <Login />;
  if (recovering) return <SetPassword onDone={() => setRecovering(false)} />;
  if (admin === null) return <Centered><p className="muted">Checking access…</p></Centered>;
  if (!admin && portal) return <GymPortal data={portal} email={session.user.email ?? ""} />;
  if (!admin) return (
    <Centered>
      <h1>Not allowed</h1>
      <p>{session.user.email} isn't the owner of this console.</p>
      <button onClick={() => supabase.auth.signOut()}>Sign out</button>
    </Centered>
  );

  return <Console session={session} page={page} menuOpen={menuOpen} setMenuOpen={setMenuOpen} badges={badges} setBadges={setBadges}
    showAdvanced={showAdvanced} setShowAdvanced={setShowAdvanced} />;
}

function Console({ session, page, menuOpen, setMenuOpen, badges, setBadges, showAdvanced, setShowAdvanced }: {
  session: Session; page: string; menuOpen: boolean; setMenuOpen: (f: (o: boolean) => boolean) => void;
  badges: Badges; setBadges: (b: Badges) => void; showAdvanced: boolean; setShowAdvanced: (f: (o: boolean) => boolean) => void;
}) {
  // Red counts in the menu (refunds waiting, gyms to pay, new problems): refreshed whenever you change page.
  useEffect(() => { loadAttention().then((a) => setBadges(a.badges)).catch(() => {}); }, [page]);
  const gymId = page.startsWith("gym/") ? page.slice(4) : null;
  const onAdvanced = PAGES.find((p) => p.id === page)?.group === ADVANCED;
  const Current = (PAGES.find((p) => p.id === page) ?? PAGES[0]).el;
  return (
    <GymFilterProvider>
    <div className="shell">
      <nav className={"side" + (menuOpen ? " open" : "")}>
        <div className="brand">
          <div className="wordmark"><b>Fit<em>Decoded</em></b><span>Owner console</span></div>
          <AiCredit page={page} />
          <button className="ghost small menu-btn" onClick={() => setMenuOpen((o) => !o)} aria-expanded={menuOpen}>{menuOpen ? "Close" : "Menu"}</button>
        </div>
        <GymFilterSelect />
        {PAGES.filter((p) => p.group !== ADVANCED || showAdvanced || onAdvanced).map((p, i, list) => (
          <div key={p.id} style={{ display: "contents" }}>
            {(i === 0 || list[i - 1].group !== p.group) && <div className="nav-label">{p.group}</div>}
            <a href={"#/" + p.id} className={p.id === page || (gymId && p.id === "gyms") ? "active" : ""} title={p.hint}>
              <Icon name={p.icon} />
              <span className="nav-text">{p.label}<small>{p.hint}</small></span>
              {!!badges[p.id] && <span className="nav-badge" aria-label={`${badges[p.id]} waiting`}>{badges[p.id]}</span>}
            </a>
          </div>
        ))}
        {!onAdvanced && <button className="nav-more" onClick={() => setShowAdvanced((o) => !o)}>{showAdvanced ? "▴ Hide advanced pages" : "▾ More (advanced)"}</button>}
        <div className="side-foot">
          <div className="avatar">{(session.user.email ?? "?")[0].toUpperCase()}</div>
          <div className="who"><div className="small">{session.user.email}</div><div className="small muted">Owner</div></div>
          <button className="ghost small" onClick={() => supabase.auth.signOut()} title="Sign out" aria-label="Sign out" style={{ padding: 6, display: "grid" }}>
            <span style={{ width: 16, height: 16, display: "grid" }}><Icon name="logout" /></span>
          </button>
        </div>
      </nav>
      <main><Suspense fallback={<Centered><p className="muted">Loading page…</p></Centered>}>{gymId ? <GymDetail id={gymId} /> : <Current />}</Suspense></main>
    </div>
    </GymFilterProvider>
  );
}

function Centered({ children }: { children: React.ReactNode }) {
  return <div className="centered centered-photo"><div className="card narrow">{children}</div></div>;
}

function Login() {
  const [mode, setMode] = useState<"in" | "reset">("in");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [msg, setMsg] = useState<{ text: string; ok?: boolean } | null>(null);
  const [busy, setBusy] = useState(false);
  // Confirmation and reset links come back to this same website (add its address in Supabase › Auth › URL configuration).
  const back = location.origin + location.pathname;
  const submit = async (e: React.FormEvent) => {
    e.preventDefault(); setBusy(true); setMsg(null);
    if (mode === "in") {
      const { error } = await supabase.auth.signInWithPassword({ email, password });
      if (error) setMsg({ text: error.message.includes("Email not confirmed") ? "Confirm your email first: open the link we sent you." : friendlyError(error.message) });
    } else {
      const { error } = await supabase.auth.resetPasswordForEmail(email, { redirectTo: back });
      setMsg(error ? { text: friendlyError(error.message) } : { text: "If that email has an account, a reset link is on its way.", ok: true });
    }
    setBusy(false);
  };
  const title = mode === "in" ? "Welcome back" : "Reset your password";
  const hint = mode === "reset" ? "We'll email you a link to set a new password." : "Run the app from here: members, gyms, plans, payments and AI.";
  return (
    <Centered>
      <div className="login-brand wordmark"><b>Fit<em>Decoded</em></b><span>Owner console</span></div>
      <div className="login-tag">
        <p>Eat right. Train smart. <em>Decode your fitness.</em></p>
        <div className="login-pills"><span>Nutrition</span><span>Workouts</span><span>AI coach</span><span>Progress</span></div>
      </div>
      <div><h2>{title}</h2><p className="muted" style={{ margin: "4px 0 0" }}>{hint}</p></div>
      <form onSubmit={submit} className="stack">
        <input type="email" placeholder="Email" value={email} onChange={(e) => setEmail(e.target.value)} required autoFocus autoComplete="email" />
        {mode !== "reset" && <input type="password" placeholder="Password" value={password} onChange={(e) => setPassword(e.target.value)} required autoComplete="current-password" />}
        <button disabled={busy}>{busy ? "Please wait…" : mode === "in" ? "Sign in" : "Send reset link"}</button>
        {msg && <div className={"alert " + (msg.ok ? "info" : "error")}>{msg.text}</div>}
      </form>
      <div className="row small" style={{ justifyContent: "space-between" }}>
        {mode === "in" ? <a href="#" className="tap" onClick={(e) => { e.preventDefault(); setMode("reset"); setMsg(null); }}>Forgot password?</a> : <a href="#" className="tap" onClick={(e) => { e.preventDefault(); setMode("in"); setMsg(null); }}>← Back to sign in</a>}
      </div>
    </Centered>
  );
}

function SetPassword({ onDone }: { onDone: () => void }) {
  const [password, setPassword] = useState("");
  const [msg, setMsg] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const submit = async (e: React.FormEvent) => {
    e.preventDefault(); setBusy(true);
    const { error } = await supabase.auth.updateUser({ password });
    setBusy(false);
    if (error) setMsg(friendlyError(error.message)); else onDone();
  };
  return (
    <Centered>
      <h2>Choose a new password</h2>
      <form onSubmit={submit} className="stack">
        <input type="password" placeholder="New password (8+ characters)" minLength={8} value={password} onChange={(e) => setPassword(e.target.value)} required autoFocus autoComplete="new-password" />
        <button disabled={busy}>{busy ? "Saving…" : "Save password"}</button>
        {msg && <div className="alert error">{msg}</div>}
      </form>
    </Centered>
  );
}
