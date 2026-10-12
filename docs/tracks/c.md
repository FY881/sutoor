# Track C — Arabic & languages (features #56–81) — report (round 2, 2026-10-12)

Branch `track-c`, worktree `work/tracks/c`. All code in `app/src/main/java/app/sutoor/reader/i18n/`.
Last green CI run: **38253929700** (commit 28e2541; earlier greens 38252946287, 38251426772, 38247214860) — build + unit tests + Roborazzi screenshots.

## Foundation (asked in the brief)
| Item | Status | Where |
|---|---|---|
| ur, he (iw), ckb (b+ckb) translations | **done** — 380 legacy strings + all track-C strings each | `tools/i18n/translations/{ur,iw,b+ckb}.json` |
| All 15 non-ar/en locales complete | **done** — 457/457 strings incl. plurals (`tools/i18n/coverage.json`) | `translations/*.json`, `merge_c.py` |
| Generator JSON → `values-<q>/strings*.xml` | **done** — aapt2 escaping (`' " & < > @ ?`, newlines, leading/trailing spaces), placeholder + stray-% + CLDR-plural validation (exit 1), English fallback for missing keys, coverage report, rerunnable over every `strings*.xml` | `tools/i18n/i18n.py`, `tools/i18n/README.md` (integrator steps) |
| Fail build/test on placeholder mismatch | **done** — `I18nResourcesTest` (placeholders, stray %, unknown keys, plural categories, every locale has every key, locales_config = 17) | `app/src/test/.../i18n/I18nResourcesTest.kt` |
| `locales_config` with 17 languages | **done** (generated; tags ar en fr es de pt-BR tr ru id ms hi zh-CN ja fa ur he ckb) | `res/xml/locales_config.xml` |
| Language picker: Auto + native names | **done** — Settings › Language: "Automatic (follows phone: X)" + 17 rows in their own script/direction with the name in the UI language beneath; `AppCompatDelegate.setApplicationLocales` | `LanguagePage.kt`, `UiLanguages.kt` |
| ReaderThemes names as resources | **done** — `c_theme_*` ×15 in 17 languages; `ReaderTheme.localizedName(ctx)` | `ThemeNames.kt` |
| Pseudo-locales in debug | **done** — `isPseudoLocalesEnabled` on debug; en-XA / ar-XB rows in the picker (debug only) | `app/build.gradle.kts` |
| Plural rules | **done** — `<plurals>` c_books/c_minutes/c_selected/c_words_due in all 17 languages with CLDR categories (Arabic 6 forms); used for "n selected" and sleep-timer minutes; `PluralRules` mirror + tests | `strings_c.xml`, `PluralRules.kt` |

