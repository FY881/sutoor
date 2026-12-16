# Art plan: wiring the v1 art pack

The art pack (`app/src/main/res/drawable-nodpi/art_*.webp`, 51 files, about 3.1 MB) shipped in commits `ce83f35`, `5a3e6ec`
and `fad97cf`. **None of it is wired into the UI yet.** This document says where each asset goes, what it does there,
what it may cost, and how it behaves per `DeviceTier` (`ui/glass/DeviceTier.kt`) and with reduced motion.

Contact sheet of the whole pack: `work/art/art_contact_sheet.jpg` (outside the repo).

## Rules for every asset

- **Decode at display size, off the main thread.** Never `painterResource` a 1440 px webp straight into a 120 dp slot:
  decode with `inSampleSize` / `ImageDecoder.setTargetSize` to the slot's pixel size on `Dispatchers.IO`, the same way
  `ui/CoverImages.kt` handles covers, and keep the result in that byte-budgeted LRU (or a small `ArtCache` beside it).
  Show nothing (or the existing emoji) until the bitmap is ready, so there is no layout jump.
- **RGB_565 for opaque backgrounds** (onboarding, seasons, time of day, quote, finish, recap) on LOW tier; ARGB_8888 for
  transparent illustrations and on MID/HIGH.
- **Reduced motion** = `Motion.reduce(pref, ANIMATOR_DURATION_SCALE)` (the reader's `ReaderB.reduceMotion()` logic;
  lift it to a shared helper for the main app). With reduced motion every effect below becomes a plain cross-fade
  (≤ 150 ms) or no animation at all. Art still shows; only motion goes.
- **Tier behaviour, in general:** LOW = static image only, smaller decode, no parallax, no infinite animations.
  MID = one-shot entrance animation (fade + 8 dp rise, 220 ms). HIGH = MID plus the subtle extras listed per asset.
- **Never under the reading page.** None of this art is drawn inside the reader's reading surface.
- **Dark mode / ink theme:** transparent illustrations are drawn at 92 % alpha on ink backgrounds; opaque backgrounds
  get a 20 % ink scrim at night so text keeps contrast.
- Budget per screen: ≤ 1 decoded image above 2 MP at a time; total art bitmaps ≤ 12 MB on LOW, ≤ 24 MB on MID/HIGH.

## Per asset

### Empty states (transparent illustrations, 600 to 900 px)

| Asset | Hook | Shown when |
|---|---|---|
| `art_empty_library` | `ui/LibraryScreen.kt` → `EmptyLibrary(...)` | no books at all (first launch after setup) |
| `art_empty_no_files` | `ui/LibraryScreen.kt` → `EmptyLibrary(...)` when `hasAll` is false and access/folder is missing | nothing found on storage |
| `art_empty_reading_now` | `EmptyState(Section.READING_NOW, …)` | |
| `art_empty_books` | `EmptyState(Section.BOOKS, …)` | |
| `art_empty_favorites` | `EmptyState(Section.FAVORITES, …)` | |
| `art_empty_to_read` | `EmptyState(Section.TO_READ, …)` | |
| `art_empty_have_read` | `EmptyState(Section.HAVE_READ, …)` | |
| `art_empty_authors` | `EmptyState(Section.AUTHORS, …)` | |
| `art_empty_series` | `EmptyState(Section.SERIES, …)` | |
| `art_empty_collections` | `EmptyState(Section.COLLECTIONS, …)` | |
| `art_empty_quotes` | `EmptyState(Section.QUOTES, …)` (also the quotes list at `LibraryScreen.kt` ~541) | |
| `art_empty_dictionary` | `EmptyState(Section.DICTIONARY, …)` (~595) | |
| `art_empty_formats` | `EmptyState(Section.FORMATS, …)` | |
| `art_empty_languages` | `EmptyState(Section.LANGUAGES, …)` | |
| `art_empty_folders` | `EmptyState(Section.FOLDERS, …)` | |
| `art_empty_downloads` | `EmptyState(Section.DOWNLOADS, …)`; also `library/ui/AComponents.kt` → `AEmpty(...)` in the OPDS/download screens | |
| `art_empty_trash` | `EmptyState(Section.TRASH, …)` and `AEmpty(...)` where trash uses it | |
| `art_empty_search` | `EmptyState(section, pad, filtered = true)` and `AEmpty` in search results | a filter or query matched nothing |

- **Effect:** illustration 160 dp tall (tablet 200 dp) above the existing title/body. MID/HIGH: fade + 8 dp rise once
  per screen visit. HIGH: a slow 6 s ±3 dp float, paused when the screen is not resumed. LOW: static.
- **Perf budget:** decode to ≤ 480 px tall (≈ 0.35 MP, ≤ 1.4 MB ARGB); first frame must not wait on it.
- **Reduced motion:** static.
- **Wiring task:** add `art: Int?` to `AEmpty` (keep `emoji` as fallback when null / while decoding); add a
  `Section → @DrawableRes` map next to `EmptyState`; one `ArtImage(res, height)` composable that decodes via the cover
  pipeline. Test: map covers every `Section` entry (JVM test).

### Onboarding (opaque, 896 × 1200)

| Asset | Hook |
|---|---|
| `art_onboard_welcome` | `ui/FirstRunScreen.kt` → step 0 (welcome) |
| `art_onboard_library` | step that asks for storage access / folder (`onRequestAccess`, `onPickFolder`) |
| `art_onboard_habit` | reading-habit / goal step |
| `art_onboard_daynight` | theme step (paper by day / ink by night) |

