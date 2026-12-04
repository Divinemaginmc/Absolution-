// MAGIN X - HD images (FLUX.1 on NVIDIA NIM) for signed-in users.
//
// The NVIDIA key stays here (secret NVIDIA_API_KEY), never in the APK. Every call needs a MAGIN X
// session token (mxs_..., from Google sign-in) and spends one of the account's 25 HD images per day
// (checked in the database by mx_hd_take). The app falls back to the normal free image engine when
// this returns an error.
//
// POST { token, prompt, aspect: "square" | "portrait" | "landscape", fast?: boolean }
//   -> { ok: true, b64, model, left } or { ok: false, error }

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { ...cors, "Content-Type": "application/json" } });
}

const SIZES: Record<string, [number, number]> = {
  square: [1024, 1024],
  portrait: [768, 1344],
  landscape: [1344, 768],
};

async function nim(model: string, prompt: string, w: number, h: number, steps: number, key: string, budgetMs: number) {
  const body: Record<string, unknown> = { prompt, width: w, height: h, steps };
  if (model === "flux.1-dev") { body.mode = "base"; body.cfg_scale = 3.5; }
  // NVCF-POLL-SECONDS: answer 202 after 5 s instead of holding the socket while queued, then we poll.
  const auth = { Authorization: `Bearer ${key}`, Accept: "application/json", "NVCF-POLL-SECONDS": "5" };
  const deadline = Date.now() + budgetMs;
  const left = () => Math.max(1000, deadline - Date.now());
  // NIM schemas differ per model and reject unknown fields (422 extra_forbidden):
  // drop whatever it names and retry, so a schema change never breaks HD images.
  for (let attempt = 0; attempt < 4; attempt++) {
    let r = await fetch(`https://ai.api.nvidia.com/v1/genai/black-forest-labs/${model}`, {
      method: "POST",
      headers: { ...auth, "Content-Type": "application/json" },
      body: JSON.stringify(body),
      signal: AbortSignal.timeout(left()),
    });
    // Busy GPUs answer 202 + NVCF-REQID: poll until the image is ready.
    while (r.status === 202 && Date.now() < deadline) {
      const rid = r.headers.get("nvcf-reqid") ?? "";
      await r.body?.cancel();
      if (!rid) break;
      await new Promise((ok) => setTimeout(ok, 1500));
      r = await fetch(`https://api.nvcf.nvidia.com/v2/nvcf/pexec/status/${rid}`, { headers: auth, signal: AbortSignal.timeout(left()) });
    }
    if (r.status === 202) return { ok: false, status: 504, text: "still rendering" };
    if (r.status === 422) {
      const text = await r.text();
      let extra: string[] = [];
      try {
        const d = JSON.parse(text)?.detail;
        if (Array.isArray(d)) extra = d.filter((x) => x?.type === "extra_forbidden").map((x) => String(x?.loc?.[x.loc.length - 1] ?? ""));
      } catch (_) { /* not JSON */ }
      extra = extra.filter((k) => k && k !== "prompt" && k in body);
      if (!extra.length) return { ok: false, status: 422, text: text.slice(0, 300) };
      for (const k of extra) delete body[k];
      continue;
    }
    if (!r.ok) return { ok: false, status: r.status, text: (await r.text()).slice(0, 300) };
    const j = await r.json();
    const b64 = j?.artifacts?.[0]?.base64 ?? j?.image ?? "";
    const reason = j?.artifacts?.[0]?.finishReason ?? "";
    if (!b64 || (reason && reason !== "SUCCESS")) return { ok: false, status: 422, text: `finish ${reason || "empty"}` };
    return { ok: true, b64 };
  }
  return { ok: false, status: 422, text: "schema mismatch" };
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return json({ ok: false, error: "POST only" }, 405);

  let token = "", prompt = "", aspect = "square", fast = false;
  try {
    const b = await req.json();
    token = String(b?.token ?? "");
    prompt = String(b?.prompt ?? "").trim().slice(0, 2000);
    aspect = String(b?.aspect ?? "square");
    fast = Boolean(b?.fast);
  } catch (_) {
    return json({ ok: false, error: "Bad request" }, 400);
  }
  if (!prompt) return json({ ok: false, error: "Describe the image." }, 400);

  const nvKey = Deno.env.get("NVIDIA_API_KEY") ?? "";
  if (!nvKey) return json({ ok: false, error: "HD images are not switched on." }, 503);

  const url = Deno.env.get("SUPABASE_URL") ?? "";
  const key = Deno.env.get("SUPABASE_ANON_KEY") || req.headers.get("apikey") || "";
  const q = await fetch(`${url}/rest/v1/rpc/mx_hd_take`, {
    method: "POST",
    headers: { apikey: key, "Content-Type": "application/json" },
    body: JSON.stringify({ p_secret: Deno.env.get("MX_FN_SECRET") ?? "", p_tok: token }),
  });
  const quota = q.ok ? await q.json() : { ok: false, error: "Account server is busy." };
  if (!quota?.ok) return json({ ok: false, error: quota?.error ?? "Not allowed" }, 403);

  const [w, h] = SIZES[aspect] ?? SIZES.square;
  // Edge functions get ~150 s: dev (best quality) first, schnell (seconds) as the safety net.
  const plan: Array<[string, number, number, number, number]> = fast
    ? [["flux.1-schnell", w, h, 4, 50_000], ["flux.1-dev", w, h, 20, 80_000]]
    : [["flux.1-dev", w, h, 24, 85_000], ["flux.1-schnell", w, h, 4, 45_000]];
  let last = "";
  for (const [model, ww, hh, steps, budget] of plan) {
    try {
      const r = await nim(model, prompt, ww, hh, steps, nvKey, budget);
      if (r.ok) return json({ ok: true, b64: r.b64, model: `FLUX.1 ${model.split("-")[1]}`, left: quota.left });
      last = `${model}: ${r.status} ${r.text}`;
    } catch (e) {
      last = `${model}: ${String(e).slice(0, 200)}`;
    }
  }
  return json({ ok: false, error: "HD engine is busy right now.", detail: last }, 502);
});
