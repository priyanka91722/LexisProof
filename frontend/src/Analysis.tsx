import { useEffect, useState } from "react";
import { api } from "./api";

type Job = { id: string; kind: string; status: string; error: string | null; filename: string };
type Clash = { id: string; quote_a: string; quote_b: string; reason: string; confidence: number; status: string; file_a: string; page_a: number | null; file_b: string; page_b: number | null };
type Event = { id: string; value: string; quote: string; date: string | null; precision: string; filename: string };
type Fact = { id: string; kind: string; value: string; quote: string; date: string | null; precision: string; filename: string; page: number | null; start_ms: number | null };

export function Analysis({ caseId, owner }: { caseId: string; owner: boolean }) {
  const [data, setData] = useState<{ jobs: Job[]; facts: Fact[]; contradictions: Clash[]; timeline: Event[] }>();
  const [error, setError] = useState("");
  const [tick, setTick] = useState(0);
  useEffect(() => {
    let timer: number, stopped = false;
    const load = async () => {
      try {
        const [jobs, facts, contradictions, timeline] = await Promise.all(["jobs", "facts", "contradictions", "timeline"].map(async p => (await api(`/cases/${caseId}/${p}`)).json()));
        if (stopped) return;
        setData({ jobs, facts, contradictions, timeline }); setError("");
      } catch (e) { if (!stopped) setError((e as Error).message); }
      if (!stopped) timer = window.setTimeout(load, 5000);
    };
    load();
    return () => { stopped = true; clearTimeout(timer); };
  }, [caseId, tick]);

  const act = async (path: string, method: string, body?: object) => {
    try { await api(path, method, body); setTick(t => t + 1); } catch (e) { setError((e as Error).message); }
  };

  return (
    <section className="space-y-2">
      <h3 className="text-xl font-semibold">Facts</h3>
      <p role="status" className="text-red-700">{error}</p>
      {!data && !error && <p>Loading…</p>}
      {data?.jobs.filter(j => j.status !== "DONE").map(j => <p key={j.id}>
        {j.filename ?? "Statements"}: {({ EXTRACT: "reading text", TRANSCRIBE: "transcribing", IMAGE: "checking image", ANALYZE: "comparing statements" } as Record<string, string>)[j.kind] ?? "finding facts"}, {j.status.toLowerCase()}. {j.error}{" "}
        {owner && j.status === "FAILED" && <button className="plain" onClick={async () => {
          try { await api(`/jobs/${j.id}/retry`, "POST"); setTick(t => t + 1); } catch (e) { setError((e as Error).message); }
        }}>Retry</button>}
      </p>)}
      <h3 className="text-xl font-semibold">Contradictions</h3>
      {owner && <button onClick={() => act(`/cases/${caseId}/analyze`, "POST")}>Compare witness statements</button>}
      {data?.contradictions.length === 0 && <p>None listed. That does not mean the statements agree.</p>}
      {data?.contradictions.map(c => <article key={c.id} className="space-y-2 bg-white p-3">
        <div className="grid gap-2 sm:grid-cols-2">
          {[[c.quote_a, c.file_a, c.page_a], [c.quote_b, c.file_b, c.page_b]].map(([quote, file, page], i) => <blockquote key={i} className="border-l-4 border-amber-400 pl-2">
            {quote}<footer className="text-sm text-slate-500">{file}{page && `, page ${page}`}</footer></blockquote>)}
        </div>
        <p>{c.reason}</p>
        <p className="text-sm text-slate-600">Model’s own confidence: {Math.round(c.confidence * 100)}%. Status: {c.status.toLowerCase()}.</p>
        {owner && <div className="flex gap-2">
          <button className="plain" onClick={() => act(`/contradictions/${c.id}`, "PATCH", { status: "CONFIRMED" })}>Confirm</button>
          <button className="plain" onClick={() => act(`/contradictions/${c.id}`, "PATCH", { status: "DISMISSED" })}>Dismiss</button>
        </div>}
      </article>)}
      <h3 className="text-xl font-semibold">Timeline</h3>
      {data?.timeline.length === 0 && <p>No events yet.</p>}
      <ol className="border-l-4 border-blue-950">
        {data?.timeline.map(t => <li key={t.id} className="pb-3 pl-3">
          <p><strong>{t.date ?? "Date unknown"}</strong>{t.precision === "APPROXIMATE" && " (approximate)"}: {t.value}</p>
          <p className="text-sm text-slate-600">“{t.quote}” in {t.filename}</p>
        </li>)}
      </ol>
      <h3 className="text-xl font-semibold">All facts</h3>
      {data?.facts.length === 0 && <p>No facts yet.</p>}
      <ul className="space-y-2">
        {data?.facts.map(f => <li key={f.id} className="bg-white p-3">
          <p><strong>{f.value}</strong> ({f.kind.toLowerCase()}){f.date && `, ${f.date}${f.precision === "APPROXIMATE" ? " (approximate)" : ""}`}</p>
          <blockquote className="border-l-4 border-slate-300 pl-2 text-slate-700">{f.quote}</blockquote>
          <p className="text-sm text-slate-500">{f.filename}{f.page && `, page ${f.page}`}{f.start_ms != null && `, at ${Math.floor(f.start_ms / 1000)} s`}</p>
        </li>)}
      </ul>
    </section>
  );
}