- **Effect:** top hero, 40 % of the screen height, cropped `ContentScale.Crop`, bottom edge fading into the background.
  HIGH: 12 dp horizontal parallax with the pager offset. MID: cross-fade between steps. LOW: plain swap.
- **Perf budget:** decode to screen width (≤ 1080 px wide, ≈ 1.3 MP); preload only the next step; release the previous.
- **Reduced motion:** cross-fade only, no parallax.
- **Wiring task:** `FirstRunScreen(...)` header slot per step; keep the `ChoiceCard` layout unchanged below it.

### Seasonal and time-of-day banners (opaque, 1376 × 768)

| Asset | Hook |
|---|---|
| `art_season_ramadan` | `ui/design/SeasonalCalendar.kt` → `seasonalThemeId` = `season_ramadan` / `season_lastten` |
| `art_season_eid` | `season_eid` |
| `art_season_winter` | `season_winter` |
| `art_season_spring` / `art_season_summer` / `art_season_autumn` | new: add `seasonOfYear(date)` beside `isWinter` (northern-hemisphere months; no theme change, banner only) |
| `art_tod_dawn` / `art_tod_day` / `art_tod_sunset` / `art_tod_night` | `surprises/SurpriseUi.kt` → `GreetingLine` (uses `Greeting.part(hour)`) |

- **Effect:** a 120 dp banner behind `SeasonalSuggestCard` / `DayCard` and the greeting line, with a 35 % paper or
  ink scrim for text. HIGH: a slow 20 s Ken Burns (1.0 → 1.04 scale) while visible. MID/LOW: static.
- **Perf budget:** decode to card width × 120 dp (≈ 1080 × 360, 0.4 MP; RGB_565 on LOW → 0.8 MB).
- **Reduced motion:** static.
- **Wiring task:** `SeasonalCalendar.artFor(date): Int?` + `Greeting.artFor(part): Int` (pure, JVM-tested), used by
  `SeasonalSuggestCard`, `DayCard`, `GreetingLine`.

### Achievements and garden (transparent, 512 px)

| Asset | Hook |
|---|---|
| `art_badge_streak_7` / `_30` / `_100` / `_365` | `surprises/SurpriseUi.kt` → `BadgeCard(days)` (pick the highest badge ≤ days) |
| `art_plant_1_seed` … `art_plant_5_tree` | reading-garden progress (stats/streak screens, `stats/StatsUi.kt`): stage by streak or books finished |

- **Effect:** badge 96 dp; MID/HIGH: one scale-in (0.8 → 1.0, spring) when first earned, with the existing
  `GlassConfetti` on HIGH only. Plant 72 dp, cross-fades to the next stage when it grows.
- **Perf budget:** decode at 96 dp / 72 dp px size (≤ 288 px, 0.3 MB each).
- **Reduced motion:** no scale, no confetti; static.
- **Wiring task:** `BadgeArt.forDays(days)` and `GardenArt.forStage(n)` pure helpers + tests; replace the emoji in
  `BadgeCard`.

### Finish and year recap (opaque)

| Asset | Hook |
|---|---|
| `art_finish_bg` (896 × 1200) | `surprises/SurpriseUi.kt` → `FinishCard` background |
| `art_recap_bg` (768 × 1376) | `RecapCards` background and the share image in `stats/YearShare.kt` → `render(...)` |

- **Effect:** in-app: background with a 30 % scrim; HIGH: slow 0.98 → 1.0 settle on enter. Share image: drawn
  centre-cropped into the canvas before the text layers (`render` already draws onto a Bitmap).
- **Perf budget:** in-app decode to screen size; share render decodes at the export size only while rendering, then
  recycles.
- **Reduced motion:** static.
- **Wiring task:** `YearShare.render` draws the bitmap behind the gradient; `FinishCard`/`RecapCards` take an optional
  background painter.

### Quote-card backgrounds (opaque, 1024 × 1024)

| Asset | Template id in `reader/b/QuoteCard.kt` |
|---|---|
| `art_quote_paper` | `paper` |
| `art_quote_night` | `night` |
| `art_quote_teal` | `teal` |
| `art_quote_sunset` | `sunset` |
| `art_quote_manuscript` | `frame` (replace the drawn frame) |
| `art_quote_minimal` | `mono` |
| `art_quote_rose` | `rose` |
| `art_quote_ocean` | `ocean` |

- **Effect:** `QuoteCard.render(...)` draws the art scaled to `size` (1080) behind the text instead of the two-colour
  gradient; the gradient stays as the fallback. The template picker shows 64 dp thumbnails.
- **Perf budget:** thumbnails decoded at 64 dp (≤ 192 px); the full image only during `render`, then recycled. All
  templates are free now, so the `plus` flag is ignored for art.
- **Reduced motion / tier:** no motion involved; LOW decodes thumbnails as RGB_565.
- **Wiring task:** add `art: Int?` to `Template`; `render` draws it with `FILTER_BITMAP`; text contrast checked against
  each art (the `fg`/`accent` colours already match the palettes).

## Order of work

1. `ArtImage` + decode helper on the cover pipeline (shared by everything else).
2. Empty states (most visible; 18 assets).
3. Badges + garden.
4. Seasonal / time-of-day banners.
5. Quote-card backgrounds + share image.
6. Onboarding heroes.
7. APK size check: art adds about 3.1 MB; if the release grows past budget, drop the 1440 px variants to 1080 px.

## Licence

Generated for Sutoor (see `docs/LICENSES.md` → Content and data). No third-party artwork or photos are included.
