MISSION 14: AI food scanner (Beta) — Closes #15
Branch feature/mission-14 from an up-to-date main. Follow AGENTS.md + CLAUDE.md. Open the PR with gh; never merge.

Goal: the athlete takes a photo of a meal. The app gets a list of foods + estimated grams. The athlete reviews/edits every item, then logs them in one call (LogFood list, source = 'scan'). Nothing is logged without the user's review.

Architecture (security rules):
- The Gemini API key lives ONLY in Supabase Edge Function secrets (GEMINI_API_KEY), set by me in the dashboard. Never in the app, the repo, local.properties, logs or chat.
- The model name comes from the secret GEMINI_MODEL (required, no default: missing/empty → 500 {error:"not_configured"}), so we can switch without a redeploy. Optional secret GEMINI_THINKING_BUDGET (integer).
- Free tier: Google may use and review the data. That's why consent is required (below).
- Photos are NOT stored anywhere (not in Storage, not in logs). They're sent to Gemini and dropped.

PART A — write these, DON'T deploy or run anything, then STOP for my review:
1) docs/sql/mission_14_scan.sql (idempotent, same style as 13a):
   - ai_consents: user_id uuid pk references profiles on delete cascade, version int not null, accepted_at timestamptz.
     - RLS: select own row.
     - Writes only via accept_scan_consent(p_version int): SECURITY DEFINER, search_path = '', caller = auth.uid(), role athlete.
     - revoke_scan_consent() deletes the caller's own row.
   - scan_usage: user_id uuid references profiles on delete cascade, day date, count int, pk (user_id, day).
     - RLS on, NO policies for authenticated (only the Edge Function's service role writes it).
     - A function consume_scan(p_user uuid, p_limit int) returns int (the remaining count): atomic upsert + increment, raises when over the limit.
     - EXECUTE granted to service_role only.
   - my_scans_left() returns int for the caller (SECURITY DEFINER, search_path = '', limit 10/day, UTC day).
   - Grants: nothing to anon. notify pgrst. Check queries with expected results at the end.
2) supabase/functions/scan-food/index.ts (Deno):
   - POST only.
   - Verify the caller's JWT with supabase-js (getUser).
   - The caller must be an athlete (else 403 {error:"athletes_only"}, checked first) AND have an ai_consents row with version >= CURRENT_CONSENT_VERSION (const 1) (else 403 {error:"consent_required"}).
   - Body: { image_base64, mime } where mime is image/jpeg. Max 1.5 MB decoded, else 413.
   - consume_scan(user, 10) via the service-role client. Over the limit → 429 {error:"daily_limit", left:0}.
   - Call Gemini generateContent with the image + a fixed prompt and a responseSchema (JSON). The prompt asks only for the foods visible, and says "do not guess hidden ingredients".
     - Output: items[] = {name: string (English, generic, e.g. "chicken shawarma sandwich"), grams: number, confidence: "high"|"medium"|"low"}, max 8 items.
   - Validate/clamp the response: grams 1–3000, names 2–80 chars, drop invalid items.
   - Return {items, left}.
   - Timeout 25 s → 504.
   - Gemini HTTP 429 → refund + 503 {error:"ai_busy"}. Other upstream errors → 502 {error:"ai_unavailable"}. Never echo Gemini's raw error or the key.
   - Log only status codes + durations, never the image or the response text.
   - If Gemini fails AFTER consume_scan, refund that scan (decrement).
   - CORS not needed (mobile only).
   - supabase/functions/scan-food/README.md: how I set the secrets and deploy with the Supabase CLI (commands only, no values).

PART B — after I review A, deploy it and confirm:
3) Domain/data:
   - ScanFood use case: compress the photo to max 1024 px on the long side, JPEG q80, strip EXIF/location. Call the function. Map each item with MatchFood → the best foods row + a confidence.
   - Low confidence or no match → the item is flagged "Check this".
   - Parse defensively: malformed → friendly error.
4) Athlete UI:
   - A "Scan" button next to "+ Add" in each meal section, with a "Beta" chip.
   - First use → a consent screen. It says, in plain words: the photo is sent to Google's AI (Gemini) to recognise the food; on the free service Google may store and human-review it; IGNIS doesn't keep the photo; the user can turn this off in Settings. [Accept] [Not now]. Accept → accept_scan_consent(1).
   - Camera (CameraX) or the gallery picker. No storage permission (use the Photo Picker).
   - Loading state, with a cancel option.
   - Review screen: each item shows the matched food name, grams (editable), kcal/P, and a confidence chip (High / Medium / "Check this"). Tap → swap the food via search. Swipe/X to remove. "+ Add item". Totals at the bottom.
   - [Log N items] → LogFood(list, source='scan').
   - "N scans left today" (my_scans_left).
   - Offline → Scan disabled: "Scanning needs internet."
   - Errors: daily_limit / athletes_only / consent_required / ai_unavailable / ai_busy ("The scanner is busy, try again in a minute") / timeout / not_configured, each with a friendly message.
   - Settings: "AI food scanning" toggle → revoke_scan_consent().
5) Coach: a log row with source 'scan' shows a small camera icon (read-only).
6) Docs: add docs/privacy/data_disclosure.md (for the Play Store Data safety form + the privacy policy): what is sent to Google, why, retention, consent, how to withdraw.
7) Tests:
   - Response parsing (valid, malformed, empty, over 8 items, bad grams).
   - MatchFood mapping + the "Check this" rule.
   - Image resize/EXIF strip (a plain-class unit test).
   - The ViewModel states.
   - The scan totals.
8) Phone checks (PASS/FAIL + screenshots, JPEG ≤150 KB, max 6):
   - Consent shown once; Not now → no request sent.
   - Scan a real plate (e.g. hummus + bread) → review → edit grams → log → rings update; the coach sees the camera icon.
   - The 11th scan of the day → the daily-limit message.
   - Revoke in Settings → the consent screen again.
   - Airplane mode → Scan disabled.
   - coach1 sees ember1's food log + adherence, read-only; the RLS probe as ember1.
   - Both ember1 + violet1; font 1.3.

Order: Part A → STOP for my review. Don't start B until I say so.

## Changes from the Part A review (applied)
- `docs/sql/mission_14_scan.sql`: approved as written (adds `refund_scan(p_user)` and `scan_daily_limit()` = 10, see the file header).
- No default model: GEMINI_MODEL missing/empty (or not matching `^[A-Za-z0-9._-]{1,64}$`) → 500 `not_configured`, log step `config`. The same answer for a missing GEMINI_API_KEY or a bad GEMINI_THINKING_BUDGET.
- Prompt rules: merge the same food and sum the grams; ignore garnishes, herbs and spices under 10 g; prefer food-database names and Lebanese dish names. The server also merges items with the same lowercase name (grams summed, max 3000, the lower confidence kept) and drops items under 5 g after merging, then keeps at most 8.
- Thinking: optional secret GEMINI_THINKING_BUDGET (integer -1..32768) → `thinkingConfig { thinkingBudget }`; unset → nothing sent. `maxOutputTokens` 4096. A `finishReason` of MAX_TOKENS or SAFETY → 502 `ai_unavailable` + refund.
- Errors: 403 `athletes_only` (before the consent check), 403 `consent_required`, Gemini 429 → 503 `ai_busy` + refund, other upstream errors → 502 `ai_unavailable` + refund.
- `supabase/functions/scan-food/lib_test.ts`: Deno tests for the pure helpers (run later; Deno is not installed here).
