# Sutoor — Privacy Policy

_Draft for 1.0.0 · Effective date: [DATE OF FIRST PUBLICATION] · App: Sutoor (`app.sutoor.reader`)_

Sutoor is an e-book, PDF, comic and audiobook reader. It is built to work **offline and without an account**. This policy
explains, in plain words, what leaves your phone and why. It describes the app as it is actually coded (version 1.0.0).

## 1. The short version
- **No account.** You never sign up to read.
- **No ads, no ad SDKs, no third-party analytics or tracking SDKs.** We do not sell or share data for advertising.
- **Your library stays on your phone.** Books, file names, titles, reading progress, bookmarks, highlights, notes, reading
  statistics and settings are stored only on your device (and in backups *you* choose to make).
- The app talks to **our own small server** (Sutoor control service, hosted on Cloudflare at
  `sutoor-control.sutoor.workers.dev`) for settings and announcements, using an **anonymous random ID** — never your name,
  e-mail, phone number, contacts, location or book content.
- **Full offline mode** (Settings › Privacy) blocks every network request the app would make. Reading never needs the internet.

## 2. What is sent automatically (when you are online and offline mode is off)
**App configuration check** — at most once per refresh period (set by the server, typically a few hours) when the app opens:
| Data | Why |
|---|---|
| App version number | to send settings and update notices that fit your version |
| Plan (`free` or `plus`) | to turn features on or off for your plan |
| Device language (e.g. `ar-EG`) and the country code of your **language settings** (not GPS, not IP geolocation) | to show announcements in your language / region |
| Anonymous install ID — a random code created by the app, not linked to you or your device hardware | to keep feature rollouts stable and count daily active installs |

On the server the install ID is stored only as a **truncated one-way hash**. Daily-active rows (hash + app version) are
deleted after **40 days**.

**Announcements** — if the app shows an in-app announcement, it reports whether it was delivered, seen, clicked or
dismissed, together with the anonymous install ID (stored hashed), so we can tell whether announcements are useful.

**"What's new"** — after an update the app may ask the server for release notes for your app version and language.

**Downloadable packs** — if you choose to download fonts, dictionaries or OCR language packs, the app downloads them from the
addresses in our signed catalog and checks each file's fingerprint.

## 3. What is sent only if you turn it on (off by default)
**Anonymous usage and health counters** (the "Share anonymous metrics" switch in Settings): counts of events such as "an EPUB was
opened", "a MOBI failed to open", "OCR used", plus open-failure/crash counters with Android version, device model and the
file **format** (e.g. `pdf`). Never titles, file names, text or where you are in a book. Kept up to **120 days**
(crash counters 90 days), then only daily totals remain.

## 4. What is sent only when you use a feature
| Feature | What is sent | To whom |
|---|---|---|
| **Send feedback** in the app | your message, its category, the file format it is about, device model, Android version, app version, language, anonymous install ID (hashed) | Sutoor server |
| **AI tools** (explain, summarize, translate, ask, quiz…) — Sutoor gateway | the passage or question you chose plus the instruction, and your anonymous install ID (for a daily quota; hashed, kept 3 days) | Sutoor server, which forwards the text to the AI provider configured by the developer (if none is configured the request is refused). The text is not stored by Sutoor. |
| **AI tools** with **your own API key** | the passage/question and instruction | directly to the provider you pick (e.g. OpenRouter, Groq, Google Gemini) under that provider's terms; your key stays encrypted on your phone |
| **Book metadata / cover lookup** | the book's title and author | Open Library (openlibrary.org, Internet Archive) |
| **Online catalogs (OPDS)** | your catalog requests and downloads | the catalog you open (e.g. Project Gutenberg, Standard Ebooks, Feedbooks, or one you add) |
| **Sync** (WebDAV) | your sync file (progress, bookmarks, notes) | the WebDAV server *you* configure, with *your* credentials |
| **Open a shared link** | the link address | the website in the link |
| **Web search / translate / Wikipedia** from a text selection | the selected words | opens your browser or the chosen service (Google, Bing, DuckDuckGo, Google Translate, Wikipedia) |

## 5. Permissions
- **Files / all-files access** — to find and open the books on your storage. Files are read locally; they are never uploaded.
- **Internet / network state** — for the optional features above.
- **Biometrics** — for the optional app lock / private shelf. Fingerprint and face data are handled by Android and never reach the app.
- **Notifications, foreground service (media playback), wake lock, start at boot** — for read-aloud and audiobook playback, reading reminders and scheduled local backups.

## 6. Storage, security and retention
Network traffic uses HTTPS. Our server is a Cloudflare Worker; Cloudflare processes connection data (such as IP address)
to deliver the service under its own privacy policy. Sutoor uses the IP address only in memory to limit abuse and does not
store it. Server retention: daily-active hashes 40 days · AI quota counters 3 days · usage counters 120 days ·
crash counters 90 days · feedback until it is handled.

## 7. Your choices and rights
- **Offline mode** stops all network use.
- **Reset anonymous id** at any time (Settings).
- **Delete all my data** (Settings › Privacy) removes the server records linked to your anonymous ID (daily-active rows,
  announcement statistics, AI quota) and unlinks any feedback from it, then clears data on the phone.
- Uninstalling the app removes all local data (except files and backups you saved in your own folders).

## 8. Children
Sutoor has a Kids mode that parents can switch on for a child's shelf. The app is not designed to collect personal
information from anyone, children included; Kids mode sends nothing extra.

## 9. Changes
If this policy changes, the new version will be published at the same address with a new effective date, and important
changes may also be announced in the app.

## 10. Contact
Developer: Omar Mahmoud · E-mail: **[CONTACT EMAIL — to be filled before publishing]**
