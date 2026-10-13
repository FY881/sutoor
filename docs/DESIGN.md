# Sutoor design system — "Glass" (v0.2)

Package: `app/src/main/java/app/sutoor/reader/ui/glass/` (all reusable; screens only compose these).

## Themes (Settings → App theme)
| id | What | Notes |
|---|---|---|
| `teal` (default) | **ReadEra petrol-teal palette under real glass** | bars #005C75 (66% glass), page/mesh bg #051E25, list bg #022B31, cards #002E36, accent amber **#FFC107**; alt accent = Sutoor amber #E09F3E (Settings → Accent) |
| `classic` | **"ReadEra classic"** — same palette, **flat** | `GlassColors.flat = true`: solid fills, no blur/refraction/rim/grain/gradient mesh, tiny shadows |
| `system` / `light` / `dark` | Sutoor ink-teal #0F4C5C + amber #E09F3E glass, light or dark | dynamic colour (Material You) only applies here |

Tokens live in `GlassTheme.kt`: `ReadEra` (palette constants), `Brand`, `GlassColors` (`TealGlass`, `ClassicFlat`, `LightGlass`, `DarkGlass`), `GlassType` (SF-Pro-like ramp: largeTitle 32/42 … caption 11/16, tight tracking on large sizes, tall line height for Arabic; family = **Cairo**, OFL), `GlassTokens` (radii 14/22/30, bar 56dp, tab bar 64dp, blur 28dp chrome / 22dp cards, springs). Access with `Glass.colors`, `Glass.type`. `SutoorTheme(appTheme, dynamic, forceDark, accent)` builds M3 + Glass together (M3 primary = glass accent in teal themes so stock M3 widgets match).

## The material (`GlassSurface.kt` → `Modifier.glass(...)`)
Layers, bottom → top: wide soft drop shadow (depth) → **real backdrop blur** (Haze `hazeBlur`, Android 12+) or **Liquid-Glass refraction** (Haze `hazeGlass`, RuntimeShader Android 13+, `liquid = true`) → tint → 128² generated film grain (3–5%) → inner glow (top) + inner shade (bottom) = thickness → specular hotspot at the light-facing top-start corner (RTL-aware) → **gradient specular rim** (bright light edge → faint far edge). Pressed state brightens the fill; `Modifier.springPress()` adds the iOS-style squash-and-bounce.

