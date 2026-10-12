# Track D — TTS/audio, AI, stats/goals, Plus entitlements (round 2 report)

Branch `track-d`, worktree `work/tracks/d`. Last green CI: **38256886078** (commit 4e94eb8; a final one-line polish commit after it — see git log) (build + unit tests + Roborazzi).
All code compiles on CI; device-only behaviour (TTS engine, MediaSession, MediaCodec export, widgets on a launcher) is
compiled and wired but was not exercised on a real phone.

## Features
| # | Feature | Status | Notes |
|---|---|---|---|
| 90 | Read-aloud player + sleep timer | done | System voices over Readium content; skip footnotes / headings; speeds 0.5×…3× (overlay button now uses `TtsSpeeds`); sleep presets 5–90 min + **end of chapter** + fade-out over the last 45 s (TTS volume param); listening sheet from the TTS bar (Tune icon) and reader menu. |
| 91 | Arabic voice manager | done | Lists installed voices ranked by quality/offline (`VoiceRanker`), localized locale names, test button, default voice + **per-book voice and speed**, guide + deep link to install better voices. |
| 92 | Spoken-sentence highlight | done | Sentence-level locators (`Sentences.ranges`) → Readium decoration; toggle. |
| 93 | Pronunciation dictionary | done | Editor in listening sheet/hub; `Lexicon.apply` before every utterance and in audio export. |
| 94 | Background + lock screen (Plus) | done | `ReadAloudService`: foreground `mediaPlayback` service, framework `MediaSession` (lock screen, headset/Bluetooth buttons), MediaStyle notification, audio focus, wake lock; controls through `TtsBridge`. Free = foreground only with screen kept on (reader pauses on `onPause` unless `keepPlaying()`). POST_NOTIFICATIONS asked when enabled. |
| 95 | Chapter → audio file (Plus) | done | `AudioExport`: `synthesizeToFile` per ≤3900-char chunk → WAV parts streamed through MediaCodec AAC-LC → M4A (MediaMuxer) → Music/Sutoor (MediaStore, Android 10+) or app music dir (8–9). Progress + cancel in the sheet. |
| 96 | Audiobook ⇄ text sync (Plus, experimental) | partial | Link an audiobook to an ebook, add manual anchors, linear interpolation (`AudioSyncMap`); "open in the book" jumps the reader to the interpolated progression (`TrackDReaderExtras.PROGRESSION`), "↔" seeks audio to the current reading position. Multi-file books use a file-index×1 day timeline, so put at least one anchor per file. No automatic alignment. |
| 97 | Voice by paragraph language | done | `LangSwitch.languageFor` per item; per-book voice only applies to the book's language. |
| 98 | MP3/M4B audiobook player | done | Media3 ExoPlayer in `AudiobookService` (MediaSessionService); pick files or a folder (natural order), M4B Nero `chpl` chapters read from `moov` only, chapters list, ±30 s, speeds, sleep timer, remembered position per book, recents. Free plays while the screen is open; background = Plus (`AUDIOBOOK_BACKGROUND`). QuickTime text-track chapters not parsed. |
| 99 | Explain / simplify selection | done | Selection menu item "AI" (hidden when AI is off) → sheet; MSA or Egyptian; honest quota pill (3/day free, 60 Plus, unlimited with own key). |
| 100 | Chapter summary with page cites | done | Numbered sentences → model cites [n] → pages (chips jump to page); offline TextRank fallback with localized page marks. |
| 101 | Ask the book | done | On-device BM25 index (`BookText` + `Bm25`), only top 5 excerpts are sent; spoiler-free switch (read part only) on by default; offline = cited passages. |
| 102 | Who is this? (no spoilers) | done | Read pages only; offline = mentions in context. |
| 103 | Quiz / flashcards from quotes | done | Model Q/A cards; offline cloze cards; flip-card UI. |
| 104 | "Previously in the book…" | done | After N days away (2/3/7/14, setting) the sheet opens with a recap of the last pages (AI for Plus, on-device TextRank otherwise). |
| 105 | Study outline export | done | Chapters + quotes/notes as Markdown (free); one AI line per chapter for Plus; shared via share sheet. |
| 106 | AI kill switch + visible quota | done | Master switch hides menu items/sheet and blocks every request (`AiClient.gate`); also honours Track E reading modes via `TrackDModes.aiAllowed`. |
| 107 | On-device fallbacks | partial | TextRank summary/recap, BM25 passages, mentions, cloze cards all work offline / when quota is spent. **ML Kit on-device translation not added**: ML Kit is under Google's ML Kit terms, not one of the allowed licences (rule 3) — translation offline hands the text to an installed translator app instead. |
| 108 | Reading sessions | done | `SessionRecorder` (idle-capped active time, distinct positions, words by language) in the reader; own DB `sutoor_stats.db`, per active profile. |
| 109 | Daily goal + streak with freeze days | done | Minutes or pages; goal dialog; 1 freeze day earned per 7 goal days (max 2), auto-applied (`Streaks.autoFreeze`). |
| 110 | Personal time left | done | "N min left in chapter · M in book" chip under the reader top bar (when controls show) and in the book-stats sheet, at the user's own wpm per language. |
| 111 | Heatmap + year card (Plus) | done | 26-week heatmap (RTL-mirrored), "My year in books" for the Gregorian **and Hijri** year, shareable 1080×1350 PNG (`YearShare`). Free users see a locked teaser. |
| 112 | Plans & challenges | done | Yearly book count, Ramadan khatma (Umm al-Qura dates via `java.time.chrono.HijrahDate`), finish-a-book-by-date; Hijri date + "Ramadan in N days" line. `IslamicCalendar.shouldSuggestRamadan` is ready for a proactive prompt (integrator/Track E surface). |
| 113 | Home-screen widgets | done | Continue reading, streak + today's goal, quote of the day. Plain RemoteViews `AppWidgetProvider`s instead of Glance (no new dependency); refreshed after every session and every 3 h. |
| 114 | Per-book stats in "About document" | done | `BookStatsCard` (total time, sessions, speed, ETA, started) in About document + reader menu ▸ "This book's stats". |

