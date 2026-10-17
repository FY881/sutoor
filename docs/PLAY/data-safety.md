# Play Console — Data safety form (draft answers for Sutoor 1.0.0)

Prepared from the code at release 1.0.0-rc3 (`remote/Remote.kt`, `remote/RemoteNet.kt`, `privacy/Privacy.kt`, `ai/AiClient.kt`,
`sync/Sync.kt`, `library/OpenLibrary.kt`, backend `backend/src/core.ts` + `extra.ts`). **Nothing has been submitted.** Omar
fills the form in Play Console himself. Re-check these answers whenever networking code changes.

Guiding choice: answer **conservatively** — declare a data type whenever the app itself transmits it off the device, even
when it is anonymous, optional or user-initiated.

## Section 1 — Data collection and security
| Question | Answer | Note |
|---|---|---|
| Does your app collect or share any of the required user data types? | **Yes** | anonymous install ID, app interactions, diagnostics, feedback text, AI prompts |
| Is all of the user data collected by your app encrypted in transit? | **Yes** | the Sutoor backend is HTTPS-only (`RemoteNet` refuses http). User-added OPDS/WebDAV servers may be http if the user types an http address — that traffic goes to the user's own server, not to the developer. |
| Do you provide a way for users to request that their data is deleted? | **Yes** | in-app *Delete all my data* (`PrivacyScreens` → `Remote.forgetMe` → `/v1/install/forget`) + *Reset anonymous id*. No account exists, so no web deletion URL is required. |
| Account creation | **My app does not allow users to create an account** | (Plus sign-in is not in 1.0; revisit if it ships) |
| Independent security review (MASA) | No | optional |

## Section 2 — Data types
Legend: **Collected** = leaves the device to the developer's server (or a processor). **Shared** = given to a third party
for its own use (none). *Ephemeral* = processed in memory only, not stored.

| Play category › type | Collected | Shared | Ephemeral | Required / optional | Purposes | What exactly |
|---|---|---|---|---|---|---|
| **Device or other IDs** › Device or other IDs | Yes | No | No | **Required** (automatic config check; only offline mode stops it) | App functionality, Analytics | random app-generated UUID (`Remote.installId`), resettable; server stores a truncated SHA-256 hash; daily-active rows deleted after 40 days |
| **App activity** › App interactions | Yes | No | No | **Required** for announcement events (delivered/seen/clicked/dismissed); **optional** for usage counters (opt-in, off by default) | Analytics | event counts like `open_epub`, `fail_mobi`; announcement stats per hashed ID |
| **App info and performance** › Crash logs | Yes | No | No | Optional (opt-in, off by default) | Analytics | open-failure/crash *counters* (format, kind) — not stack traces |
| **App info and performance** › Diagnostics | Yes | No | No | Optional (opt-in counters, or when sending feedback) | Analytics, App functionality | Android SDK level, device model (40 chars), app version |
| **Messages** › Other in-app messages | Yes | No | No | Optional (user sends feedback) | App functionality | feedback text ≤1000 chars + category |
| **App activity** › Other user-generated content | Yes | No | **Yes** | Optional (user taps an AI tool) | App functionality | the passage/question + instruction sent to the Sutoor AI gateway and forwarded to the AI provider (a *service provider* processing on the developer's behalf, so not "sharing"). Not stored; only a per-hashed-ID daily counter (3 days). |
| **Files and docs** › Files and docs | Yes | No | **Yes** | Optional (user asks for metadata/cover) | App functionality | book title + author sent to Open Library to look up metadata/cover |
| **App info and performance** › Other app performance data | No | | | | | |
| Personal info (name, e-mail, address, phone…) | **No** | | | | | no account, no sign-in |
| Financial info | **No** | | | | | (Play Billing, when it ships, is handled by Google Play) |
| Location (approximate / precise) | **No** | | | | | the *country code of the device language setting* is sent with the config check; it is not derived from GPS/IP. Cloudflare sees IPs as the host; Sutoor uses them only in memory for rate limiting. If Play reviewers consider the locale country "approximate location", declare *Approximate location — collected, required, App functionality*. |
| Web browsing, contacts, calendar, photos/videos, audio files, health, SMS/call logs | **No** | | | | | audiobook files and books are read locally only |

### Not declared (and why)
- **Direct-to-third-party, user-configured services**: WebDAV sync to the user's own server, AI with the user's *own* API
  key (OpenRouter/Groq/Gemini), OPDS catalogs the user opens, links the user opens, web search/translate (opens the browser).
  The developer never receives this data; it moves only on an explicit user action to a destination the user chose.
  (If Play asks, these fit the "user-initiated transfer" exemption for sharing.)
- **Google Drive sync** is in the code but cannot be connected in 1.0 (no OAuth client registered). Revisit if enabled.
- **Biometrics**: handled by Android BiometricPrompt; the app never receives biometric data.

## Section 3 — Store listing badges this produces
"No data shared with third parties" · "Data is encrypted in transit" · "You can request that data be deleted".
