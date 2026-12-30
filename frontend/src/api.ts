const BASE = (import.meta.env.VITE_API_URL ?? "http://localhost:8080") + "/api";
export type Case = { id: string; ownerId: string; title: string; description: string | null; status: string };
export type Evidence = { id: string; filename: string; type: string; size: number; sha256: string; witnessStatement: boolean };

export async function api(path: string, method = "GET", body?: object): Promise<Response> {
  const token = sessionStorage.getItem("token");
  const form = body instanceof FormData;
  const res = await fetch(BASE + path, {
    method,
    headers: { ...(token && { Authorization: `Bearer ${token}` }), ...(body && !form && { "Content-Type": "application/json" }) },
    body: form ? body : body && JSON.stringify(body),
  }).catch(() => { throw new Error("Can’t reach the server. It may be waking up, so try again in a minute."); });
  if (res.status === 401 && token) { sessionStorage.clear(); location.reload(); }
  if (!res.ok) {
    const fallback: Record<number, string> = { 400: "Check what you entered.", 401: "Wrong email or password.", 403: "You have read-only access.",
      404: "Not found.", 409: "That isn’t allowed: the email is taken or the case is archived.", 413: "Files must be 20 MB or smaller.",
      415: "Unsupported file, or its content doesn’t match the extension." };
    throw new Error(fallback[res.status] ?? `Request failed (${res.status}).`);
  }
  return res;
}
