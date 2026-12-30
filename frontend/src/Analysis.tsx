import { useEffect, useState } from "react";
import { api } from "./api";

type Job = { id: string; kind: string; status: string; error: string | null; filename: string };
type Fact = { id: string; kind: string; value: string; quote: string; date: string | null; precision: string; filename: string; page: number | null; start_ms: number | null };

export function Analysis({ caseId, owner }: { caseId: string; owner: boolean }) {
  const [data, setData] = useState<{ jobs: Job[]; facts: Fact[] }>();
  const [error, setError] = useState("");
  const [tick, setTick] = useState(0);
  useEffect(() => {
    let timer: number, stopped = false;
    const load = async () => {
      try {
        const [jobs, facts] = await Promise.all(["jobs", "facts"].map(async p => (await api(`/cases/${caseId}/${p}`)).json()));
        if (stopped) return;
        setData({ jobs, facts }); setError("");
      } catch (e) { if (!stopped) setError((e as Error).message); }
      if (!stopped) timer = window.setTimeout(load, 5000);
    };
    load();
    return () => { stopped = true; clearTimeout(timer); };
  }, [caseId, tick]);

  return (
    <section className="space-y-2">
      <h3 className="text-xl font-semibold">Facts</h3>
      <p role="status" className="text-red-700">{error}</p>
      {!data && !error && <p>Loading…</p>}
      {data?.jobs.filter(j => j.status !== "DONE").map(j => <p key={j.id}>
        {j.filename}: {({ EXTRACT: "reading text", TRANSCRIBE: "transcribing", IMAGE: "checking image" } as Record<string, string>)[j.kind] ?? "finding facts"}, {j.status.toLowerCase()}. {j.error}{" "}
        {owner && j.status === "FAILED" && <button className="plain" onClick={async () => {
          try { await api(`/jobs/${j.id}/retry`, "POST"); setTick(t => t + 1); } catch (e) { setError((e as Error).message); }
        }}>Retry</button>}
      </p>)}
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
