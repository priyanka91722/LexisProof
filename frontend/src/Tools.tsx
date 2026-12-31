import { useState } from "react";
import { api } from "./api";

type Hit = { id: string; filename: string; page: number | null; snippet: string };

export function Tools({ caseId }: { caseId: string }) {
  const [hits, setHits] = useState<Hit[]>();
  const [message, setMessage] = useState("");
  const run = async (work: () => Promise<void>) => {
    setMessage("Working…");
    try { await work(); setMessage(""); } catch (e) { setMessage((e as Error).message); }
  };
  return (
    <div className="space-y-2">
      <form className="flex gap-2" onSubmit={e => {
        e.preventDefault(); const q = String(new FormData(e.currentTarget).get("q"));
        run(async () => setHits(await (await api(`/cases/${caseId}/search?q=${encodeURIComponent(q)}`)).json()));
      }}>
        <input name="q" type="search" required aria-label="Search this case" placeholder="Search all evidence in this case" />
        <button className="shrink-0">Search</button>
      </form>
      <button className="plain" onClick={() => run(async () => {
        const url = URL.createObjectURL(await (await api(`/cases/${caseId}/report`)).blob());
        Object.assign(document.createElement("a"), { href: url, download: "case-report.pdf" }).click();
        setTimeout(() => URL.revokeObjectURL(url), 60000);
      })}>Download PDF report</button>
      <p role="status">{message}</p>
      {hits?.length === 0 && <p>Nothing matched.</p>}
      {hits?.map(h => <p key={h.id} className="bg-white p-2">{h.snippet}<span className="block text-sm text-slate-500">{h.filename}{h.page && `, page ${h.page}`}</span></p>)}
    </div>
  );
}
