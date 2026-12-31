import { useEffect, useState } from "react";
import { api } from "./api";

/** Animates a number up to its real value. */
export function Count({ to }: { to: number }) {
  const [n, setN] = useState(0);
  useEffect(() => {
    if (matchMedia("(prefers-reduced-motion: reduce)").matches) { setN(to); return; }
    let frame = 0, start = performance.now();
    const step = (t: number) => { const p = Math.min(1, (t - start) / 600); setN(Math.round(to * p)); if (p < 1) frame = requestAnimationFrame(step); };
    frame = requestAnimationFrame(step);
    return () => cancelAnimationFrame(frame);
  }, [to]);
  return <>{n}</>;
}

export function Donut({ active, total }: { active: number; total: number }) {
  const percent = total ? Math.round((active / total) * 100) : 0;
  return (
    <div role="img" aria-label={`${percent}% of cases are active`} className="grid h-32 w-32 shrink-0 place-items-center rounded-full"
      style={{ background: `conic-gradient(var(--color-brass) ${percent}%, var(--color-slate-300) 0)` }}>
      <div className="grid h-24 w-24 place-items-center rounded-full bg-white text-center"><span className="font-serif text-2xl text-ink">{percent}%<span className="block font-sans text-sm text-slate-500">active</span></span></div>
    </div>
  );
}

/** Live totals for one case, refreshed while the tab is visible. */
export function Overview({ caseId }: { caseId: string }) {
  const [data, setData] = useState<{ status?: string }[][]>();
  useEffect(() => {
    let stopped = false;
    const load = () => !document.hidden && Promise.all(["evidence", "facts", "contradictions", "jobs"].map(async p => (await api(`/cases/${caseId}/${p}`)).json()))
      .then(d => { if (!stopped) setData(d); }).catch(() => { /* the panels below report errors */ });
    load();
    const timer = window.setInterval(load, 8000);
    return () => { stopped = true; clearInterval(timer); };
  }, [caseId]);
  const running = data?.[3].filter(j => j.status === "QUEUED" || j.status === "RUNNING").length ?? 0;
  const cards: [string, string, number | undefined][] = [["📁", "Evidence", data?.[0].length], ["🔎", "Facts", data?.[1].length], ["⚖️", "Contradictions", data?.[2].length], ["⏳", "Processing", data && running]];
  return (
    <dl className="grid grid-cols-2 gap-3 sm:grid-cols-4">
      {cards.map(([icon, label, n]) => <div key={label} className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
        <dt className="text-sm text-slate-500"><span aria-hidden>{icon}</span> {label}</dt>
        <dd className={`font-serif text-3xl text-ink ${label === "Processing" && running ? "animate-pulse" : ""}`}>{n === undefined ? <span className="block h-9 w-10 animate-pulse rounded bg-slate-200" /> : <Count to={n} />}</dd>
      </div>)}
    </dl>
  );
}

function Typing({ words }: { words: string[] }) {
  const [step, setStep] = useState(0);
  useEffect(() => { const t = setInterval(() => setStep(s => s + 1), 90); return () => clearInterval(t); }, []);
  // each word is typed, then held for a short pause before the next
  let left = step % words.reduce((sum, w) => sum + w.length + 18, 0);
  const word = words.find(w => { if (left < w.length + 18) return true; left -= w.length + 18; return false; }) ?? words[0];
  return <span className="text-[#f2cf85]">{word.slice(0, left + 1)}<span className="animate-pulse">|</span></span>;
}

export const Hero = () => (
  <div className="aurora flex flex-col justify-center p-8 text-[#fff] lg:px-16">
    <p className="mb-10 font-serif text-2xl">Lexis<span className="text-[#d4a550]">Proof</span></p>
    <p className="font-serif text-3xl leading-tight lg:text-5xl">Every finding, traced to its source.</p>
    <p className="mt-2 min-h-8 text-lg" aria-label="Documents, scans, audio and images">Built for <Typing words={["documents.", "scanned pages.", "audio statements.", "images."]} /></p>
    <ul className="mt-8 space-y-4 text-lg text-[#dbe2f1]">
      {["📄 Read documents, scans and audio", "⚖️ Compare witness statements side by side", "🕒 Build a timeline from sourced facts", "🔐 Check file integrity with SHA-256"].map(t => <li key={t}>{t}</li>)}
    </ul>
  </div>
);
