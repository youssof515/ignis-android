// scan-food: meal photo -> list of visible foods with estimated grams (Mission 14, Beta).
//
// POST { image_base64, mime: "image/jpeg" } with the user's Supabase JWT in Authorization: Bearer <jwt>.
// 200 { items: [{ name, grams, confidence }], left }   items may be empty (no food seen)
// 400 bad_request · 401 unauthorized · 403 athletes_only · 403 consent_required · 405 method_not_allowed
// 413 too_large · 429 daily_limit (left: 0) · 500 not_configured · 500 server_error
// 502 ai_unavailable · 503 ai_busy · 504 timeout          (502 / 503 / 504 give the scan back)
//
// Secrets (Supabase dashboard -> Edge Functions -> Secrets):
//   GEMINI_API_KEY (required), GEMINI_MODEL (required, no default), GEMINI_THINKING_BUDGET (optional integer -1..32768).
// SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY are provided by Supabase.
// The photo is never stored or logged; logs hold only step names, status codes and durations, plus Google's short
// error reason when Gemini refuses a call (geminiErrorSummary in lib.ts).

import { createClient } from "jsr:@supabase/supabase-js@2";
import { decodeBase64 } from "jsr:@std/encoding@1/base64";
import {
  base64DecodedLength,
  geminiErrorSummary,
  geminiRequest,
  looksLikeJpeg,
  parseGeminiResponse,
  parseThinkingBudget,
  type ScanItem,
} from "./lib.ts";

const CURRENT_CONSENT_VERSION = 1;
/** Must match public.scan_daily_limit() in docs/sql/mission_14_scan.sql. */
const DAILY_LIMIT = 10;
const MAX_IMAGE_BYTES = 1.5 * 1024 * 1024;
/** base64 of the largest allowed image + room for the JSON around it. */
const MAX_BODY_CHARS = Math.ceil(MAX_IMAGE_BYTES / 3) * 4 + 1024;
const TIMEOUT_MS = 25_000;
const GEMINI_BASE = "https://generativelanguage.googleapis.com/v1beta/models";

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

/** What is logged for every step: which step, which status, how long (the Gemini error summary is the only extra). */
function logStep(step: string, status: number, startedAt: number): void {
  console.log(JSON.stringify({ fn: "scan-food", step, status, ms: Date.now() - startedAt }));
}