## Features #56–81
| # | Feature | Status | Notes / files |
|---|---|---|---|
| 56 | Root-aware (morphological) search | **partial** | ISRI light stemmer re-implemented (`ArabicMorph.stem/findByRoot`, «الكتاب/يكتبون/كتابه»→«كتب», tested). Wired for dictionary lookup keys; in-book search still goes through Readium's substring search (no regex/stem hook in StringSearchService) — integrator/track B can call `ArabicMorph.findByRoot` on resource text. |
| 57 | Search & highlight ignoring tashkeel/hamza | **done** | `ArabicText.normalize/find/contains` (original-text ranges for highlight). Library search, quotes, dictionary list use it; in-book search passes `diacriticSensitive=false, caseSensitive=false` to Readium. |
| 58 | Show/hide diacritics | **done** | Reader text layer (JS, reversible, file untouched) + global setting + per-book override on About-document. |
| 59 | Light diacritics | **done** (Free here; plan says Plus — gating left to track F's entitlement) | keeps shadda, tanwin and the passive-voice damma. |
| 60 | AI auto-diacritise selection | **partial** | Guard ready: `ReligiousGuard.allowAutoDiacritics()` refuses Quran; the AI call itself belongs to track D's AI client (not wired here). |
| 61 | Arabic-Indic / Persian / Latin digits | **done** | Settings › Language › Digits (Auto by locale, Maghreb→Latin); applied to reader header/page indicators via `localDigits`; `Numerals` API for stats (track D). |
| 62 | Kashida justification | **done** (heuristic) | JS measures each justified Arabic line and fills ~85 % of its slack with tatweel at joining points; skips Quran/verse; recomputed on layout change. Opt-in switch. |
| 63 | Auto direction per paragraph | **done** | `dir=auto` on blocks without explicit dir (reversible). |
| 64 | Root & pattern | **partial** | Engine done (`root`, `pattern` «مكتوب»→«مفعول», `siblings`, tested, shown in screenshot). Long-press popup in the reader not wired (selection menu is track B's `TextActions`). |
| 65 | Classical verse layout | **done** | Detects hemistich pairs (*** / … / ٭ / tab / wide gap) → two justified halves; reversible. |
| 66 | Quran detection & protected display | **done** | ﴿﴾ / U+06DD / Uthmani alef-wasla+dense marks → `sutoor-quran` block: Amiri (mushaf) font, never stripped/stretched, `data-sutoor-quran` for TTS/AI. `Quran.looksQuranic` + `isVerbatimQuran` for Kotlin callers. Amiri Quran font itself not bundled (uses bundled Amiri). |
| 67 | Verse-reference resolver | **done** | «(البقرة: 255)», «[آل عمران، الآية ١٩]», «(2:255)», «(Al-Baqara 255)», ranges; rejects «(ص 45)» (page) and out-of-range verses. Links open an in-app sheet with the verbatim **Tanzil Uthmani** text (bundled unchanged, CC BY 3.0, with attribution + tanzil.net link). |
| 68 | AI guardrails for religious text | **done (API)** | `ReligiousGuard.check()` + `SYSTEM_RULES`, used by `ContextTranslate.prompt`; track D must call it before AI requests (documented). |
| 69 | Offline Arabic monolingual dictionary | **partial** | FTS4 engine in own DB `sutoor_i18n.db`, lookup by normalised form + root, pack catalog, import of TSV packs from Settings. No hosted data pack yet (needs the pack catalog #194 / publishing). |
| 70 | Offline Arabic⇄English dictionary | **partial** | same engine/catalog (Wiktionary CC BY-SA pack defined); data pack not published. |
| 71 | Contextual translation | **partial** | `ContextTranslate.prompt` (with religious guard) for track D's AI quota; existing system translate intent remains the offline fallback. ML Kit not used (its terms are not an OSI licence). |
| 72 | Vocabulary bank with SRS | **done** | Every looked-up word becomes an SM-2 card; review (Again/Hard/Good/Easy) and Anki TSV export in Settings › Language. Plus gating left to track F. |
| 73 | Interlinear glosses | **partial** | `Interlinear.ruby()` (ruby markup from dictionary glosses, tested); not injected into the reader yet (needs installed dictionaries). |
| 74 | Bilingual parallel reading | **partial** | Chapter alignment `ParallelAlign.align` (handles merged/split chapters, tested). Side-by-side two-navigator UI not built. |
| 75 | 17 UI languages, 5 RTL | **done** | see Foundation. |
| 76 | Per-book direction auto/RTL/LTR/vertical | **done** | About-document chips; overrides global reader direction in `EpubPreferences` (vertical via ReadiumCSS). |
| 77 | Fonts per script | **partial** | Per-language CSS font stacks injected (Nastaliq for Urdu with line-height 2.2, Hebrew, Devanagari, CJK system fonts) when the user keeps the original font; `ScriptFonts` catalog. Downloadable OFL packs (Vazirmatn, Frank Ruhl…) need the pack catalog (#194) — not done. |
| 78 | Hyphenation by language | **done** | `lang` passed to Readium + `<html lang>` set when missing; hyphenation forced off for ar/fa/ur/ckb/he/CJK (switchable). |
| 79 | Book language auto-detection | **done** | Own detector (scripts + Persian/Urdu/Sorani letter signatures + stop-words; tested on 11 languages); learns language from page text when metadata lacks it → drives direction, hyphenation, fonts, TTS voice. |
| 80 | Hijri & local calendars | **done** | Umm al-Qura via `android.icu.util.IslamicCalendar` on device, tabular fallback, ±2-day offset, `isRamadan`; Persian (Jalali) calendar; Settings › Language › Calendar with live preview; `Calendars.format` for stats/plans (track D). |
| 81 | Offline dictionaries for other languages | **partial** | catalog (FreeDict/Wiktionary fr/es/de/tr/fa/ur/ru) + import; packs not published. |

## Files
New (package `app.sutoor.reader.i18n`): `UiLanguages.kt, PluralRules.kt, I18nPrefs.kt, Numerals.kt, Calendars.kt, ThemeNames.kt, LanguagePage.kt, ArabicText.kt, ArabicMorph.kt, QuranMeta.kt (generated from Tanzil metadata), Quran.kt (refs, verse sheet, ReligiousGuard), I18nJs.kt (reader text layer), I18nReader.kt (glue), LanguageDetect.kt, Learning.kt (SM-2, I18nDb, dictionaries, ParallelAlign, Interlinear, ContextTranslate, ScriptFonts), LearningSection.kt, BookLanguageSection.kt`.
Resources: `values/strings_c.xml`, `values-en/strings_c.xml`, generated `values-{fr,es,de,pt-rBR,tr,ru,in,ms,hi,zh-rCN,ja,fa,ur,iw,b+ckb}/strings.xml + strings_c.xml`, `xml/locales_config.xml`, `assets/quran/tanzil-uthmani.txt.gz` (286 KB).
Tools: `tools/i18n/i18n.py`, `tools/i18n/merge_c.py`, `tools/i18n/README.md`, `tools/i18n/translations/*.json`, `tools/i18n/coverage.json`.
Tests: `app/src/test/.../i18n/{I18nResourcesTest, CalendarsNumeralsTest, ArabicTextTest, QuranLangTest, LearningTest}.kt`; screenshots `app/src/screenshotTest/.../screenshots/TrackCScreenshotTest.kt` (c_*.png: ar, ur, he, ckb, fa, en, fr, ja, hi, ru, de).

## Dependencies & data licences
No new Gradle dependency. Data: **Tanzil Quran text (Uthmani 1.1) + quran-data metadata — CC BY 3.0**, shipped verbatim with its copyright block; attribution shown in the verse sheet (string `c_verse_source`) — add to `docs/LICENSES.md` and the in-app licences line at integration. ISRI stemmer, SM-2, jalaali algorithms re-implemented from their papers (no code copied).

## DB version
`Db.kt` untouched. Track C uses its own SQLite file `sutoor_i18n.db` (v1: `srs`, FTS4 `dict`, `dict_installed`) and SharedPreferences `sutoor_i18n`.

## Shared-file hooks (all marked `// [track-c]`)
- `reader/ReaderActivity.kt`: imports; verse-link interception in `onExternalLinkActivated`; `I18nReader.attach(...)` after the navigator is created; `EpubPreferences` `hyphens`/`language`/`readingProgression`/`verticalText`; TTS language; in-book search options.
- `reader/ReaderSettingsCard.kt`: theme names via `localizedName(ctx)`.
- `reader/ReaderOverlay.kt`: `localDigits(...)` on header section line, bottom page label, footer indicator; sleep-timer plural.
- `ui/SettingsScreen.kt`: "language" page → `LanguagePage`; `languageLabel` → native name; sleep-timer plural; colour-mode names via `localizedName`.
- `ui/AboutDocScreen.kt`: `BookLanguageSection` item.
- `ui/LibraryScreen.kt`: "n selected" plural; quotes/dictionary filters via `ArabicText.contains`.
- `data/LibraryModel.kt`: `search` via `ArabicText.contains`.
- `data/Prefs.kt`: comment only (language now any of 17 tags).
- `app/build.gradle.kts`: `isPseudoLocalesEnabled = true` in debug.

## Known issues / notes for the integrator
- After merging A/B/D/E/F: run `python3 tools/i18n/i18n.py build`, then `missing <q>` per locale and translate their `strings_<x>.xml` (fallback is English until then; `I18nResourcesTest` stays green because fallbacks are written).
- The reader text layer edits WebView text nodes (diacritics/kashida/verse links): Readium highlight/TTS offsets computed while diacritics are hidden refer to the displayed text. Default is "Show", so nothing changes unless the user opts in.
- Robolectric renders some Arabic-script glyphs (e.g. Sorani ە) unshaped in screenshots; on device they shape correctly.
- Plus-tier gating (#59, #60, #64, #72, #73, #74) is not enforced here; entitlement checks belong to track F.
