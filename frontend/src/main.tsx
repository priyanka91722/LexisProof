import { FormEvent, useCallback, useEffect, useState } from "react";
import { createRoot } from "react-dom/client";
import { api, Case, Evidence } from "./api";
import { Shell, Dashboard, Users, Help, View } from "./Shell";
import { Overview, Hero } from "./Extras";
import { Tools } from "./Tools";
import { Media } from "./Media";
import { Analysis } from "./Analysis";
import "./index.css";
import { startEffects } from "./effects";
startEffects();

/** Runs an action and tracks its busy and error state. */
function useAction() {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const run = useCallback(async (fn: () => Promise<void>) => {
    setBusy(true); setError("");
    try { await fn(); } catch (e) { setError((e as Error).message); } finally { setBusy(false); }
  }, []);
  return { busy, error, run };
}
const Status = ({ busy, error }: { busy: boolean; error: string }) => (
  <p role="status" className={error ? "text-red-700" : "text-slate-600"}>{error || (busy ? "Working… the server can take a minute to wake." : "")}</p>
);
const field = (e: FormEvent<HTMLFormElement>) => { e.preventDefault(); return Object.fromEntries(new FormData(e.currentTarget)) as Record<string, string>; };

function Login({ done }: { done: () => void }) {
  const [isNew, setNew] = useState(false);
  const a = useAction();
  return (
    <form className="mx-auto max-w-md space-y-4 rounded-2xl border border-slate-200 bg-white p-8 shadow-lg" onSubmit={e => { const f = field(e); a.run(async () => {
      const r = await (await api(isNew ? "/auth/register" : "/auth/login", "POST", f)).json();
      sessionStorage.setItem("token", r.token); done();
    }); }}>
      <h2 className="text-2xl">{isNew ? "Create your account" : "Welcome back"}</h2>
      <p className="text-slate-500">Review evidence with every finding traced to its source.</p>
      <label className="block">Email<input name="email" type="email" required /></label>
      <label className="block">Password<input name="password" type="password" minLength={8} required /></label>
      <button disabled={a.busy}>{isNew ? "Create account" : "Sign in"}</button>{" "}
      <button type="button" className="plain" onClick={() => setNew(!isNew)}>{isNew ? "I have an account" : "New here"}</button>
      <Status {...a} />
    </form>
  );
}

function Cases({ open }: { open: (c: Case) => void }) {
  const [list, setList] = useState<Case[]>();
  const [query, setQuery] = useState("");
  const a = useAction();
  const load = useCallback(() => a.run(async () => setList(await (await api("/cases")).json())), [a.run]);
  useEffect(() => { load(); }, [load]);
  return (
    <section className="space-y-4">
      <h2 className="text-3xl">Your cases</h2>
      <form className="flex gap-2" onSubmit={e => { const form = e.currentTarget, f = field(e); a.run(async () => {
        await api("/cases", "POST", f); form.reset(); await load(); }); }}>
        <input name="title" required aria-label="Case title" placeholder="Case title" />
        <button className="shrink-0" disabled={a.busy}>Create case</button>
      </form>
      <Status {...a} />
      {list?.length === 0 && <p className="rounded-xl border-2 border-dashed border-slate-300 p-8 text-center text-slate-500">No cases yet. Name your first one above.</p>}
      <input type="search" aria-label="Filter cases" placeholder="Filter by title…" value={query} onChange={e => setQuery(e.target.value)} />
      <ul className="grid gap-3 sm:grid-cols-2">
        {list?.filter(c => c.title.toLowerCase().includes(query.toLowerCase())).map(c => <li key={c.id}><button className="plain flex h-full w-full items-center justify-between gap-3 rounded-xl border-l-4 border-l-brass p-5 text-left" onClick={() => open(c)}>
          <span><span className="block font-serif text-lg">{c.title}</span><span className="text-sm font-normal text-slate-500">{c.status === "ARCHIVED" ? "Archived" : "Active"}</span></span>
          <span className="text-brass">Open →</span></button></li>)}
      </ul>
    </section>
  );
}

