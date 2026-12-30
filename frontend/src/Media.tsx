import { useState } from "react";
import { api } from "./api";

type Segment = { id: string; start_ms: number; original_text: string; edited_text: string | null };
type Check = { result: string; indicators: string[]; metadata: string; hasEla: boolean; limitations: string };
const time = (ms: number) => `${Math.floor(ms / 60000)}:${String(Math.floor(ms / 1000) % 60).padStart(2, "0")}`;

export function Media({ id, type, owner }: { id: string; type: string; owner: boolean }) {
  const [segments, setSegments] = useState<Segment[]>();
  const [check, setCheck] = useState<Check & { ela?: string }>();
  const [message, setMessage] = useState("");
  const audio = type === "MP3" || type === "WAV";
  if (!audio && type !== "JPG" && type !== "PNG") return null;

  const open = async () => {
    setMessage("Loading…");
    try {
      if (audio) {
        const list: Segment[] = await (await api(`/evidence/${id}/segments`)).json();
        setSegments(list); setMessage(list.length ? "" : "No transcript yet. Check the job status below.");
      } else {
        const c: Check = await (await api(`/evidence/${id}/image-check`)).json();
        const ela = c.hasEla ? URL.createObjectURL(await (await api(`/evidence/${id}/ela`)).blob()) : undefined;
        setCheck({ ...c, ela }); setMessage("");
      }
    } catch (e) { setMessage((e as Error).message === "Not found." ? "Not ready yet. Check the job status below." : (e as Error).message); }
  };

  return (
    <div className="mt-2 space-y-2">
      <button className="plain" onClick={open}>{audio ? "Show transcript" : "Show image checks"}</button>
      <p role="status">{message}</p>
      {segments?.map(s => <form key={s.id} className="space-y-1" onSubmit={async e => {
        e.preventDefault();
        try { await api(`/segments/${s.id}`, "PATCH", { text: new FormData(e.currentTarget).get("text") }); setMessage("Saved. Facts are being redone."); }
        catch (x) { setMessage((x as Error).message); }
      }}>
        <label>At {time(s.start_ms)}<textarea name="text" rows={3} readOnly={!owner} defaultValue={s.edited_text ?? s.original_text} /></label>
        <details><summary>Original machine output</summary>{s.original_text}</details>
        {owner && <button className="plain">Save correction</button>}
      </form>)}
      {check && <div className="space-y-2">
        <p><strong>Result: {check.result}</strong></p>
        <ul className="list-disc pl-5">{check.indicators.map(i => <li key={i}>{i}</li>)}</ul>
        <p className="text-sm">{check.limitations}</p>
        {check.ela && <img src={check.ela} alt="Error level analysis: brighter areas changed more when recompressed" className="max-w-full" />}
        <details><summary>Metadata</summary><pre className="overflow-x-auto text-xs">{JSON.stringify(JSON.parse(check.metadata), null, 2)}</pre></details>
      </div>}
    </div>
  );
}