Plus entitlements: `plus/Entitlements.kt` — single `Entitlements` interface + `PlusFeature` enum; `DebugEntitlements` (persisted toggle, shown only in debug builds under hub ▸ AI ▸ Sutoor Plus). No billing code, no products, no keys.

## Files (all under `app/src/main/java/app/sutoor/reader/`)
- `plus/Entitlements.kt`, `plus/Bridges.kt` (TrackDNet, TrackDProfile, TrackDModes seams)
- `tts/`: `TtsLogic.kt`, `TtsConfig.kt`, `TrackDReader.kt` (reader glue), `ListenUi.kt`, `ReadAloudService.kt`, `AudioExport.kt`, `Audiobook.kt`, `AudiobookUi.kt`, `TrackDWidgets.kt` (widgets, QuoteOfDay, TrackDPermissions)
- `ai/`: `AiLogic.kt`, `AiClient.kt`, `AiEngine.kt`, `BookText.kt`, `AiSheet.kt`, `AiSettingsUi.kt`
- `stats/`: `StatsLogic.kt`, `TrackD.kt` (PrefsD `sutoor_d`, StatsDb), `StatsData.kt` (SessionRecorder, IslamicCalendar, StatsSnapshot, TrackDStats), `StatsUi.kt` (stats page, GoalRing, HeatGrid, YearCard, BookStatsCard), `TrackDActivity.kt` (hub + goal/plan dialogs, AudioSleep), `YearShare.kt`
- `reader/Tts.kt` (rewritten in round 1; round 2 adds `volume`, `onSpoken`, `voices()`, `engine`)
- Resources: `res/values/strings_d.xml` (Arabic), `res/values-en/strings_d.xml` (generated from `tools/track-d/strings_d.tsv` by `tools/track-d/gen_strings.py`), `res/layout/d_widget_*.xml`, `res/xml/d_widget_*_info.xml`, `res/drawable/d_widget_bg.xml`
- Tests: `test/.../TrackDTtsTest.kt`, `TrackDAiTest.kt`, `TrackDStatsTest.kt`, `TrackDRound2Test.kt` (recorder, Hijri/Ramadan, stats model, export chunks, audiobook helpers, quote of day). Screenshots: `screenshotTest/.../TrackDScreenshotTest.kt` → `d_*.png` (stats free/Plus/empty teal+light, book stats, AI sheet: selection/explain/offline summary/quota/Quran guard/ask/cards, AI settings proxy/key/off, listening sheet free + Plus export, listening hub, audiobook player/empty, English stats/AI/listening).

