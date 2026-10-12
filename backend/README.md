# Sutoor control backend (Cloudflare Worker + SQLite Durable Object)

Free-plan safe: one Worker, one SQLite-backed Durable Object class (`SutoorControl`, single instance "main").
**Not deployed.** Deploy only on the dedicated Sutoor Cloudflare account (never Sorati's).

## Endpoints
Public (reader, fail-open — any internal error returns `200 {ok:false, failOpen:true}`):
- `GET /health`
- `GET /v1/config?vc=&tier=free|plus&lang=ar|en&country=EG&install=<uuid>` → maintenance, flags (with overrides), most severe version rule (`allow|warn|force|block`, staged rollout bucket), targeted broadcasts. `Cache-Control: max-age=300`.
- `POST /v1/metrics {install?, vc, counts:{open_epub:3, fail_mobi:1}}` — whitelisted keys only (`open_|fail_|ai_|sync_err|ocr_|tts_|export_|crash_`), capped, opt-in (flag `metrics`).
- `POST /v1/broadcasts/:id/(seen|clicked|dismissed) {install}`

Admin (owner device only):
- `POST /admin/pair {code, deviceId, publicKey(base64 raw Ed25519), label}` — one-time `OWNER_PAIR_CODE`, 5 failures → 1 h lockout; optional Google ID-token check when `GOOGLE_CLIENT_ID` is set (email must be in `OWNER_EMAILS`).
- Every other `/admin/*` request carries `x-sutoor-device`, `x-sutoor-ts` (ms), `x-sutoor-nonce`, `x-sutoor-reauth` (ms of last biometric/PIN; required < 5 min for writes), `x-sutoor-reason` (URL-encoded, required ≥ 3 chars for writes) and `x-sutoor-sig` = base64 Ed25519 over
  `SUTOOR-ADMIN-v1\nMETHOD\npath?query\nts\nnonce\nreauth\nsha256hex(body)`.
- `GET /admin/dashboard` · `GET|PUT /admin/config` · `PUT /admin/plus` · `GET /admin/versions`, `PUT|DELETE /admin/versions/:id` · `GET /admin/broadcasts`, `PUT|DELETE /admin/broadcasts/:id` · `GET /admin/users?q=`, `GET|DELETE /admin/users/:id`, `POST /admin/users/:id/(suspend|signout-all|reset-sync)` · `POST /admin/memberships/:userId {op:grant|extend|revoke, plan, days}` · `GET /admin/promos`, `PUT|DELETE /admin/promos/:CODE` · `GET /admin/devices`, `PUT|DELETE /admin/devices/:id` · `GET /admin/audit?before=` (+ chain verification) · `POST /admin/audit/:seq/rollback {force?}` · `GET|POST /admin/grants`, `DELETE /admin/grants/:id` · `GET /admin/drafts`, `POST /admin/drafts/:id/(approve|reject)` · `POST /admin/agents/(health|release|support|growth)/run`.

Agents (bearer token from a grant, shown once):
- `GET /agent/v1/context` (only what the scopes allow; never emails) · `POST /agent/v1/drafts {kind, payload, rationale}` — kinds: broadcast, version-rule, flag, support-reply, promo. Drafts change nothing until the owner approves.
- Grant = `{id, agent, scopes[], exp(≤30 d), issuedAt, deviceId}` signed by the owner device over `SUTOOR-GRANT-v1\n` + canonical JSON (sorted keys). Re-verified on every agent call; revocable.

Audit: table `audit` is append-only (SQLite triggers abort UPDATE/DELETE). `hash = sha256(prev + "|" + canonicalJson({seq,ts,actor,action,coll,docId,reason,before,after,ref}))`, genesis `prev = "GENESIS"`. Rollback writes a new entry (`ref` = rolled-back seq) and refuses (409) if the document changed since, unless `force`.

## Test
`npm install && npm test` (Vitest 2, Node ≥ 22.5 for `node:sqlite`) — 12 tests. `npx tsc --noEmit` type-checks core (the Worker entry needs `@cloudflare/workers-types`, installed by wrangler on deploy).

## Deploy (main agent, after the Sutoor account exists)
```
npm i -D wrangler @cloudflare/workers-types
npx wrangler login            # the NEW Sutoor account
npx wrangler secret put OWNER_PAIR_CODE   # random ≥ 12 chars; give it to Omar once
npx wrangler deploy
```
Then in «لوحة سطور» → Settings: paste `https://sutoor-control.<subdomain>.workers.dev`, enter the pairing code, Pair.
Optional later: `AI_API_KEY` secret + `AI_BASE_URL`/`AI_MODEL` vars (free model) for agent notes; `GOOGLE_CLIENT_ID` to also require Google sign-in at pairing.
