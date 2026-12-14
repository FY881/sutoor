# Reading clarity & smoothness — December 2026 (branch `free`)

Report: «تشويش أثناء القراءة» (blur / noise / flicker while reading), plus general stutter, on a Galaxy Tab A7-class
tablet (Android 12, ~3 GB RAM, Mali-G52).

## Root causes found

### PDF pages (Sutoor PDF engine, `reader/pdf/PdfPageView.kt`)
1. **The render resolution followed the live zoom value.** `baseWidth()` = `screenW/zoom × min(zoom, 1.5)` changed on
   every pinch frame, and the cache key held that width. So one pinch queued dozens of full-page PDFium renders
   (8–18 MB each) on the single render thread. Each one pushed the last out of the ~40 MB cache, and the crisp page
   arrived long after the finger lifted.
2. **The fallback was random.** While the wanted width rendered, the view drew `cache.snapshot().firstOrNull { "$vi@" }`,
   whichever resolution was oldest in the map, often a smaller bitmap stretched up. As renders finished, the page
   jumped between soft and sharp: the visible "تشويش".
3. **No prefetch.** A page turn or scroll showed the grey placeholder, then the page popped in (flash).
4. **No cancelling of stale renders.** A fast fling queued renders for every page it passed; the pages you stopped on
   waited behind them.
5. **Stale renders were cached under the wrong layout.** A render started before a settings change (crop/split/two-up)
   landed under a key that now pointed at a different virtual page.
6. Pixel guard was 40 MP (160 MB) per render: far beyond what a 3 GB device survives.

### Reading-screen chrome (`reader/ReaderOverlay.kt`)
7. The top/bottom bars were 94–95 % opaque and drew the glass **film grain** (4.5 % noise). The brightness strip was
   82 % of that. Page text showed through as moving noise under the bars. (There was no Haze blur of the page itself:
   `LocalGlassHaze` was not provided there and `blur = false`. Now it is guaranteed.)

### Glass system (`ui/glass/*`)
8. Live backdrop blur (Haze/RenderEffect) ran on **every Android 12+ device**, and Liquid refraction on every 13+ device,
   whatever the GPU and RAM. The mesh backdrop and every `glassSource()` list were recorded into a Haze layer even
   where nothing could blur them.
9. Rim-light tilt: a rotation-vector sensor at UI rate redrew every rim (and the blur under it) continuously.
10. Animated mesh (26 s infinite transition) was already off by default (`animate = false`, no callers pass true).
    It is now also gated by device tier.

### Settings plumbing (`reader/ReaderActivity.kt`)
11. `prefs.reader.collect { … applyThemeToContainer(st) … }` runs on **every** reader-settings emission (each tick of the
    brightness slider). It re-set the PDF container's full-screen hardware layer and background each time, which flickered
    and cost frames. EPUB preferences were re-submitted even when unchanged.

### Page curl (`reader/b/CurlOverlay.kt`)
12. The snapshot is full resolution (`drawToBitmap()` at view size, drawn 1:1 with FILTER_BITMAP), so it was **not** a
    resolution problem. But a full-screen ARGB snapshot plus per-frame path clipping drops frames on 3 GB devices.

