import { useEffect, useState } from "react";
import type { Session } from "@supabase/supabase-js";
import { configured, supabase } from "./supabase";
import Dashboard from "./pages/Dashboard";
import Installs from "./pages/Installs";
import Gyms from "./pages/Gyms";
import Commissions from "./pages/Commissions";
import Income from "./pages/Income";
import Expenses from "./pages/Expenses";
import Ai from "./pages/Ai";
import Settings from "./pages/Settings";

const PAGES = [
  { id: "dashboard", label: "Dashboard", el: Dashboard },
  { id: "installs", label: "Users & installs", el: Installs },
  { id: "gyms", label: "Gyms & referrals", el: Gyms },
  { id: "commissions", label: "Commissions & payouts", el: Commissions },
  { id: "income", label: "Income", el: Income },
  { id: "expenses", label: "Expenses", el: Expenses },
  { id: "ai", label: "AI usage & config", el: Ai },
  { id: "settings", label: "App settings", el: Settings },
] as const;

function usePage() {
  const read = () => location.hash.replace("#/", "") || "dashboard";
  const [page, setPage] = useState(read);
  useEffect(() => { const h = () => setPage(read()); addEventListener("hashchange", h); return () => removeEventListener("hashchange", h); }, []);
  return page;
}

export default function App() {
  const [session, setSession] = useState<Session | null | undefined>(undefined);
  const [admin, setAdmin] = useState<boolean | null>(null);
  const page = usePage();

  useEffect(() => {
    supabase.auth.getSession().then(({ data }) => setSession(data.session));
    const { data } = supabase.auth.onAuthStateChange((_e, s) => setSession(s));
    return () => data.subscription.unsubscribe();
  }, []);

  useEffect(() => {
    if (!session) { setAdmin(null); return; }
    // The very first sign-in after setup becomes the owner; afterwards this only reports whether you are one.
    supabase.rpc("claim_first_admin").then(({ data, error }) => setAdmin(!error && data === true));
  }, [session?.user.id]);

  if (!configured) return <Centered><h1>Setup needed</h1><p>Copy <code>.env.example</code> to <code>.env.local</code> and fill in your Supabase URL and anon key, then restart.</p></Centered>;
  if (session === undefined) return <Centered><p className="muted">Loading…</p></Centered>;
  if (!session) return <Login />;
  if (admin === null) return <Centered><p className="muted">Checking access…</p></Centered>;
  if (!admin) return (
    <Centered>
      <h1>Not allowed</h1>
      <p>{session.user.email} isn't the owner of this console.</p>
      <button onClick={() => supabase.auth.signOut()}>Sign out</button>
    </Centered>
  );

  const Current = (PAGES.find((p) => p.id === page) ?? PAGES[0]).el;
  return (
    <div className="shell">
      <nav className="side">
        <div className="brand">FitDecoded<span>Owner console</span></div>
        {PAGES.map((p) => <a key={p.id} href={"#/" + p.id} className={p.id === page ? "active" : ""}>{p.label}</a>)}
        <div className="side-foot">
          <div className="muted small">{session.user.email}</div>
          <button className="ghost small" onClick={() => supabase.auth.signOut()}>Sign out</button>
        </div>
      </nav>
      <main><Current /></main>
    </div>
  );
}

function Centered({ children }: { children: React.ReactNode }) {
  return <div className="centered"><div className="card narrow">{children}</div></div>;
}

function Login() {
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [msg, setMsg] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const submit = async (e: React.FormEvent) => {
    e.preventDefault(); setBusy(true); setMsg(null);
    const { error } = await supabase.auth.signInWithPassword({ email, password });
    if (error) setMsg(error.message);
    setBusy(false);
  };
  return (
    <Centered>
      <h1>FitDecoded owner console</h1>
      <p className="muted">Sign in with your FitDecoded (Supabase) account.</p>
      <form onSubmit={submit} className="stack">
        <input type="email" placeholder="Email" value={email} onChange={(e) => setEmail(e.target.value)} required autoFocus />
        <input type="password" placeholder="Password" value={password} onChange={(e) => setPassword(e.target.value)} required />
        <button disabled={busy}>{busy ? "Signing in…" : "Sign in"}</button>
        {msg && <div className="alert error">{msg}</div>}
      </form>
    </Centered>
  );
}
