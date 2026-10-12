# Track A — Library, formats, sync/backup, privacy (Sutoor 1.0, round 2)

Branch `track-a`, worktree `work/tracks/a`. Last green CI run: see the end of this file.
All code compiles on GitHub Actions; unit tests + Roborazzi screenshots run on every push.

## Status per feature

| # | Feature | Status | Notes |
|---|---|---|---|
| 1 | Auto scan / SAF folders | done (P0, unchanged) | Existing code; still covered by existing tests and screenshots. |
| 2 | 15-section drawer | done (P0) | Sections now respect the private/kids shelf gate (`RepoHooks.visible`). |
| 3 | 4 free views | done (P0) | Books without a cover now show the generated typographic cover (#14). |
| 4 | 10 sort keys | done (P0) | NAME / FILE_NAME / author sorts now use Arabic collation (#12). |
| 5 | About document | done (P0) | Added "Tags & colour" menu entry → tag sheet (#10). |
| 6 | Trash + excluded folders | done (P0) | Unchanged. |
| 7 | Real folder browser | done | `FoldersScreen`: tree with recursive counts, breadcrumbs, create folder, cut/copy → paste here. Paste/create work on file paths (all-files access); SAF-only books are copied as files (move deletes the SAF doc). |
| 8 | Duplicates & merge | done | Full-file SHA-1 for same-size candidates (+ same size/format/normalised title fallback); merge keeps last-read card, furthest position, union flags, best rating, moves quotes/bookmarks/collections/tags/profile state; duplicates go to Trash (files untouched). |
| 9 | Smart collections | done | 13 rule fields × 5 operators, all/any, 6 presets, editor sheet, counts. Stored as JSON (`smart_collections`). |
| 10 | Tags & colours (books + quotes) | partial | Books: 12 colours, free tags, card colour, tag list/filter, tag sheet from About document. Quotes: table `ann_tags` + `LibraryStore.setAnnTag()` ready, but the tagging UI inside the Quotes/reader screens belongs to Track B (hook not added to avoid touching B's screens). Library card colour badge in LibraryScreen not drawn (design file of Track E). |
| 11 | Open Library (optional) | done | Off by default; "Covers & metadata" screen lists books without covers; sends title (+author if set) only, user picks a result; every request logged (#131) and blocked by offline mode. |
| 12 | Correct Arabic sort & search | done | `ArabicText`: hamza/ya/ta-marbuta/tashkeel/tatweel/Persian-letter/digit normalisation, «ال» (and وال/بال/فال/كال/لل) ignored, Arabic collation, Arabic-first when UI is RTL. Hooked into LibraryModel search, sorts and group sorting. java.text.Collator used (ICU `android.icu` is not on the JVM test classpath). |
| 13 | Share reading list (file / QR) | done | JSON with content keys + titles, ECDSA-P256 signature (device key in Android Keystore), tamper detection, `.sutoorlist` file share, QR via ZXing (fits ≤ ~2.3 KB, shrinks titles), import from file or shared text → creates a collection and lists missing books. No in-app camera scanner (scan with any camera app and share the text to Sutoor). |
| 14 | Generated covers | done | `GeneratedCover`: colour + pattern derived from title/author hash, script-aware, line-broken title + author; replaces the flat placeholder in `Cover()` (BookCards). |
| 15 | Family profiles | partial | Profiles table, switcher, child profiles (turn on kids mode). Per-profile progress/flags overlay the shared library (`profile_state`), annotations stamped/filtered by `profile_id`. Statistics are Track D's: they should read `TrackA.prefs.s.value.activeProfile` (integrator hook). |
| 16 | Global search | done | FTS4 (`search_fts`, available on every Android version; FTS5 is not guaranteed on API 26) over books, quotes/notes/bookmarks and dictionary words with the same Arabic normalisation; prefix queries; a hit opens the book at the exact locator. |
| 46 | EPUB/PDF/CBZ/TXT/MD/HTML/FB2/DOCX/ODT | done (P0) | Verified; fixed a TXT bug (a trailing newline made one-paragraph-per-line files collapse into one paragraph). |
| 47 | MOBI / AZW3 | done | Own reader (PalmDOC + HUFF/CDIC, EXTH, KF8/FDST, combo files, DRM refused with a clear reason). Tested with synthetic PalmDB files (PalmDOC + uncompressed); HUFF/CDIC not covered by a fixture. |
| 48 | RTF | done | Own converter (bold/italic/underline, alignment, RTL, \uN + code pages incl. 1256). |
| 49 | DOC (Word 97) | done | Own OLE2 + FIB/CLX piece-table reader instead of Apache POI (no 10 MB dependency); Word 6/95 fallback; encrypted docs refused. |
| 50 | CHM | done | Own ITSF/ITSP/PMGL reader + LZX decoder (verbatim, aligned, stored blocks, R0–R2, resets, E8). Tests: hand-assembled LZX stored and verbatim blocks + a synthetic CHM archive. Not yet tried on real-world CHM files (no fixture in the repo) — first thing to check on a device. |
| 51 | CBR / CB7 | partial | CB7 done (Commons Compress 7z → stored CBZ). CBR files that are really ZIP/7z open; true RAR is refused with an explanation: the only JVM RAR decoders carry the non-OSI UnRAR licence (rule 3). |
| 52 | FB3 / FB2.ZIP | done | FB3 (OPC zip, description + body + image rels) and FB2.ZIP. |
| 53 | Browse ZIP/RAR archives | done (ZIP/7z) | Archive screen lists books inside; a book opens straight from the archive (`sutoor-archive:` virtual uri, extracted to cache). RAR as #51. |
| 54 | Image folder = comic | done | Opt-in: pick a folder (≥ 4 images) → `sutoor-images:` virtual book, natural name order (also Arabic-Indic digits). Not auto-detected during scans on purpose (camera folders would become comics). |
| 55 | DjVu via separate plug-in | partial | Main-app side done: DjVu books are handed to package `app.sutoor.djvu` (ACTION_VIEW + read grant), with a message when it is not installed. The GPL plug-in app itself is not part of this repo. |
| 115 | Manual backup & restore | done | One `.sutoor` file (DB snapshot + every settings file, secrets stripped), optional AES-256-GCM passphrase, validation (format/DB version/SQLite header), staged restore applied on next start before the DB opens, then restart. |
| 116 | Scheduled auto backup | done | WorkManager daily/weekly into a SAF folder, keeps the newest N, "run now". |
| 117 | Drive E2E sync | partial | `DriveBackend` (appDataFolder REST v3) + the same E2E engine are implemented; it needs an OAuth access token for `drive.appdata`, which requires an OAuth client for the published app (no account creation in this round). UI shows it as not yet connected. |
| 118 | WebDAV / Nextcloud sync | done | `SyncEngine` + `WebDavBackend` (MKCOL/GET/PUT, Basic auth); state merged per book (newest wins), notes union with tombstones, collections union, encrypted with the user's passphrase (stored Keystore-encrypted). Not tested against a live server. Local deletions of quotes are not yet propagated (no tombstone table written). |
| 119 | Wi-Fi transfer | done | Own tiny HTTP server (LAN-only, random key in URL, 2 GiB cap, safe names), bilingual drag-and-drop page with progress; files land in the app's Inbox and are imported. |
| 120 | OPDS catalogues | done | OPDS 1.x Atom parser (navigation, acquisition, covers, next page, search template / OpenSearch), 3 free default catalogues + user catalogues, download → import. Own RFC 3986 resolver (OPDS templates break java.net.URI). |
| 121 | Import from other readers | partial | Best effort by design: Moon+ `.po` position files and any JSON with name+progress / quote objects (ReadEra-style), matched by file name then title, never moves progress backwards. The real backup formats are undocumented and were not verified against real files. |
| 122 | Share to Sutoor / open from any app | done | SEND (file), SEND_MULTIPLE, SEND text with a link (downloads then opens), reading-list text; VIEW mime types for all new formats. |
| 128 | App lock + private shelf | done | BiometricPrompt (biometric or device credential), lock immediately/1 min/5 min, content hidden until unlocked; private shelf hidden from every section/search until unlocked, relocks when leaving. |
| 129 | Encrypted vault | done | AES-256-GCM with a non-exportable Android Keystore key (instead of Tink: no extra dependency), files in private storage, originals deleted, "take out" decrypts to a chosen place. Note: reading needs a decrypted working copy in the app's private cache; it is purged on every start and when leaving the vault. |
| 130 | Kids mode with parent PIN | partial | Kids shelf, PBKDF2-hashed 4–8 digit PIN, exit only with PIN, external files blocked, profile switching blocked. A dedicated "friendly kids theme" was not added (theme is Track E's area). |
| 131 | "My data" screen | done | On-device counts, what can leave the device, Open Library + anonymous-stats toggles (stats default off; nothing is collected), full network log (host, purpose, bytes, time). |
| 132 | Full offline mode | done for Track A | `NetGuard` blocks every request made by Track A code (OPDS, Open Library, WebDAV/Drive, shared links). Integrator: other tracks' network code (AI, backend client) must call `NetGuard.check()` / use `NetGuard.open()` so the switch cuts everything. |
| 133 | Delete all my data | partial | Local: typed confirmation → `ActivityManager.clearApplicationUserData()` (DB, prefs, vault, caches; book files untouched). Server-side deletion for Plus accounts is Track F's signed endpoint (not wired here). |

## Files (all under `app/src/main/java/app/sutoor/reader/`)
- `formats/`: `FormatRouter.kt` (new: sniffing + routing), `Archives.kt` (new), `BookSource.kt` (new: archive/image/vault virtual uris), `Chm.kt` (new: ITSF + LZX), `Fb3.kt` (new), `Mobi.kt`, `Rtf.kt`, `WordDoc.kt`, `HtmlBook.kt` (round 1).
- `library/`: `ArabicText.kt`, `LibraryLogic.kt` (duplicates, smart rules, tag colours, folder tree, cover generator), `LibraryStore.kt` (v3 tables), `ReadingList.kt`, `OpenLibrary.kt`, `MiniJson.kt`, `TrackA.kt` (init + hooks).
- `library/ui/`: `TrackAActivity.kt` (hub + router), `AComponents.kt`, `LibraryToolsA.kt` (generated cover, folders, duplicates, smart), `LibraryToolsB.kt` (tags, search, profiles, reading list, archives), `LibraryToolsC.kt` (Open Library).
- `sync/`: `Backup.kt`, `AutoBackup.kt`, `Sync.kt` (state/merge, WebDAV, Drive, engine), `WifiTransfer.kt`, `Opds.kt`, `ImportOther.kt`; `sync/ui/SyncScreens.kt`.
- `privacy/`: `PrefsA.kt` (own prefs file `sutoor_a`), `Privacy.kt` (NetGuard, PrivacyGate, Pin, E2E, KeyCrypto), `Vault.kt` (vault + AppLock); `privacy/ui/PrivacyScreens.kt`, `privacy/ui/TrackAGate.kt` (MainActivity hooks).
- `data/DbTrackA.kt` (migration v3 + `RepoHooks`).
- Strings: `res/values/strings_a.xml` (Arabic) + `res/values-en/strings_a.xml` (English), generated from `work/strings_a.py` (316 strings).
- Tests: `test/.../formats/FormatsTest.kt`, `formats/ChmTest.kt`, `library/ArabicTextTest.kt`, `library/LibraryLogicTest.kt`, `sync/SyncLogicTest.kt`; screenshots `screenshotTest/.../screenshots/TrackAScreenshotTest.kt` (20 screens × teal/light Arabic + English light → `a_*.png`).

## Database
Version **3** (`DbTrackA.VERSION`), block `if (oldVersion < 3) DbTrackA.migrate(db)`, idempotent (guarded ALTERs, IF NOT EXISTS):
books + `sha1, hidden, kids, vault, color, profile_id`; annotations + `profile_id`; new tables `tags, book_tags, ann_tags, smart_collections, profiles, profile_state, search_fts (FTS4), net_log`.
`BookFormat` gained `FB3` and `CB7` (stored by name, additive).

## Shared-file hooks (all marked `// [track-a]`)
- `data/Db.kt`: version → `DbTrackA.VERSION`, v3 migration call, `Repo.sql` + `Repo.touch()`, `RepoHooks` overlay in `refresh()`, profile routing in `saveProgress()`/`setFlag()`, `profile_id` filter/stamp in `annotations()`, `allAnnotations()`, `addAnnotation()`; `BookFormat` FB3/CB7 + readable set.
- `data/LibraryModel.kt`: `RepoHooks.visible` gate in `inSection`, Arabic search/sorts.
- `data/Library.kt`: mime types for new formats (import + share).
- `convert/Converters.kt`: TXT blank-line fix.
- `SutoorApp.kt`: `Backup.applyPending()` before the DB, `TrackA.init()`, BookOpener uses `FormatRouter`/`Archives`/`BookSource` (CONVERTER_VERSION 2).
- `ui/MainActivity.kt`: `TrackAGate.onCreate/onResume/onStop/handleIntent/openSpecial`.
- `ui/SettingsScreen.kt`: 3 rows (Library tools, Backup, Lock & privacy).
- `ui/AboutDocScreen.kt`: "Tags & colour" menu item + sheet.
- `ui/BookCards.kt`: generated cover in `Cover()`.
- `AndroidManifest.xml`: INTERNET, ACCESS_NETWORK_STATE, USE_BIOMETRIC, `TrackAActivity`, DjVu plug-in `<queries>`, VIEW mime types, SEND_MULTIPLE filter.
- `app/build.gradle.kts`: dependencies below.

## Dependencies (all permissive)
| Dependency | Licence | Why |
|---|---|---|
| org.apache.commons:commons-compress:1.27.1 | Apache-2.0 | 7z (CB7, archive browsing) |
| org.tukaani:xz:1.10 | 0BSD / public domain | LZMA/LZMA2 for 7z |
| androidx.work:work-runtime-ktx:2.10.1 | Apache-2.0 | scheduled backups |
| androidx.biometric:biometric:1.1.0 | Apache-2.0 | app lock / private shelf / vault |
| com.google.zxing:core:3.5.3 | Apache-2.0 | reading-list QR |
Not added (deliberately): junrar (UnRAR licence), Apache POI (size; own DOC parser), Tink (Keystore AES-GCM is enough), libmobi/chmlib (LGPL; own readers).

## Known issues / for the integrator
- CHM and MOBI-HUFF are verified only with synthetic fixtures; try real files first.
- WebDAV sync, Drive and Wi-Fi transfer need device/network testing; Drive needs an OAuth client.
- Other tracks must route network calls through `NetGuard` for #132 and read the active profile for per-profile stats (#15).
- Quote tagging UI (Track B screens) and a card-colour badge in the library list (Track E) can use `LibraryStore.setAnnTag()` / `bookColors()`.
- Vault books open through a decrypted copy in private cache (purged at start / on leaving the vault).
- Drawer has no direct entry yet; Track A screens are reached from Settings ▸ Other (Library tools / Backup / Lock & privacy). A drawer item can call `TrackAActivity.intent(ctx, "<page>")` (pages: hub, folders, duplicates, smart, tags, search, profiles, readinglist, covers, archive, backup, sync, wifi, opds, import, privacy, vault, kids, mydata).

## CI
Last green run before this report commit: **38243529282** (commit 18e0f29; build + unit tests + Roborazzi screenshots, artifact `sutoor-screenshots` with `a_*.png`). Earlier green runs: 38243124817 (51436bc, CHM), 38242244809 (8567d97), 38237270314 (first green of round 2).
