# Data disclosure: AI food scanner (Beta)

For the Google Play **Data safety** form and the **privacy policy** (issue #12). Mission 14, issue #15.
Plain facts about what leaves the phone when an athlete scans a meal, who gets it, and how to stop it.

## What is sent, and to whom

| Data | Sent to | Why | Kept by IGNIS? |
|---|---|---|---|
| The meal photo, re-encoded on the phone: at most 1024 px on the long side, JPEG quality 80, **all metadata removed** (EXIF, GPS location, camera model, XMP, comments) | IGNIS's server function `scan-food` (Supabase Edge Function), which forwards it to **Google Gemini** (Google's AI service) | To recognise the visible foods and estimate their weight | **No.** Not in the database, not in Storage, not in logs. The function holds it in memory for the one request and drops it. The camera's temporary file on the phone is deleted right after it is compressed. |
| The user's sign-in token | IGNIS's server function only (never Google) | To check who is scanning (athletes only, consent given, daily limit) | No (standard Supabase session handling) |
| The AI's answer (food names, grams, confidence) | Back to the phone | Shown on the review screen; nothing is saved until the athlete taps "Log N items" | No. Only the foods the athlete logs are saved, as normal food log rows (source = `scan`), like a manual log |
| A consent record: user id, consent text version, time accepted | IGNIS database (`ai_consents`) | Proof of consent; required before any scan | Yes, until the athlete turns scanning off or deletes the account |
| A scan counter: user id, UTC day, number of scans | IGNIS database (`scan_usage`) | The daily limit (10 scans per day) | Yes, one small row per day used; deleted with the account |

Nothing else is sent: no name, email, body data, location, contacts or other photos. The Gemini API key exists only in the
server function's secrets; the app never has it.

## Google's side (free tier)

IGNIS uses the **free tier** of the Gemini API. On the free tier Google says it may use the content sent to it (here: the
photo and the prompt) to improve its products, and that human reviewers may read, annotate and process it. Google keeps
it according to its own terms (Gemini API Additional Terms of Service and Google's privacy policy). IGNIS cannot delete
data that Google keeps. This is why the consent screen says it in plain words, and why scanning is off until the athlete
accepts.

Before a paid / public launch: re-check Google's current terms and decide whether to move to the paid tier (where Google
says it does not use the content to improve its products), then update this file, the consent text (and bump
`SCAN_CONSENT_VERSION` / `CURRENT_CONSENT_VERSION` so everyone sees the new text) and the privacy policy.

## Consent

- First tap on **Scan**: a consent screen explains, in plain words, that the photo is sent to Google's AI (Gemini), that on
  the free service Google may store and human-review it, that IGNIS does not keep the photo, and that it can be turned off
  in Settings. Buttons: **Accept** / **Not now**.
- **Not now** sends nothing (no photo, no request to the scanner).
- **Accept** stores the consent version (`accept_scan_consent(1)`). The server refuses every scan without a consent of the
  current version (403 `consent_required`), so an older app or a direct call cannot skip it.
- Only athletes can consent or scan (coaches get 403 `athletes_only`).

## How to withdraw

- **Settings → AI food scanning → off** calls `revoke_scan_consent()`: the consent row is deleted at once and every later
  scan is refused until the athlete accepts again.
- Deleting the account deletes the consent and the scan counters (`on delete cascade`).
- Food logs made with the scanner stay like any other log (the athlete can delete them in the Food tab).

## Data safety form (Google Play): suggested answers for this feature

- **Data collected → Photos and videos → Photos**: collected = **yes** (sent off the device), shared = **yes** (with Google,
  as a service provider processing it for IGNIS), **not stored** by IGNIS, **optional** (the user chooses to scan), purpose =
  **App functionality**. Processed ephemerally by IGNIS: yes.
- **Health and fitness → Nutrition / food logs**: already declared for Mission 13 (food logs); scanner logs are the same data.
- **Data encrypted in transit**: yes (HTTPS to Supabase and from Supabase to Google).
- **Users can request deletion**: yes (Settings toggle for the consent; account deletion for everything, issue #12).

## Where this is enforced (for reviewers)

- Server: `supabase/functions/scan-food/index.ts` (no storage, logs only step / status / duration, refunds failed scans),
  `docs/sql/mission_14_scan.sql` (consent + daily limit, RLS).
- App: `data/scan/AndroidScanPhoto.kt` (resize, re-encode, metadata strip, temporary file deleted),
  `domain/scan/ScanPhoto.kt` (`JpegMetadata.strip`, unit-tested), `feature/athlete/nutrition/scan/` (consent, review),
  `feature/settings/` (the toggle).
- No camera or storage permission: the system camera app and the Android Photo Picker hand over one photo each.