### EPUB (Readium)
- No `graphicsLayer`/alpha/scale is applied to the navigator view (only Track B's "fade" animation alpha, 240 ms per turn).
  Injected CSS has no `filter`, `opacity`, `blur` or `transform` on body. (`convert/EpubWriter.kt` gives converted
  books `blockquote { opacity: 0.9 }`. That is cosmetic, not blur, and not in this track's files.)

## What changed

| Area | Change |
|---|---|
| `ui/glass/DeviceTier.kt` (new) | `DeviceTier` LOW/MID/HIGH from `isLowRamDevice`, `memoryClass`, `totalMem` (< 3.5 GB → LOW, ≥ 6 GB → HIGH) and `MEDIA_PERFORMANCE_CLASS ≥ 31` (→ HIGH). `GlassEffects` = tier × user setting **«تأثيرات زجاجية»** (auto/on/off, SharedPreferences `sutoor_glass`/`effects`), held in Compose state. Auto: live blur and refraction only on HIGH; mesh always static; tilt only on HIGH; grain off on LOW; curl off on LOW. |
| `GlassTheme.kt` | `GlassTokens.liveBlur`/`liquid` now also require `GlassEffects`. `GlassTheme` initialises `GlassEffects`. |
| `GlassSurface.kt` | Mesh drift only if `animatedMesh`. Mesh/`glassSource` register as Haze sources only when live blur can run. Refraction only when `GlassTokens.liquid`. Grain only when `grain`. Fallback for `blur = true` without live blur is the existing denser translucent tint (≥ 82 % / `tintStrong`). |
| `GlassLight.kt` | Tilt sensor only when the device tier/setting allows it. |
| `ReaderOverlay.kt` | Chrome tint fully opaque, grain off, brightness strip and search list opaque. `LocalGlassHaze provides null` over the whole reading screen, so nothing there can ever blur the page. |
| `NavScreen.kt` | Toolbar `blur = false` (it was only re-blurring the static mesh). Bookmark/quote lists are memoised. |
| `pdf/PdfRenderMath.kt` (new) | Pure rules: quantised base scale (1.0, 1.25, 1.5; never below the shown size), detail threshold, 12 MP render cap, cache budget = max(heap/8, 4 screens) capped at heap/4 and 160 MB, sharpest-fallback choice. |
| `pdf/PdfPageView.kt` | Base width in fixed steps. **No new renders during a pinch or zoom animation**: it draws the sharpest cached bitmap, then renders on settle. Fallback = smallest cached width ≥ wanted, else the widest. A per-page width index replaces the per-frame `cache.snapshot()`. The cache is resized to the screen. Next/previous row or spread is prefetched. The render thread skips pages no longer visible or adjacent. A generation counter drops renders from an old layout. The detail render stays exactly screen-pixel and keeps the previous detail until the new one is ready (no flicker). Paint keeps FILTER_BITMAP + AA. Bitmaps stay ARGB_8888 for text quality. |
| `pdf/PdfDoc.kt` | Render guard uses the 12 MP cap. |
| `ReaderActivity.kt` | Container hardware layer and background only touched when the colour matrix or colour actually change. EPUB prefs submitted only when they differ. |
| `b/CurlOverlay.kt` | Skipped on low-tier devices (the page turns without a curl; the snapshot is recycled). The per-frame `RectF` allocation was removed. |
| `test/ReadingPerfTest.kt` (new) | JVM tests for tier decisions, user overrides, scale buckets (a 1.0→1.5 pinch asks for ≤ 3 widths, was ~1 per frame), the no-upscale rule, cache budget and fallback choice. |

## Not done here (outside this track's files) / follow-ups
- **The settings row for «تأثيرات زجاجية» is not yet in `SettingsScreen`.** The store and API exist:
  `GlassEffects.mode` (state) and `GlassEffects.setMode(context, GlassEffectsMode.AUTO|ON|OFF)`. The owner of
  `ui/SettingsScreen.kt` needs one row plus 4 strings. Until then everyone gets **auto**.
- Library jank candidates seen while auditing (not changed): `ui/BookCards.kt:67` decodes covers at full size
  (`BitmapFactory.decodeFile(p)` with no `inSampleSize`) into an in-memory cache, which is heavy on a 3 GB tablet.
  `library/ui/LibraryToolsA.kt:351` decodes a bitmap on the main thread inside `remember`.
  `ReaderActivity.onDecorationActivated` calls `repo.annotations(book.id)` on the main thread (check whether it is
  in-memory).
- The PDF dark/sepia modes still use a full-screen hardware layer with a colour filter on the container. That is correct,
  and it is now set only on change. It could be cheaper still as a `ColorFilter` on `PdfPageView`'s bitmap paint.
- Brightness-slider drags still write reader prefs on every tick (`updateSettings`). Those writes are now cheap for the
  reader view, but debouncing the persist step is the prefs owner's call.
- **Baseline Profile: not added.** The project has no `androidx.baselineprofile` plugin or `profileinstaller` dependency.
  Adding one needs a `:baselineprofile` module and a device or emulator run to generate the profile.
