# scan-food (Edge Function)

Meal photo → visible foods with estimated grams, via Google Gemini. Mission 14 (Beta).
The Gemini key lives only in this function's secrets. The app, the repo and `local.properties` never contain it.

Apply `docs/sql/mission_14_scan.sql` first (it creates `ai_consents`, `scan_usage`, `consume_scan`, `refund_scan`, …).

## 1. Secrets (once)

Dashboard (recommended, nothing ends up in a shell history):
Project → Edge Functions → Secrets → Add new secret:

- `GEMINI_API_KEY`: your Google AI Studio key (required)
- `GEMINI_MODEL`: the model name, for example `gemini-2.5-flash` (required, there is no default: without it every call answers 500 `not_configured`). Changing it needs no redeploy.
- `GEMINI_THINKING_BUDGET`: optional integer (-1 = dynamic, 0 = off where the model allows it, up to 32768). Unset = no thinking setting is sent (the model's default). A value that is not an integer in that range answers 500 `not_configured`.

CLI alternative, from a file that is never committed (`.env*` is in `.gitignore`); delete the file afterwards:

```powershell
supabase secrets set --env-file .\supabase\.env.scan --project-ref <project-ref>
```

```powershell
supabase secrets list --project-ref <project-ref>
```

(`SUPABASE_URL` and `SUPABASE_SERVICE_ROLE_KEY` are provided by Supabase automatically; don't set them.)

## 2. Deploy

```powershell
supabase login
```

```powershell
supabase functions deploy scan-food --project-ref <project-ref>
```

Keep JWT verification on (don't pass `--no-verify-jwt`): the gateway rejects calls without a valid user token before the function runs.
If the CLI asks for a project config, run `supabase init` once in the repo root and commit only `supabase/config.toml`.

## 3. Smoke tests (no photo needed)

```powershell
curl.exe -i -X GET https://<project-ref>.supabase.co/functions/v1/scan-food
```
→ 401 from the gateway (no token).

```powershell
curl.exe -i -X POST https://<project-ref>.supabase.co/functions/v1/scan-food -H "Authorization: Bearer <a-coach-user-jwt>" -H "Content-Type: application/json" -d "{}"
```
→ 403 `{"error":"athletes_only"}` (a coach). An athlete without consent gets 403 `{"error":"consent_required"}`.

Logs (Dashboard → Edge Functions → scan-food → Logs) show only lines like
`{"fn":"scan-food","step":"gemini","status":200,"ms":3120}`, never the photo, the model's answer or the key.

## Responses

| Status | Body | When |
|---|---|---|
| 200 | `{ items: [{ name, grams, confidence }], left }` | ok (`items` can be empty) |
| 400 | `{ error: "bad_request" }` | not JSON, mime not `image/jpeg`, bad base64, not a JPEG |
| 401 | `{ error: "unauthorized" }` | no / invalid session |
| 403 | `{ error: "athletes_only" }` | the caller is not an athlete (checked first) |
| 403 | `{ error: "consent_required" }` | an athlete without consent, or with a version below 1 |
| 405 | `{ error: "method_not_allowed" }` | not POST |
| 413 | `{ error: "too_large" }` | photo over 1.5 MB (decoded) |
| 429 | `{ error: "daily_limit", left: 0 }` | 10 scans today (UTC day) already used |
| 500 | `{ error: "not_configured" }` | `GEMINI_API_KEY` / `GEMINI_MODEL` (or Supabase's own URL / service key) missing, bad model name, bad `GEMINI_THINKING_BUDGET` (log step `config`) |
| 500 | `{ error: "server_error" }` | database error |
| 502 | `{ error: "ai_unavailable" }` | Gemini error, or an unusable / blocked (SAFETY) / cut-off (MAX_TOKENS) answer (the scan is refunded) |
| 503 | `{ error: "ai_busy" }` | Gemini answered 429 (quota / rate limit) or 503 (model overloaded: "high demand"); the app says "The scanner is busy, try again in a minute" (refunded) |
| 504 | `{ error: "timeout" }` | no answer within 25 s (the scan is refunded) |

## Tests (pure helpers, no network)

```powershell
deno test supabase/functions/scan-food/lib_test.ts
```

Covers `lib.ts`: item cleaning (grams, names, control characters, confidence fallback), merging the same food and dropping
items under 5 g, reading Gemini's answer (malformed JSON, thought parts, MAX_TOKENS / SAFETY, empty list), the base64 size and
JPEG checks, and the thinking-budget secret. Not run yet (Deno is not installed on the dev machine).
