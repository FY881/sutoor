# Track E — Design 2.0, themes, modes, surprises (Sutoor 1.0, round 2)

Branch `track-e`, worktree `work/tracks/e`. **Last green CI run: 38250173862** (commit 48f89da — build + unit tests + Roborazzi screenshots).
Earlier green runs this round: 38246639393, 38249559755, 38249715631, 38249857006.

Entry point: Settings ▸ «التصميم والثيمات والأوضاع» → `ui/design/DesignActivity` (hub: Themes · Theme builder · App icon · Motion & haptics · Modes · Surprises).

## Status per feature

| # | Feature | Status | Notes |
|---|---|---|---|
| 134 | Liquid Glass design system | done (P0 ✅ verified + 2.0) | Adaptive tint (smallest tint alpha keeping text ≥ 4.5:1 over every mesh blob, `ThemeFactory`/`ColorMath.adaptiveTintAlpha`), rim light follows device tilt (`GlassLight`, ±15°, off with reduce motion / battery saver / reduce transparency, hooked in `drawGlassRim`), «reduce transparency» → solid surfaces, grain 4 % dark / 2.5 % light. The "max two live-blur layers" budget is a guideline for screens, not enforced in code. |
| 135 | 24 app themes (12 Free + 12 Plus) | done | `AppThemes` (§5.1 exact colours) → `ThemeFactory` builds Glass + M3 scheme with its own mesh; legacy ids (teal/classic/light/dark/system) keep their v0.3 rendering. Plus themes gated by `PlusAccess`. Gallery with live miniature previews. |
| 136 | 15 page colour modes | done (P0 ✅ verified) | `reader/Looks.kt` already has the 7 ReadEra + 8 Sutoor modes; unchanged. |
| 137 | Custom theme builder (Plus) | partial | Page, text, links, selection, accent, glass tint, 3 mesh colours; live WCAG gate (save blocked < 4.5:1), one-tap auto-fix to nearest passing colour, dark/light counterpart (HSL flip + fix, no HCT dependency), live Arabic + Latin preview, export (copy/share JSON) and import from clipboard. **Missing:** default-font picker in the UI (field exists in the JSON), QR export. |
| 138 | Material You | done (P0 ✅) | "System" theme turns dynamic colour on; switch on the Themes page. |
| 139 | App icon variants | done | 11 activity-aliases (brand «original» + the 10 of §3.5; «petrol» = gold «س» on #005C75), exactly one enabled, Plus icons gated, all adaptive with a monochrome layer. **MAIN/LAUNCHER moved from MainActivity to the aliases.** |
| 140 | Fluent 3D emoji 90 → 160 | partial | `EmojiRules` (where allowed/forbidden, 20/28/48/96 dp ladder, kids-safe subset) done; the 70 extra MIT WebP assets were not added (still the ~90 existing `E3`). |
| 141 | Haptics language | done (API + settings) | `SutoorHaptics` (CLOCK_TICK / CONFIRM / REJECT / SEGMENT_TICK / success composition, SDK fallbacks, off switch, silent during background TTS via `SutoorHaptics.backgroundAudio`). Used in Track E screens. Reader call sites (page turn, bookmark, quote) are Track B code → integrator adds `SutoorHaptics.perform(view, HapticEvent.X)`. |
| 142 | Motion system | partial | `Motion` tokens (120/220/360 ms, springs 400/0.82 and 220/0.9, reduced = 90 ms fade honouring system animator scale), `CoverTint.extract` (own palette extraction for the cover-tinted mesh, no androidx.palette). **Not done:** shared-element cover→reader transition (needs Library/Reader activities of A/B). |
| 143 | Per-script type ladder | partial | `ScriptScale` (§3.7 table: UI font, reading fonts, line height, size delta; by language tag or by text sample incl. Urdu/Persian letters). Applying it to the reader CSS is a Track B/C integration. |
| 144 | Adaptive layout | partial | `AdaptiveLayout.kind` (WindowSizeClass breakpoints + tabletop) and `AdaptivePanes` scaffold; not yet wrapped around LibraryScreen (Track A's screen). |
| 145 | Finish-book celebration | partial | `FinishCelebration` + `FinishCard` (duration, sessions, best quote, one-tap rating) + `GlassConfetti` 1.2 s (none in Quran mode → optional khatm du'a, none with reduce motion). Trigger at 100 % lives in the reader → integrator. |
| 146 | Streak badges 7/30/100/365 | partial | `Streak.compute` (freezes instead of breaking, no guilt copy), `newBadge`, `BadgeCard`. Reading-day data comes from Track D stats → integrator. |
| 147 | Ambient sounds | done | Rain, quiet library, fireplace (free) + waves (Plus), **synthesised on device** (`Synth`, filtered noise) instead of CC0 recordings: no assets, no licence question. Refused in Quran mode; `Ambience.onTtsStarted()` for Track D. |
| 148 | Quote of the day | done (widget missing) | From the user's own quotes, stable per day, never the same two days in a row; card on the Surprises page + optional morning notification (user picks the hour, POST_NOTIFICATIONS asked only then, inexact daily alarm, re-armed after boot). Home-screen widget not done. |
| 149 | Automatic seasonal themes | done | `SeasonalCalendar` (Umm al-Qura via java.time HijrahDate): Ramadan, last ten nights, Eid al-Fitr/al-Adha, winter, World Book Day, Arabic Language Day; suggest-once per season (`SeasonalSuggest`, `SeasonalSuggestCard`), switch to turn off. Placing the suggestion card in the library is an integrator hook (`DesignPrefs.setFlag("season_ok_<key>")` on «Try it»). |
| 150 | «A letter from the past» | partial | `FromPast` logic + `FromPastCard`; needs the reader's book-open hook (last-opened time + first quote) → integrator. |
| 151 | Easter eggs | done | Searching «سطور»/"Sutoor" in the library shows an animated square-Kufic «سطور» (hook in LibraryScreen); 7 taps on the About logo open the open-source thanks list (hook in SettingsScreen). Both switchable. |
| §3.4 | Page-turn styles | tokens only (by design) | Track B already renders slide/fade/curl; Track E keeps `PageTurnStyle` + `PageTurnRules.effective` (Quran/scroll → none, reduce motion → fade, curl Plus-only) for the integrator to feed into B's renderer. The round-1 duplicate overlay was removed. |
| §4 | 11 modes | partial | `modes/`: `ReadingMode` (11), `ModeRules` (exclusions, merged `ModeFlags`, reader overrides, exact snapshot/restore persisted in `sutoor_modes`), `ModeController`, Modes page, Quick Settings tiles (Focus, Night). Working now: theme switches (kids/Ramadan/night), reader setting changes + exact restore, focus timer, kids exit by arithmetic question + daily limit setting, night/Quran auto switches, Ramadan khatma plan. **Integrator/other tracks:** reader must read `ModeController.flags` (hide bars, focus line, warm-light overlay, bottom-half taps, big player); AI/TTS (D) must honour `aiAllowed`/`ttsAutoAllowed`; library (A) `deleteAllowed`/`externalLinksAllowed`; Exam has `ExamPlanner` logic but no plan screen; Learner/Audiobook only set flags. Amiri Quran font not bundled → Quran mode uses Amiri. |
| §5 | Themes & colours | done | 24 themes, 4 seasonal + 2 one-day themes, kids theme, 8 accents (§5.3) with auto-nudge to ≥ 3:1, quote colours list. |
| §7 | 17 surprises | see below | One switch per surprise + master switch (`SurprisePrefs`, file `sutoor_surprises`). |

§7 detail: 1 finish ✔ UI (trigger: integrator) · 2 streak ✔ logic+UI (data: D) · 3 first 1000 pages ✔ logic+card (data: D) · 4 year recap ✔ logic+cards (Gregorian or Hijri end; heat-map Plus version not done) · 5 quote of day ✔ · 6 letter from the past ✔ logic+card (trigger: integrator) · 7 quote share cards → Track B's `QuoteCard` (not duplicated) · 8 ambience ✔ · 9 seasonal ✔ · 10 cover-tinted mesh: extraction ✔, reader wiring: integrator · 11 greeting ✔ `GreetingLine` (placement above «Reading now»: integrator) · 12 comeback ✔ logic + `ComebackChip` (placement: integrator) · 13 generated cover → done by Track A · 14 last ten nights ✔ theme + doubled plan option · 15 easter eggs ✔ · 16 paper sound ✔ synthesised, off by default (`PageSound.play`, call from B's flip) · 17 book/Arabic days ✔ theme + `DayCard`.

## Files (under `app/src/main/java/app/sutoor/reader/`)
- `ui/design/`: `ColorMath`, `AppThemes` (+kids), `ThemeFactory` (+`readableBar`), `DesignPrefs` (+`PlusSource`/`PlusAccess`), `DesignTheme` (resolver, `DesignModeBridge`, `applyDesign`), `CustomTheme`, `SeasonalCalendar`, `Motion`, `Haptics`, `PageTurn` (tokens), `AppIcons`, `EmojiRules`, `ScriptScale`, `Adaptive`, `DesignActivity`, `DesignHub` (hub, themes, icons, motion pages), `CustomThemeUi`, `DesignStrings` (generated).
- `ui/glass/GlassLight.kt` (tilt sensor).
- `modes/`: `Modes.kt`, `ModeController.kt`, `ModesUi.kt`, `ModeTiles.kt`.
- `surprises/`: `Surprises.kt`, `Ambience.kt` (prefs, synth, page sound), `SurpriseUi.kt`, `QuoteOfDayNotifier.kt`.
- Resources: `res/values/strings_e.xml` + `res/values-en/strings_e.xml` (224 strings, generated by `tools/strings_e.py`), `res/values/colors_e.xml`, `res/drawable/ic_e_*.xml` (icon art), `res/mipmap-anydpi-v26/ic_launcher_e_*.xml` (10 adaptive icons).
- Tests: `test/.../design/TrackEDesignTest.kt` (WCAG for all 24 + seasonal + one-day + kids themes and every accent, glass over mesh, custom theme gate/JSON/counterpart, seasonal/Hijri calendar, resolver + Plus gate, icons, motion/haptics/page-turn/emoji, script scale, adaptive), `TrackEModesSurprisesTest.kt` (modes rules/restore, planners, Quran detection, streak freezes, all surprise logic, cover tint, synth). Screenshots: `screenshotTest/.../TrackEScreenshotTest.kt` → `e_*.png` (hub in 10 themes, themes teal/light, custom, icons as free user, motion, modes teal/paper, kids theme, Quran+bedtime, surprise cards teal/polar, English graphite set).

## Shared-file hooks (all marked `// [track-e]`)
- `ui/Theme.kt`: `rememberDesignOverride` → full Design-2.0 theme when the id isn't legacy; accent / reduce-transparency on legacy themes; `DesignEffects()` (tilt).
- `ui/glass/GlassSurface.kt`: rim gradient offset by `GlassLight.tilt`.
- `AndroidManifest.xml`: launcher filter moved to 11 `activity-alias`es; `DesignActivity`; `FocusTileService`/`NightTileService`; `QuoteOfDayReceiver`; permissions `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`.
- `SutoorApp.kt`: `ModeController.init(this)`.
- `ui/SettingsScreen.kt`: «Design, themes & modes» row; `TappableLogo` around the About logo.
- `ui/LibraryScreen.kt`: search easter egg branch.

## Integration notes
- **Plus:** `PlusAccess.source = PlusSource { <Track D Entitlements>.isPlus() }`. Debug builds unlock everything (`PlusAccess.debugUnlock = BuildConfig.DEBUG`).
- **Kids theme for Track A (#130):** call `ModeController.enter(ctx, ReadingMode.KIDS)` when kids mode starts (and `exit` after the PIN), or set `DesignModeBridge.themeOverride.value = "kids"`. The theme is `AppThemes.kids`.
- **Track B page turns:** keep B's renderer and its style pref as the source of truth; apply `PageTurnRules.effective(...)` with `ModeController.flags.value.pageTurnAnimations` (Quran → none) and reduce motion. Call `PageSound.play(ctx)` and `SutoorHaptics.perform(view, HapticEvent.PAGE_TURN)` on flips.
- **Track D:** `Ambience.onTtsStarted()` when TTS starts, `SutoorHaptics.backgroundAudio = true` while reading aloud in the background; AI entry points check `ModeController.flags.value.aiAllowed`.

## Dependencies / DB
- No new dependencies. No `Db.kt` change (no DB version used). Own SharedPreferences: `sutoor_design`, `sutoor_modes`, `sutoor_surprises`.

## Known issues
- Manifest merge with Track A (A adds filters to MainActivity): keep MAIN/LAUNCHER only on the aliases.
- Launcher may take a few seconds to refresh after an icon change; some launchers drop the home-screen shortcut (Android behaviour).
- Screenshots run on SDK 30 (no live blur) so glass shows its tinted fallback; on 31+/33+ blur/refraction come from Haze as before.
- Feature-count note: the brief mentions "17 surprises" — that is §7's list (17); features #145–151 are the 7 numbered ones inside it.