Fallbacks: API < 31, or no backdrop (reader chrome over Readium's WebView, dialogs/sheets in their own window) → denser `tintStrong` with the same grain, rim and shadow, so it still reads as glass. Flat theme → solid colour.

Backdrop: `GlassBackdrop { … }` draws the ambient mesh (4 radial blobs + diagonal sheen + grain; optional slow drift `animate = true`, off by default for battery), registers it as Haze source zIndex 0 and provides `LocalGlassHaze`. Mark scrolling content with `Modifier.glassSource()` (zIndex 1) so floating chrome blurs it. Cards *inside* scrolling content default to `blur = false`: they sit on the smooth mesh where a translucent tint is visually identical to a blur and costs nothing per frame; floating chrome (top bar, FAB, tab bar) uses live blur.

## Components
| Component | File | Use |
|---|---|---|
| `GlassSurface`, `Modifier.glass` | GlassSurface.kt | any glass panel |
| `GlassCard(onClick, onLongClick)` | GlassComponents.kt | list rows, info panels (springy press) |
| `GlassButton(prominent, blur)` | " | capsule; prominent = filled accent glass |
| `GlassIconButton`, `GlassBarIcon` | " | round glass button / bare icon inside a bar |
| `GlassChip(selected, emoji)` | " | filters, tabs, flags |
| `GlassToggle` | " | iOS switch, thumb stretches while pressed |
| `GlassSlider` | " | capsule slider, thumb swells while dragging, RTL-mirrored |
| `GlassSegmented` | " | segmented control, sliding glass pill |
| `GlassProgress` | " | accent→accent2 capsule progress |
| `GlassSearchField` | " | capsule search with 3D magnifier |
| `GlassListRow` | " | emoji + title/subtitle + trailing |
| `GlassTopBar(title, navigation, actions, bottom)` | GlassBars.kt | floating blurred nav slab under the status bar; `bottom` slot for chips/progress |
| `GlassTabBar(items, selected)` | " | floating capsule (iOS 26), liquid glass, sliding pill; `selected = -1` = action bar |
| `GlassSheet` | " | bottom sheet in thick glass, top rim, grabber |
| `GlassMenu` / `GlassMenuItem` | " | dropdowns with emoji + check |
| `GlassDialog` / `GlassTextAction` | " | dialogs in glass |
| `Emoji3D(E3.X, size)` | Emoji3D.kt | realistic 3D emoji with contact shadow |

## 3D emoji
Apple Color Emoji / SF Symbols cannot legally be bundled. We ship the closest freely-licensed realistic set: **Microsoft Fluent Emoji 3D** (MIT). 90 curated emoji, 160×160 WebP (~440 KB total) in `res/drawable-nodpi/emoji3d_*.webp`, enum `E3` (books, open/closed/coloured books, bookmark(s), scroll, memo, pencil, star(s), sparkles, fire, trophy, medals, crown, gem, moon, sun, night, headphone, magnifier, folders, gear, bell, lock/key, bulb, cap, hourglass, clock, calendar, charts, heart, check/cross, gift, party, rocket, coffee, globe, faces, hands, …). Licence text: `assets/licenses/FluentEmoji-MIT.txt`. To add one: download `assets/<Name>/3D/<name>_3d.png` (or `Default/3D/<name>_3d_default.png` for skin-tone emoji) from github.com/microsoft/fluentui-emoji, resize to 160 px WebP, add an `E3` entry.

## v0.3 — ReadEra structure in glass (2026-10-11)
Screens now follow ReadEra's structure exactly (docs/READERA_TEARDOWN.md) and are drawn with this glass system.
New ReadEra-structured components in `ui/glass/GlassReadEra.kt`: `GlassToolbar` + `GlassToolbarRow` (full-width glass app bar = ReadEra's flat teal toolbar), `GlassBox` (boxed control with a small caps label = ReadEra settings-card cell), `GlassDropdown`, `GlassStepperBox` (⊖ value ⊕), `GlassSwitchRow`, `GlassTabs` (text tabs + amber underline), `ColorDot`, `GlassSectionTitle`.
- Library (`ui/LibraryScreen.kt`, `ui/BookCards.kt`): `ModalNavigationDrawer` with ReadEra's 15 sections in order + Settings · Support · Feedback; toolbar ☰ · section title · 🔍 · ⋮; book card Full (cover · title · author · "FORMAT, size" · progress line with dot · ☆ 🕒 ✓✓ collections ⋮, amber when on) / Brief / Thumbnails / Grid; per-book ⋮ sheet; long-press multi-select bar; swipe-aside to remove from a list; sort/view/filter dialogs.
- About document (`ui/AboutDocScreen.kt`): ← · title · amber READ; big cover, icon row, label/value pairs, review, bookmarks, quotes.
- Reader (`reader/ReaderOverlay.kt`, `ReaderSettingsCard.kt`, `NavScreen.kt`): teal top bar (← · 🔊 · 🔍 · ☰ · ⚙ · ⋮ over title/author/section line), brightness strip, teal bottom bar (▦ · "x of y" · ⟳ · 📌 + chapter-ticked slider, history chips), drop-down settings card (EPUB and PDF variants), Contents · Bookmarks · Quotes screen, search bar with back/forth, TTS player, own coach-mark curtains, bookmark ribbon.
- Settings (`ui/SettingsScreen.kt`), first run (`ui/FirstRunScreen.kt`).
Colour modes: ReadEra's 7 first (Day, Night, Night contrast, **Sepia = default**, Sepia contrast, Twilight, Console) then Sutoor's 8 extras; reflowable and PDF keep separate modes.

## Applied to (v0.2)
- Library (`ui/LibraryScreen.kt`): glass backdrop, floating top bar with 3D-emoji filter chips + search field, glass sort/overflow menus, prominent liquid-glass "Add books" FAB, covers with spine/gloss/shadow, glass list cards, grouped glass rows for authors/formats/collections, glass book sheet, glass dialogs, settings (theme chips incl. ReadEra classic, accent segmented, toggle). No feature removed, navigation unchanged.
- Reader chrome (`reader/ReaderOverlay.kt`): floating glass top bar (teal in teal themes), glass progress card with `GlassSlider`, floating capsule action bar (contents/notes/display/day-night) with 3D emoji, glass sheets, `GlassToggle`/`GlassSegmented`/`GlassChip`/glass steppers, glass theme swatches.

## Screenshots (headless)
**v0.3: Roborazzi tests written** (`app/src/screenshotTest/.../ScreensScreenshotTest.kt`, opt-in with `-Pscreenshots`) and run by `.github/workflows/build.yml` on ubuntu x86_64, which uploads the PNGs as the `sutoor-screenshots` artifact. Still **not possible on this sandbox (linux-aarch64, no /dev/kvm).** Checked 2026-10-11:
- Robolectric Native Graphics (`nativeruntime-dist-compat` 1.0.19, used by Roborazzi): ships only linux-x86_64, mac-aarch64/x86_64, windows-x86_64 natives → no linux-arm64.
- Paparazzi / layoutlib (`com.android.tools.layoutlib:layoutlib-runtime` 17.0.3): `-linux` classifier is x86_64 only (`-linux-arm64` 404).
- Emulator: needs KVM; none.
Ways forward: run `./gradlew :app:recordRoborazziDebug` on any x86_64 Linux/macOS machine or GitHub Actions `ubuntu-latest` (Roborazzi 1.76.0 + Robolectric 4.17, both Apache-2.0/MIT), or take device screenshots via `adb exec-out screencap -p`. Not wired into the build yet so the current build stays green on this arm64 box.