async function handle(req: Request, startedAt: number): Promise<Response> {
  if (req.method !== "POST") return json(405, { error: "method_not_allowed" });

  // 0) configuration: no defaults, nothing about the values is echoed or logged
  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  const geminiKey = Deno.env.get("GEMINI_API_KEY");
  const model = (Deno.env.get("GEMINI_MODEL") ?? "").trim();
  const thinkingBudget = parseThinkingBudget(Deno.env.get("GEMINI_THINKING_BUDGET"));
  if (
    !supabaseUrl || !serviceKey || !geminiKey ||
    !/^[A-Za-z0-9._-]{1,64}$/.test(model) || // empty model fails here too
    thinkingBudget === "invalid"
  ) {
    logStep("config", 500, startedAt);
    return json(500, { error: "not_configured" });
  }

  // 1) who is calling (the gateway already checked the JWT signature; getUser also checks it is a live session)
  const authHeader = req.headers.get("Authorization") ?? "";
  const jwt = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : "";
  if (!jwt) return json(401, { error: "unauthorized" });

  const admin = createClient(supabaseUrl, serviceKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data: userData, error: userError } = await admin.auth.getUser(jwt);
  const user = userData?.user;
  if (userError || !user) return json(401, { error: "unauthorized" });

  // 2) athletes only, then the consent
  const [profile, consent] = await Promise.all([
    admin.from("profiles").select("role").eq("id", user.id).maybeSingle(),
    admin.from("ai_consents").select("version").eq("user_id", user.id).maybeSingle(),
  ]);
  if (profile.error || consent.error) return json(500, { error: "server_error" });
  if (String(profile.data?.role ?? "") !== "athlete") return json(403, { error: "athletes_only" });
  if (Number(consent.data?.version ?? 0) < CURRENT_CONSENT_VERSION) return json(403, { error: "consent_required" });

  // 3) the photo
  const declared = Number(req.headers.get("Content-Length") ?? "0");
  if (Number.isFinite(declared) && declared > MAX_BODY_CHARS) return json(413, { error: "too_large" });
  let raw: string;
  try {
    raw = await req.text();
  } catch {
    return json(400, { error: "bad_request" });
  }
  if (raw.length > MAX_BODY_CHARS) return json(413, { error: "too_large" });
  let body: Record<string, unknown>;
  try {
    const parsed = JSON.parse(raw);
    if (parsed === null || typeof parsed !== "object") return json(400, { error: "bad_request" });
    body = parsed as Record<string, unknown>;
  } catch {
    return json(400, { error: "bad_request" });
  }
  const rawImage = body.image_base64;
  if (body.mime !== "image/jpeg" || typeof rawImage !== "string") {
    return json(400, { error: "bad_request" });
  }
  const imageBase64 = rawImage.replace(/\s+/g, "");
  if (imageBase64.length === 0) return json(400, { error: "bad_request" });
  if (base64DecodedLength(imageBase64) > MAX_IMAGE_BYTES) return json(413, { error: "too_large" });
  let bytes: Uint8Array;
  try {
    bytes = decodeBase64(imageBase64);
  } catch {
    return json(400, { error: "bad_request" });
  }
  if (bytes.length > MAX_IMAGE_BYTES) return json(413, { error: "too_large" });
  if (!looksLikeJpeg(bytes)) return json(400, { error: "bad_request" });

  // 4) count the scan (atomic, raises at the limit)
  const consumed = await admin.rpc("consume_scan", { p_user: user.id, p_limit: DAILY_LIMIT });
  if (consumed.error) {
    if ((consumed.error.message ?? "").startsWith("daily_limit")) {
      return json(429, { error: "daily_limit", left: 0 });
    }
    return json(500, { error: "server_error" });
  }
  const left = typeof consumed.data === "number" ? consumed.data : 0;

  // 5) ask Gemini (the key goes in a header, never in the URL)
  const geminiStarted = Date.now();
  let items: ScanItem[] | null = null;
  let failure: "timeout" | "ai_busy" | "ai_unavailable" | null = null;
  try {
    const remaining = Math.max(1_000, TIMEOUT_MS - (Date.now() - startedAt));
    const response = await fetch(`${GEMINI_BASE}/${model}:generateContent`, {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-goog-api-key": geminiKey },
      body: JSON.stringify(geminiRequest(imageBase64, thinkingBudget)),
      signal: AbortSignal.timeout(remaining),
    });
    logStep("gemini", response.status, geminiStarted);
    if (!response.ok) {
      // Google's error never goes to the app; a short summary goes to our logs so a bad key / model /
      // thinking budget can be told apart (they all answer 400).
      const reason = geminiErrorSummary(await response.json().catch(() => null));
      console.log(JSON.stringify({ fn: "scan-food", step: "gemini_error", status: response.status, reason }));
      failure = response.status === 429 ? "ai_busy" : "ai_unavailable";
    } else {
      items = parseGeminiResponse(await response.json());
      if (items === null) failure = "ai_unavailable";
    }
  } catch (e) {
    const timedOut = e instanceof DOMException && (e.name === "TimeoutError" || e.name === "AbortError");
    failure = timedOut ? "timeout" : "ai_unavailable";
    logStep("gemini", timedOut ? 504 : 502, geminiStarted);
  }

  // 6) Gemini failed after the scan was counted: give the scan back
  if (failure !== null || items === null) {
    const refund = await admin.rpc("refund_scan", { p_user: user.id });
    logStep("refund", refund.error ? 500 : 200, geminiStarted);
    if (failure === "timeout") return json(504, { error: "timeout" });
    if (failure === "ai_busy") return json(503, { error: "ai_busy" });
    return json(502, { error: "ai_unavailable" });
  }

  return json(200, { items, left });
}

Deno.serve(async (req: Request) => {
  const startedAt = Date.now();
  let response: Response;
  try {
    response = await handle(req, startedAt);
  } catch {
    response = json(500, { error: "server_error" });
  }
  logStep("done", response.status, startedAt);
  return response;
});