## Dependencies
- `androidx.media3:media3-exoplayer:1.8.0`, `androidx.media3:media3-session:1.8.0` — Apache-2.0. Nothing else (MediaSession for TTS, AAC export, widgets are framework APIs).

## Database
- **Db.kt untouched** (no v5 used). Track D keeps its own SQLite file `sutoor_stats.db`, now **version 2**: `sessions(+profile)`, `finished(book_id, day, profile, PK(book_id, profile))`, migration from v1 in `StatsDb.onUpgrade`. Prefs in own file `sutoor_d`; entitlement toggle in `sutoor_plus`; encrypted own AI key in `sutoor_ai_key` (Keystore AES-GCM).

## Shared-file hooks (all marked `// [track-d]`)
- `reader/ReaderActivity.kt`: imports; `trackDr` field; create + `attach(container.parent)` after open; `onLocator` in the locator collector; selection-menu item 1009 "AI"; `onPause` (keep TTS for Plus background, record session), `onResume`, `trackD(action)` override, `close()` in `onDestroy`.
- `reader/ReaderState.kt`: `ReaderHost.trackD(action: String) {}` default method (fakes need no change).
- `reader/ReaderOverlay.kt`: menu items "AI tools" (only when AI on) / "Listening settings" / "This book's stats"; TTS bar speed button uses `TtsSpeeds` (to 3×) + Tune icon → listening sheet.
- `ui/SettingsScreen.kt`: one NavRow under Reading → `TrackDActivity`.
- `ui/AboutDocScreen.kt`: one `item { BookStatsCard(...) }`.
- `AndroidManifest.xml`: INTERNET, FOREGROUND_SERVICE(+_MEDIA_PLAYBACK), POST_NOTIFICATIONS, WAKE_LOCK; `TrackDActivity`, `ReadAloudService`, `AudiobookService` (exported for Media3 controllers), 3 widget receivers.
- `app/build.gradle.kts`: the two Media3 deps.

## Integrator bridges (one line each in `SutoorApp.onCreate`)
- Track A offline mode #132: `TrackDNet.guard = { purpose, host -> NetGuard.check(purpose, host) }` (adapt to NetGuard's real signature) and `TrackDNet.log = { p, h, b -> NetLog.add(...) }`. Every Track D request goes through `TrackDNet.open()`; AI refuses with "offline" when blocked.
- Track A profiles #15: `TrackDProfile.active = { TrackA.prefs.s.value.activeProfile }` — sessions/finished/streak/stats are scoped to it.
- Track E Plus gate: `PlusAccess.source = PlusSource { Plus.of(app).isPlus.value }`; Track B: `ReaderB.isPlus` → same. When Play Billing is approved, replace `DebugEntitlements` inside `Plus.of()` only.
- Track E surprises: streak badges / first 1000 pages / year recap read `TrackDStats.snapshot(ctx)` (`metDays`, `frozen`, `readingDays`, `totalPages`, `streak`) or `TrackDStats.readingDays(ctx)` / `totalPages(ctx)`.
- Track E modes: `TrackDModes.aiAllowed = { ModeController.flags.value.aiAllowed }`, `TrackDModes.onTtsStarted = { Ambience.onTtsStarted() }`, `TrackDModes.backgroundAudio = { SutoorHaptics.backgroundAudio = it }`.
- Track F backend: `/v1/ai` contract matches (`{install, task, system, prompt}` → `{text}`; 429 = quota, 503 = not configured → on-device fallback). Set `PrefsD.aiProxyUrl` (hub ▸ AI) or ship it from remote config once the Worker is deployed (not deployed by Track D).
- Library drawer/home entry to the hub: `TrackDActivity.intent(ctx, "stats" | "listen" | "ai" | "audiobooks")`.

## Known issues / not done
- No real AI provider key ships or was configured (none approved); proxy URL empty → honest "server not live" note, own-key path works with any OpenAI-compatible endpoint.
- #107 ML Kit translation not added (licence); #96 sync is manual/experimental; #113 is RemoteViews, not Glance.
- Per-book TTS speed is applied when reading starts and from the listening sheet; the TTS-bar speed button changes the global speed for the session.
- The own-key field is a plain text field (not masked) while typing; the stored key is encrypted and only a preview is shown.
- Device-only paths (MediaSession, MediaCodec export, widgets on launchers, notification permission flow) are untested on hardware.
