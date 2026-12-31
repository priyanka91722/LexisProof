import { useEffect, useState } from "react";
import { api } from "./api";

function useGet<T>(path: string) {
  const [data, setData] = useState<T>();
  const [error, setError] = useState("");
  useEffect(() => { api(path).then(r => r.json()).then(setData).catch(e => setError(e.message)); }, [path]);
  return { data, error };
}

type Fact = { id: string; kind: string; value: string; quote: string; filename: string };

/** Groups extracted names and places, so one can be followed across files. */
export function People({ caseId }: { caseId: string }) {
  const { data, error } = useGet<Fact[]>(`/cases/${caseId}/facts`);
  const [picked, setPicked] = useState("");
  const groups = new Map<string, Fact[]>();
  data?.filter(f => f.kind === "PERSON" || f.kind === "PLACE").forEach(f => {
    const key = `${f.kind === "PERSON" ? "👤" : "📍"} ${f.value.trim()}`;
    groups.set(key, [...(groups.get(key) ?? []), f]);
  });
  return (
    <section className="space-y-3">
      <p role="status">{error || (!data && "Loading…")}</p>
      {data && groups.size === 0 && <p>No people or places found yet.</p>}
      <div className="flex flex-wrap gap-2">
        {[...groups].sort((a, b) => b[1].length - a[1].length).map(([name, facts]) => {
          const files = new Set(facts.map(f => f.filename)).size;
          return <button key={name} aria-pressed={picked === name} className={picked === name ? "" : "plain"} onClick={() => setPicked(name)}>{name} · {files} {files === 1 ? "file" : "files"}</button>;
        })}
      </div>
      {groups.get(picked)?.map(f => <article key={f.id} className="bg-white p-4"><blockquote className="pl-2">{f.quote}</blockquote><p className="text-sm text-slate-500">{f.filename}</p></article>)}
      <p className="text-sm text-slate-500">Names are grouped by exact spelling. Check the sources before treating two mentions as the same person.</p>
    </section>
  );
}

type Log = { intact: boolean; entries: { at: string; action: string; detail: string; by: string; hash: string }[] };

export function Custody({ caseId }: { caseId: string }) {
  const { data, error } = useGet<Log>(`/cases/${caseId}/audit`);
  return (
    <section className="space-y-3">
      <p role="status">{error || (!data && "Checking the log…")}</p>
      {data && <p className="rounded-xl border border-slate-200 bg-white p-4 font-semibold">{data.intact ? "✅ Log hash chain checks out." : "⚠️ Log hash chain does not match. Entries may have been altered."}</p>}
      <ol className="border-l-4 border-brass">
        {data?.entries.map(e => <li key={e.hash} className="pb-4 pl-4">
          <p className="font-semibold text-ink">{e.action.replaceAll("_", " ").toLowerCase()}</p>
          <p className="text-sm">{e.detail}</p>
          <p className="text-sm text-slate-500">{new Date(e.at).toLocaleString()} by {e.by} · {e.hash.slice(0, 12)}</p>
        </li>)}
      </ol>
    </section>
  );
}
