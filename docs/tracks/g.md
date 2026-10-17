# Track G — integration (branch `integrate`)

Integrator report for Sutoor 1.0 rc1. Track reports: `docs/tracks/a.md` … `f.md`.

## Merges
`integrate` = main + track-a, track-b, track-c, track-d, track-e, track-f, each merged with an i18n rebuild
(track-a fast-forwarded as the base at `510632e`; `523a977` b, `8d2bcc6` c, `c892b10` e, `5e39e63` d, `be0bf35` f). Track branches are untouched.

## Cross-track wiring (`03ab69a`, fixes `08c0212`, `a6d18af`, `352fe8f`)
All seams live in `app/src/main/java/app/sutoor/reader/integration/` and are called once from `SutoorApp.onCreate`:
- **Plus**: Track D `Entitlements` is the single source for Track E themes/modes, Track B reader tools and Track F tier.
- **Offline / privacy**: Track A #132 full offline mode and #131 network log gate every other track's requests (AI, TTS voices, remote config).
- **Profiles**: Track A #15 family profiles → Track D per-profile stats.
- **Modes + kill switches**: Track E modes (kids, Quran bedtime…) and Track F remote kill switches gate Track D AI/TTS; `Remote` import fixed in `352fe8f`.
- **Surprises / root search / deep links / noterefs**: `LibraryG.kt`, `RootSearch.kt`, `DeepLinks.kt`, `ReaderG.kt`.
- **Licences**: in-app credits `Licences.kt`; repo inventory `docs/LICENSES.md` (Tanzil CC BY 3.0, Media3 1.8.0, WorkManager, Robolectric/Roborazzi test-only, workers-types dev).
- Compile fix: FQN calls shadowed by the `Context.app` extension → imports.

## i18n
`i18n: full 17-locale translations` — 921 new strings × 15 locales merged from line-aligned translator files
(`work/g_tools/tr_merge.py`, 0 placeholder errors), `tools/i18n/i18n.py build` → every locale 1378/1378.
Only strings identical to English are proper nouns (WebDAV, Markdown, Obsidian, Notion).
Locales: ar (default), en, fr, es, de, pt-BR, tr, ru, id, ms, hi, zh-CN, ja, fa, ur, he, ckb.

## CI
- Actions artifact storage hit the quota (≈15 GB of old screenshots). Deleted all artifacts except the newest integrate APKs;
  uploads are now `continue-on-error` with `retention-days: 5`, so a full quota no longer turns a green build red.
- Green runs on `integrate`: **build 38386028085** (9db8ca6, unit tests incl. I18nResourcesTest + Roborazzi),
  **backend 38386002903** (9db8ca6), **admin 38383900681** (a9821fe; `admin/` unchanged after it). Earlier green: build 38383897416,
  backend 38383903612 / 38382679076. g-wip build 38266466957 was green; branch `g-wip` deleted.
- Since the artifact quota is still counted as full until GitHub recalculates (6-12 h), `build.yml`/`admin.yml` take optional
  `workflow_dispatch` inputs `release_id` + `shots` and upload the APK (and chosen screenshots) to a private **draft** release
  via `tools/ci/release-upload.sh`. Draft release id 411554328 (tag v1.0.0-rc1, unpublished).

## Screenshot audit (Roborazzi, integrate be0bf35 → 232 PNGs)
Arabic/RTL, dark (teal/AMOLED/lapis…), kids and Quran-bedtime modes, 200 % font, 12 locales reviewed.
- No clipping, overlap or wrong mirroring in product screens; back arrows, chevrons, switches and sliders mirror correctly in RTL.
- English fallbacks visible in non-Arabic locales (Design hub, Listening/AI rows) — fixed by the translation merge above.
- Home greeting (`Surprises.Greeting`, Track E) was hard-coded Arabic/English, so French/Hebrew/… showed "Good morning" — now 5 `g_greet_*` resources in all 17 languages (`9db8ca6`).
- Notes, not changed: audiobook seek bar mirrors in RTL (Material suggests media timelines stay LTR); horizontally scrolling
  chip rows (speed, sleep timer, AI actions) are cut at the edge by design; at 200 % font the reader settings card scrolls
  under its sticky footer without a divider. The `42%` chip in `f_card_en_light` is a test fixture string, not app UI.

## rc1
Reader `1.0.0-rc1` (versionCode 100), admin `1.0.0-rc1` (versionCode 100), both debug builds signed with the committed
debug-only key `signing/debug.jks`. Built by build 38386028085 / admin 38383900681, taken from the draft release:
`work/out/Sutoor-v1.0-rc1-debug.apk` (sha256 dd5438e5…5669), `work/out/SutoorAdmin-v1.0-rc1-debug.apk` (sha256 19a9ac93…a5d6),
12 screenshots in `work/out/rc1_shots/` (Arabic, English, fr, ja, he).

## What remains
- Release signing (`keys/sutoor.jks`, admin keystore) and a release build; Play Console account, billing, AI provider keys,
  Cloudflare production deploy and publishing all need Omar's OK.
- Real-device pass of audiobook playback, OCR, and sync against the deployed backend.
- Notes export (`reader/b/NotesExport.kt`) writes Arabic or English headings only ("Bookmarks", "Note:", "Author") — fine for rc1, localize later.
- Delete the draft release 411554328 once the artifact quota recovers (or keep it as the internal rc1 drop).
- Optional: keep the media seek bar LTR in RTL; divider above the reader settings footer.

## rc3 (1.0.0-rc3, versionCode 103)
- Polish: notes-export headings in 17 locales; audiobook seek bar and transport buttons LTR in RTL; settings-card footer divider.
- New: report an AI answer (flag on every AI result, offensive/wrong/other + note), stored locally and sent fail-open to `/v1/feedback` (`ai_report`). "Delete all my data" also clears the stored reports.
- Release hardening: R8 + resource shrinking, keep rules, `RemoteNet` → `NetGuard` called directly, keystore env vars, AAB ABI+density splits.
- Tests: reader 222/222, admin 8/8 (debug), backend 24/24.
- Outputs (work/out, not in git):
  - `Sutoor-v1.0.0-rc3-release.apk` 66,814,663 B, sha256 1b360d00…7420, signer CN=Sutoor (50ee11fc…7e18), vc 103. Rebuilt per RELEASE.md quirk.
  - `Sutoor-v1.0.0-rc3.aab` 48,810,195 B, sha256 7958c417…2822, signed SUTOOR.
  - `Sutoor-v1.0.0-rc3-debug.apk` 97,265,989 B, sha256 52da3817…8e25, debug cert a78e2cb8… (= rc2).
  - `SutoorAdmin-v1.0.0-rc3-debug.apk` 16,583,765 B, sha256 93c7a264…d4e0, debug cert a78e2cb8… (= rc2).
- R8 mapping check (reader): org.readium kept (1560/1598 unrenamed), com.shockwave.pdfium 9/9, tesseract 11/11, pdfbox 731/731, NetGuard kept.
- Play publishing deferred by Omar (2026-10-15); docs/PLAY are drafts only.