function CaseView({ initial, me, back }: { initial: Case; me: string; back: () => void }) {
  const [c, setCase] = useState(initial);
  const [items, setItems] = useState<Evidence[]>();
  const [checks, setChecks] = useState<Record<string, string>>({});
  const a = useAction();
  const owner = c.ownerId === me;
  const [tab, setTab] = useState("Evidence");
  const load = useCallback(() => a.run(async () => setItems(await (await api(`/cases/${c.id}/evidence`)).json())), [a.run, c.id]);
  useEffect(() => { load(); }, [load]);

  const [over, setOver] = useState(false);
  const upload = (files: File[]) => files.length && a.run(async () => {
    try {
      for (const file of files) { const data = new FormData(); data.append("file", file); await api(`/cases/${c.id}/evidence`, "POST", data); }
    } finally { setItems(await (await api(`/cases/${c.id}/evidence`)).json()); }
  });
  const download = (e: Evidence) => a.run(async () => {
    const url = URL.createObjectURL(await (await api(`/evidence/${e.id}/file`)).blob());
    const link = Object.assign(document.createElement("a"), { href: url, download: e.filename });
    link.click(); setTimeout(() => URL.revokeObjectURL(url), 60000);
  });

  return (
    <section className="space-y-4">
      <button className="plain" onClick={back}>← All cases</button>
      <h2 className="text-3xl">{c.title}{c.status === "ARCHIVED" && " (archived)"}</h2>
      <Overview caseId={c.id} />
      <nav className="flex gap-1 border-b border-slate-300" aria-label="Case sections">
        {["Evidence", "Findings", "Search and report"].map(t => <button key={t} aria-current={tab === t} onClick={() => setTab(t)}
          className={`rounded-none border-b-3 bg-transparent px-4 shadow-none hover:bg-white ${tab === t ? "border-brass text-ink" : "border-transparent text-slate-500"}`}>{t}</button>)}
      </nav>
      <div hidden={tab !== "Evidence"} className="space-y-4">
      {owner && c.status !== "ARCHIVED" && <>
        <label onDragOver={e => { e.preventDefault(); setOver(true); }} onDragLeave={() => setOver(false)}
          onDrop={e => { e.preventDefault(); setOver(false); if (!a.busy) upload([...e.dataTransfer.files]); }}
          className={`block rounded-xl border-2 border-dashed p-6 text-center font-semibold text-ink transition ${over ? "scale-[1.01] border-brass bg-amber-50" : "border-slate-300 bg-white"}`}>
          Add evidence (PDF, DOCX, TXT, JPG, PNG, MP3, WAV, up to 20 MB)
          <input type="file" multiple disabled={a.busy} accept=".pdf,.docx,.txt,.jpg,.jpeg,.png,.mp3,.wav" onChange={e => { upload([...(e.target.files ?? [])]); e.target.value = ""; }} />
          <span className="mt-2 block text-sm font-normal text-slate-500">Or drag files here.</span>
        </label>
        <form className="flex flex-wrap gap-2" onSubmit={e => { const f = field(e); a.run(async () =>
          setCase(await (await api(`/cases/${c.id}`, "PATCH", { ...f, description: c.description })).json())); }}>
          <input name="title" required aria-label="New title" defaultValue={c.title} className="max-w-xs" />
          <button className="plain">Rename</button>
          <button type="button" className="plain" onClick={() => a.run(async () =>
            setCase(await (await api(`/cases/${c.id}/archive`, "POST")).json()))}>Archive case</button>
        </form>
        <form className="flex gap-2" onSubmit={e => { const form = e.currentTarget, f = field(e); a.run(async () => {
          await api(`/cases/${c.id}/members`, "POST", f); form.reset(); }); }}>
          <input name="email" type="email" required aria-label="Email to share with" placeholder="Share with (email)" />
          <button className="plain shrink-0">Share</button>
        </form>
      </>}
      <Status {...a} />
      {items?.length === 0 && <p>No evidence in this case yet.</p>}
      <ol className="space-y-2">
        {items?.map((e, i) => <li key={e.id} className="border-l-4 border-l-brass bg-white p-5">
          <p className="font-semibold"><span aria-hidden>{["MP3", "WAV"].includes(e.type) ? "🎧" : ["JPG", "PNG"].includes(e.type) ? "🖼️" : "📄"} </span>Exhibit {i + 1}: <span className="break-all">{e.filename}</span></p>
          <p className="break-all text-sm text-slate-600">{e.type}, {Math.ceil(e.size / 1024)} KB, SHA-256 {e.sha256}</p>
          <div className="mt-2 flex flex-wrap items-center gap-2">
            <button className="plain" onClick={() => download(e)}>Download</button>
            <button className="plain" onClick={() => a.run(async () => {
              const r = await (await api(`/evidence/${e.id}/verify`, "POST")).json();
              setChecks(s => ({ ...s, [e.id]: r.match ? "Hash matches the upload." : "Hash does not match the upload." }));
            })}>Verify hash</button>
            <span role="status">{checks[e.id]}</span>
            {owner && !["JPG", "PNG"].includes(e.type) && <label className="flex items-center gap-1">
              <input type="checkbox" className="w-auto" checked={e.witnessStatement} onChange={x => { const witnessStatement = x.target.checked;
                a.run(async () => { await api(`/evidence/${e.id}`, "PATCH", { witnessStatement }); await load(); }); }} />
              Witness statement</label>}
          </div>
          <Media id={e.id} type={e.type} owner={owner} />
        </li>)}
      </ol>
      </div>
      <div hidden={tab !== "Findings"}><Analysis caseId={c.id} owner={owner} /></div>
      <div hidden={tab !== "Search and report"}><Tools caseId={c.id} /></div>
    </section>
  );
}

function App() {
  const [token, setToken] = useState(sessionStorage.getItem("token"));
  const [view, setView] = useState<View>("Dashboard");
  const [open, setOpen] = useState<Case>();
  const claims = token ? JSON.parse(atob(token.split(".")[1].replace(/-/g, "+").replace(/_/g, "/"))) as { sub: string; role: string } : undefined;
  const go = (v: View) => { setOpen(undefined); setView(v); };
  const show = (c: Case) => { setView("Cases"); setOpen(c); };
  return (
    <Shell view={view} go={go} role={claims?.role ?? ""} signOut={() => { sessionStorage.clear(); setToken(null); go("Dashboard"); }}>
      {!claims ? <div className="grid min-h-dvh lg:grid-cols-2">
          <Hero />
          <div className="flex flex-col justify-center gap-6 px-4 py-16">
            <Login done={() => setToken(sessionStorage.getItem("token"))} />
            <p className="mx-auto max-w-md text-center text-sm text-slate-500">Demo system. Use synthetic files only, never real case files. It assists review and does not decide authenticity, admissibility or guilt.</p>
          </div>
        </div>
        : view === "Dashboard" ? <Dashboard open={show} all={() => go("Cases")} />
        : view === "Users" ? <Users />
        : view === "Help" ? <Help />
        : open ? <CaseView key={open.id} initial={open} me={claims.sub} back={() => setOpen(undefined)} />
        : <Cases open={setOpen} />}
    </Shell>
  );
}
createRoot(document.getElementById("root")!).render(<App />);
