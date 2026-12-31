import { ReactNode, useEffect, useState } from "react";
import { api, Case } from "./api";
import { Count, Donut } from "./Extras";

export type View = "Dashboard" | "Cases" | "Users" | "Help";

export function Shell({ view, go, role, signOut, children }: { view: View; go: (v: View) => void; role: string; signOut: () => void; children: ReactNode }) {
  const [dark, setDark] = useState(() => {
    try { const saved = localStorage.getItem("theme"); if (saved) return saved === "dark"; } catch { /* storage blocked */ }
    return matchMedia("(prefers-color-scheme: dark)").matches;
  });
  useEffect(() => {
    document.documentElement.classList.toggle("dark", dark);
    try { localStorage.setItem("theme", dark ? "dark" : "light"); } catch { /* storage blocked */ }
  }, [dark]);
  const items: View[] = role === "ADMIN" ? ["Dashboard", "Cases", "Users", "Help"] : ["Dashboard", "Cases", "Help"];
  const item = "rounded-lg bg-transparent px-3 py-2 text-left shadow-none hover:bg-[#24355c] ";
  if (!role) return (
    <main className="relative min-h-dvh">
      {children}
      <button className="plain absolute top-3 right-3" onClick={() => setDark(!dark)}>{dark ? "☀️ Light" : "🌙 Dark"}</button>
    </main>
  );
  return (
    <div className="min-h-screen md:flex">
      <aside className="flex flex-wrap items-center gap-2 bg-[#14213d] p-3 text-[#fff] md:sticky md:top-0 md:h-screen md:w-60 md:shrink-0 md:flex-col md:items-stretch md:p-4">
        <p className="mr-auto font-serif text-2xl md:mr-0 md:mb-6">Lexis<span className="text-[#d4a550]">Proof</span></p>
        {role && <nav className="flex flex-wrap gap-1 md:flex-col" aria-label="Main">
          {items.map(v => <button key={v} aria-current={view === v ? "page" : undefined} onClick={() => go(v)}
            className={item + (view === v ? "bg-[#24355c] text-[#f2cf85]" : "text-[#cbd5e1]")}>{v}</button>)}
        </nav>}
        <div className="flex gap-1 md:mt-auto md:flex-col">
          <button className={item + "text-[#cbd5e1]"} onClick={() => setDark(!dark)}>{dark ? "☀️ Light mode" : "🌙 Dark mode"}</button>
          {role && <button className={item + "text-[#cbd5e1]"} onClick={signOut}>Sign out</button>}
        </div>
        {role && <p className="hidden text-sm text-[#94a3b8] md:block">Signed in as {role.toLowerCase()}</p>}
      </aside>
      <main className="mx-auto w-full max-w-4xl space-y-6 px-4 py-8 md:px-8">
        {children}
        <p className="border-t border-slate-300 pt-4 text-center text-sm text-slate-500">Demo system. Use synthetic files only, never real case files. It assists review and does not decide authenticity, admissibility or guilt.</p>
      </main>
    </div>
  );
}

export function Dashboard({ open, all }: { open: (c: Case) => void; all: () => void }) {
  const [list, setList] = useState<Case[]>();
  const [error, setError] = useState("");
  useEffect(() => { api("/cases").then(r => r.json()).then(setList).catch(e => setError(e.message)); }, []);
  const active = list?.filter(c => c.status !== "ARCHIVED").length;
  return (
    <section className="space-y-6">
      <div className="aurora rounded-2xl p-6 text-[#fff] shadow-lg">
        <h2 className="text-3xl text-[#fff]">{new Date().getHours() < 12 ? "Good morning" : new Date().getHours() < 17 ? "Good afternoon" : "Good evening"}</h2>
        <p className="text-[#dbe2f1]">{new Date().toLocaleDateString(undefined, { weekday: "long", day: "numeric", month: "long" })}</p>
      </div>
      <p role="status" className="text-red-700">{error}</p>
      {!list && !error && <p>Loading… the server can take a minute to wake.</p>}
      {list && <>
        <dl className="grid gap-3 sm:grid-cols-3">
          {[["Total cases", list.length], ["Active", active], ["Archived", list.length - (active ?? 0)]].map(([label, n]) =>
            <div key={label} className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm"><dt className="text-slate-500">{label}</dt><dd className="font-serif text-4xl text-ink"><Count to={Number(n)} /></dd></div>)}
        </dl>
        {list.length > 0 && <div className="flex items-center gap-5 rounded-xl border border-slate-200 bg-white p-5 shadow-sm"><Donut active={active ?? 0} total={list.length} /><p>{active} of {list.length} cases are active.</p></div>}
        <h3 className="text-xl">Recent cases</h3>
        {list.length === 0 && <p>No cases yet.</p>}
        <ul className="space-y-2">{list.slice(0, 5).map(c => <li key={c.id}><button className="plain flex w-full justify-between" onClick={() => open(c)}><span>{c.title}</span><span className="text-slate-500">{new Date((c as Case & { createdAt: string }).createdAt).toLocaleDateString()}</span></button></li>)}</ul>
        <button onClick={all}>Go to cases</button>
      </>}
    </section>
  );
}

type User = { id: string; email: string; role: string };
export function Users() {
  const [list, setList] = useState<User[]>();
  const [message, setMessage] = useState("");
  const load = () => api("/admin/users").then(r => r.json()).then(setList).catch(e => setMessage(e.message));
  useEffect(() => { load(); }, []);
  return (
    <section className="space-y-3">
      <h2 className="text-3xl">Users</h2>
      <p role="status">{message || (!list && "Loading…")}</p>
      {list?.map(u => <label key={u.id} className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-slate-200 bg-white p-4">
        <span className="break-all">{u.email}</span>
        <select value={u.role} className="rounded-lg border border-slate-300 bg-white p-2" onChange={async e => {
          try { await api(`/admin/users/${u.id}`, "PATCH", { role: e.target.value }); setMessage("Saved. It applies the next time they sign in."); await load(); }
          catch (x) { setMessage((x as Error).message); }
        }}>{["ADMIN", "LAWYER", "VIEWER"].map(r => <option key={r}>{r}</option>)}</select>
      </label>)}
    </section>
  );
}

export const Help = () => (
  <section className="space-y-4">
    <h2 className="text-3xl">Help</h2>
    {[["Start a case", "Open Cases, name it and select Create case."],
      ["Add evidence", "Upload PDF, DOCX, TXT, JPG, PNG, MP3 or WAV files up to 20 MB. Processing runs in the background."],
      ["Find contradictions", "Tick Witness statement on at least two files, then open Findings and compare them. Confirm or dismiss each result."],
      ["Image checks", "They report indicators only. No result shows that an image is authentic or fake."],
      ["Slow or unreachable?", "The server sleeps when idle. Wait a minute and try again."]].map(([q, a]) =>
      <details key={q} className="rounded-xl border border-slate-200 bg-white p-4"><summary className="cursor-pointer font-semibold text-ink">{q}</summary><p className="mt-2">{a}</p></details>)}
  </section>
);
