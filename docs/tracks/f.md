# Track F — Admin app «لوحة سطور», control backend, reader ↔ backend client (round 2, 2026-10-12)

Branch `track-f` (worktree `work/tracks/f`). Nothing deployed, no accounts created, no AI keys, no billing.
Last green CI: see the table at the end.

## What is in the repo now
- `admin/` — owner-only admin app (`app.sutoor.admin`, debug = `app.sutoor.admin.dev`), copied cleanly from `work/sutoor-admin` (no build dirs, no keystore). Separate Gradle build (root = `admin/`).
- `backend/` — Cloudflare Worker + one SQLite Durable Object (`SutoorControl`), copied cleanly from `work/backend` (no node_modules), extended in `src/extra.ts`.
- `app/src/main/java/app/sutoor/reader/remote/` — the reader's backend client (new package).
- `.github/workflows/admin.yml` (paths `admin/**`) and `.github/workflows/backend.yml` (paths `backend/**`, reader `res/values*`). The existing `build.yml` still builds the reader on every push.

## Feature status (FINAL_PLAN #152–#200 + hand-offs)
| # | Feature | Status | Notes / files |
|---|---|---|---|
| 152–161, 163–169, 171–179 | Admin P0 (lock, Ed25519 device key, devices, reason+re-auth, health board, alerts, version rules, min/latest, maintenance, kill switches, broadcasts + analytics, accounts, suspend/sign-out/reset, deletion, Plus grant, promos, hash-chained audit, rollback, agent grants, drafts inbox, 4 agents, demo mode) | done (verified: compiles in CI, every tab screenshotted, backend P0 tests green) | `admin/app/src/main/java/app/sutoor/admin/**` |
| 162 | Per-version / per-tier override editor | done | Tools ▸ Flag overrides: list, add (flag chips, on/off, vc range, tier, note), remove, live preview of what an install (vc + tier) would get. Server now validates overrides (`sanitizeOverride`). `ui/ToolScreensA.kt`, `tools/ToolLogic.kt` |
| 170 | Prices per region + trial | done (display only) | Tools ▸ Prices & trial; add regions; `PUT /admin/plus`; server forces `billingLive=false`. |
| 180 | Crash analysis | done | Reader `Remote.reportCrash(format, kind)` (opt-in) → `POST /v1/crash` → `crash` table (format × vc × SDK × model × kind); Tools ▸ Crash analysis (today/7/30 days, prime suspect, bars per dimension, detail rows). |
| 181 | Signed export | done | Tools ▸ Signed export: full audit (JSON/CSV, paginated), health report JSON, 30-day crashes CSV; sha256 + Ed25519 over `SUTOOR-EXPORT-v1\n<sha256>` with the device key; saved via SAF. |
| 182 | Pack publisher | done | Tools ▸ Pack publisher: add/update/remove packs (dict/font/ocr, https url, sha256, size, licence chips), sign `SUTOOR-PACKS-v1\n`+canonical manifest with the device key, `PUT /admin/packs` (server re-verifies, version must grow). |
| 183 | A/B experiments | done | `PUT/DELETE /admin/experiments/:id`; `/v1/config` returns `experiments:{id:variant}` (stable sha256 bucket); reader reports `exp_<id>_<variant>_ok|err`; cron auto-stops a variant above its error limit. Reader: `Remote.variant(ctx, id)`. |
| 184 | Translation coverage | done | `backend/scripts/i18n-coverage.mjs` runs in backend CI → artifact `i18n-coverage.json`; Tools ▸ Translation coverage imports it (SAF) → `PUT /admin/i18n-coverage`; bars per locale + missing keys. Import is manual (no CI→server push without a deployed URL/secret). |
| 185 | Localisation agent | done (quality needs an AI key) | New agent `l10n` (scope `draft:translation`) in Agents tab + Tools ▸ Localisation agent for broadcasts/changelogs; draft kind `translation`, approval merges `i18n` into the target (audited, rollbackable). With `AI_API_KEY` the server machine-translates to the 15 missing locales; without it the draft is pre-filled with English and marked `review`. |
| 186 | Local alerts on the owner phone | done (not device-tested) | `alerts/AlertsWorker.kt`: WorkManager every 15 min, signed `GET /admin/alerts?since=`, one VISIBILITY_PRIVATE notification for new alerts/drafts/feedback; POST_NOTIFICATIONS asked on Android 13+. Tools ▸ Phone alerts. No FCM. Dep: `androidx.work:work-runtime-ktx:2.11.2` (Apache-2.0). |
| 187–191 | Backend P0 (fail-open config, anonymous metrics, signed admin API, audit store, agent API) | done (12 original tests green) | `backend/src/core.ts` |
| 192 | AI gateway | done (inactive until deploy + `AI_API_KEY`) | `POST /v1/ai {install, task, system, prompt}` → `{text, remaining}`; 429 `quota` (free 3/day, Plus 60/day via session; editable `config.aiQuota`); 503 `ai_paused` (kill switch/maintenance) or `ai_not_configured`; per-install token bucket. Matches Track D's `AiClient.proxy` contract. |
| 193 | Code redemption + entitlement check | partial | Done: `POST /v1/redeem` (signed-in session, once per user, max uses, expiry, audited), `GET /v1/account/me`, `POST /v1/account/session` (Google ID token, needs `GOOGLE_CLIENT_ID`). Blocked: Play purchase verification (`/v1/play/verify` returns 501) until Omar approves billing; the reader has no sign-in UI yet (`Remote.sessionProvider` hook). |
| 194 | Signed pack catalog | done (no packs hosted yet) | `GET /v1/packs` → manifest + sig + owner public key; reader `Remote.packCatalog()` verifies Ed25519 (platform provider; Android < 13 → `signatureOk=null`, wrong signature always rejected), optional pinned key `Remote.PINNED_PACK_KEY`; `Remote.downloadPack()` keeps a file only if its sha256 matches. For Track C (#69 dictionaries, #77 fonts). |
| 195 | Feedback → support inbox | done | `POST /v1/feedback` (3 burst, ~1 per 10 min per install), stores device/version/format/text only; Tools ▸ Support inbox (filter, mark read/close, "draft reply" via support agent → Agents inbox). Reader: in-app sheet via `Remote.openFeedback()` hook in `MainActivity.feedback()` (falls back to e-mail when no backend). |
| 196 | Cron | done | `wrangler.toml` `[triggers] crons = ["*/15 * * * *"]` → `SutoorControl.cron()` (RPC): rollup of yesterday, pruning, alert evaluation (stored once), A/B auto-stop, expired sessions. |
| 197 | Localized messages + what's new (17 languages) | done | Broadcasts carry `i18n{lang:{title,body}}`; `/v1/config` and `/v1/whatsnew` pick device language → en → ar. Tools ▸ What's new (releases per vc). Reader shows a what's-new dialog once after an update (never on fresh install). |
| 198 | Public API protection | done | OPTIONS/any `Origin` → 403 (CORS closed), body caps, per-IP + per-install token buckets in the DO. |
| 199 | Self-service account deletion | done (server + client; needs sign-in to matter) | `POST /v1/account/delete {confirm:"DELETE"}` with Bearer session: deletes user, membership, sessions, install counters; audit keeps only an email hash. |
| 200 | Signed server backup | done (export only) | `GET /admin/backup` (no session tokens, no grant token hashes, no security docs) + sha256; Tools ▸ Server backup verifies the hash locally, signs `SUTOOR-BACKUP-v1\n<sha256>`, saves via SAF. Restore = manual integrator step. |
| 133 | Delete all my data — server side | done (hand-off) | `Remote.forgetMe(ctx)` → `/v1/install/forget` (+ `/v1/account/delete` when a session exists). Track A must call it before `clearApplicationUserData()`. |
| 59, 72 | Plus gating left by Track C | hand-off (not on this branch) | Track C/D code is not on `track-f`. Integrator: add `PlusFeature.LIGHT_DIACRITICS` (#59) and `PlusFeature.VOCAB_SRS` (#72) to Track D's `Entitlements.kt` and gate Track C's entry points with `Plus.of(ctx).has(...)` (show Track D's Plus sheet otherwise). |
| — | Reader remote package | done | `Remote.kt` (config fetch + cache, TTL, kill switches `Remote.enabled(ctx, Flags.X)`, maintenance, version rules, broadcasts + seen/clicked/dismissed, metrics opt-in batching, crash counters, feedback, what's new, packs, forgetMe, redeem, install id reset), `RemoteNet.kt` (all requests through Track A's `NetGuard` by reflection, https only, size caps), `RemoteModel.kt` (fail-open parser, canonical JSON), `RemoteUi.kt` (overlay, update dialogs, feedback sheet, settings rows). |

## Shared-file hooks (all marked `// [track-f]`)
- `ui/MainActivity.kt`: 2 imports; `RemoteOverlay()` at the end of the `setContent` tree; `Remote.refreshIfStale(this)` in `onResume`; `if (Remote.openFeedback(this)) return` at the top of `feedback()`.
- `ui/SettingsScreen.kt`: 1 import; `RemoteSettingsRows()` in Settings ▸ Other (anonymous metrics opt-in, off by default; id reset).
- No changes to `app/build.gradle.kts`, `AndroidManifest.xml`, `Prefs.kt`, `Db.kt`. **DB version: none used** (own prefs file `sutoor_remote`; backend has its own SQLite).
- Strings: `res/values/strings_f.xml` + `res/values-en/strings_f.xml` (28 keys). Track C's "every locale has every key" test will need the 15 other locales for `strings_f` at integration.

## Integrator checklist
1. Deploy `backend/` on the dedicated Sutoor Cloudflare account (README "Deploy"); set `OWNER_PAIR_CODE`; optional `AI_API_KEY`/`AI_BASE_URL`/`AI_MODEL`, `GOOGLE_CLIENT_ID`.
2. Put the Worker URL in `Remote.DEFAULT_BASE_URL` (reader) — until then the reader sends nothing. Track D's AI proxy URL can default to `Remote.aiProxyUrl(ctx)`.
3. After pairing the admin app, optionally pin its public key in `Remote.PINNED_PACK_KEY`.
4. Wire after merge: `Remote.tierProvider = { if (Plus.of(ctx).isPlus.value) "plus" else "free" }`; Track A delete flow → `Remote.forgetMe(ctx)`; kill switches at feature entry points: AI (`Flags.AI`), Drive/WebDAV sync (`Flags.SYNC`), OCR (`Flags.OCR`), premium voices (`Flags.TTS_VOICES`), dictionary/translate (`Flags.DICTIONARY`), MOBI/DOCX/… converters (`Flags.CONVERTERS`); `Remote.count(ctx, "open_<fmt>")` / `Remote.reportCrash(ctx, fmt)` in the open path; experiments via `Remote.variant(ctx, id)`.
5. Optional: `RemoteNet.opener = { u, p, m -> NetGuard.open(u, p, m) }` instead of reflection.
6. Release signing of the admin APK: `SUTOOR_ADMIN_KS` / `SUTOOR_ADMIN_KS_PASS` or `work/keys/sutoor-admin.jks` + `work/keys/admin-pass` (outside the repo). Debug uses the repo's committed debug-only `signing/debug.jks`.

## Dependencies added
- Admin: `androidx.work:work-runtime-ktx:2.11.2` (Apache-2.0); tests: `org.json:json:20250517` (public domain-style JSON licence), Robolectric 4.17 (MIT), Roborazzi 1.76.0 (Apache-2.0), compose ui-test (Apache-2.0) — test/screenshot only.
- Backend dev: `@cloudflare/workers-types` ^4 (MIT/Apache-2.0). Runtime deps: none.
- Reader: none (platform `java.security` Ed25519, `HttpURLConnection`).

## Tests
- Backend: 23 Vitest tests (`test/core.test.ts` 12 + `test/extra.test.ts` 11: CORS/caps/buckets, overrides, localisation, AI quota/kill switch, redeem + self-delete, signed packs, feedback + crashes, experiments + cron auto-stop, cron alerts/rollup, coverage + l10n agent approval, backup + forget). `npm run typecheck` covers the Worker entry.
- Admin JVM: `CanonicalTest`, `ToolLogicTest` (override resolution, variants, manifest canonical form, CSV escaping).
- Admin screenshots (`TrackFScreenshotTest`, 25 PNGs, artifact `sutoor-admin-screenshots`): lock (ar/en), 6 tabs, settings, tools hub (ar/en), all 12 tools (ar) + overrides (en light). Reviewed; fixed Arabic-Indic digits next to Latin ids (`f1()`), localized status pills.
- Reader (`TrackFScreenshotTest` in the reader screenshot suite): banner (teal/light), card + maintenance, broadcast dialog, update warn/force/block, English card, feedback sheet, settings rows; plus Robolectric logic tests (fail-open parser, kill switches + dismissal, canonical JSON, RFC 8032 Ed25519 vector).

## Known issues / limits
- Not run on a device: biometric/notification/SAF flows are verified only by compile + screenshots.
- `Remote` is inert until a backend URL is set; Plus sign-in in the reader does not exist yet, so redeem/server deletion of accounts only activate once it does.
- #184 coverage reaches the admin by manual import of the CI artifact.
- #185 real translations need an AI provider key on the server (Omar's decision).
- The GlassToggle "off" track is close in tone to "on" in the dark admin theme (pre-existing component).

## Last green CI runs (FY881/sutoor, branch track-f)
| Workflow | Run id | Commit |
|---|---|---|
| build (reader: unit tests, APK, Roborazzi incl. Track F reader shots + logic tests) | 38261762742 | fee76c7 |
| admin (unit tests, debug APK, 25 Roborazzi shots) | 38260589173 | 084e761 (later commits did not touch `admin/`) |
| backend (23 tests, typecheck core + Worker, i18n-coverage artifact) | 38261480156 | 1bd843d |
