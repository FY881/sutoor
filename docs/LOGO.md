# Sutoor «سطور» — app logo (premium 4K, Dec 2026)

**Chosen mark: C3 "line-book".** An open book drawn *only* with lines of writing:
three gold strokes on each side sweep up out of the spine like pages (and like
wings), a cream page-base curve joins both sides under the spine, and a gold
rhombus (the calligrapher's *nuqta*) floats above it. «سطور» means *lines*, so
the book is literally made of سطور. It refines the earlier flat "line-book"
(concept D) into a richer, more premium version: metallic gold, a satin sheen,
a soft emboss, and a lit ink-teal background.

## Palette

| Role | Colour |
|---|---|
| Background | radial ink-teal: lit centre `#1D6A7C` → brand `#0F4C5C` → deep edge `#072A34`, with a faint amber glow behind the mark |
| Lines (gold) | champagne `#FBE6AE` → amber `#E6A442` (≈ brand `#E09F3E`) → deep amber `#B46C22` |
| Page-base | cream `#FCF8EE` → `#E6D8BC` (brand cream `#F6F1E7`) |

No text in the icon.

## How it was made

1. Four concepts were generated at 1024px (C1 luminous book, C2 ribbon pages,
   **C3 line-book**, C4 lantern page). See the sheet `work/out/logo4k/sutoor-logo4k-concepts.png`.
2. **Why C3:** it is the only one that is unique to «سطور» (the name *is* the drawing).
   It is a simple, wide silhouette that reads at 24–48px. It sits fully inside the
   66dp safe circle, so it looks the same under every OEM mask, and it gives a clean
   themed-icon silhouette. C1 and C4 are generic "book" icons that turn to mush at
   48dp, and C2 reads as a "U"/magnet at small sizes.
3. C3 was regenerated as a transparent mark, then **traced to vector** (potrace) and
   made perfectly symmetric (the left half is mirrored). The cream base is split out
   as its own path. The paths are in `work/out/logo4k/mark_paths.json`, in the 1024px master space.
4. Every raster is **rendered from those vectors at its own target size** (`cairosvg`,
   supersampled for small sizes) and shaded in code: a gold gradient, a satin sheen,
   an emboss lit from the upper left, a fine inner rim, and a soft drop shadow. The
   4096px master is therefore truly sharp, not upscaled.

Regenerate everything (deliverables and the Android resources in this repo) with:

```
python3 work/out/logo4k/make_all.py      # from the project root; needs Pillow, numpy, cairosvg
python3 work/out/logo4k/trace_mark.py    # only if the source mark changes (needs potracer)
```

## Files in the app

- `mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher_foreground.png`: the adaptive foreground at 108/162/216/324/432px. It is transparent, and the art sits inside the 66dp safe circle (the mark's bounding-box diagonal is 58% of the canvas).
- `mipmap-{…}/ic_launcher_background.png`: the radial ink-teal background layer.
- `mipmap-anydpi-v26/ic_launcher.xml`, `ic_launcher_round.xml`: the adaptive icon (`@mipmap/ic_launcher_background`, `@mipmap/ic_launcher_foreground`, `@drawable/ic_launcher_monochrome`).
- `drawable/ic_launcher_monochrome.xml`: the Android 13 themed icon. It is a single vector silhouette of the new mark (even-odd fill), with the same geometry as the foreground.
- `drawable/ic_launcher_foreground.xml`: the flat-gradient vector twin of the mark. It is kept because the SplashScreen theme (`values/splash.xml`, `windowSplashScreenAnimatedIcon`) points at it. The launcher uses the shaded PNGs.
- `drawable-nodpi/splash_logo.png`: a 1024px transparent mark without a shadow, for splash, onboarding, or About screens.
- `mipmap-{…}/ic_launcher.png` (rounded square) and `ic_launcher_round.png` (circle): legacy 48–192px icons. `minSdk` is 26, so these are only a fallback.
- `AppIcons` "original" uses `R.mipmap.ic_launcher_foreground` on `#0F4C5C` for the in-app icon picker.
- `@color/ic_launcher_background` (`#0F4C5C`) stays: the splash icon background and other code use it.

## Deliverables (`work/out/logo4k/`, outside the repo)

- `sutoor-logo-4096.png`: the 4K master, full-bleed square (store and marketing).
- `sutoor-logo-512.png`: the Play Store icon (512×512, full-bleed; Play applies its own mask).
- `sutoor-mark-transparent-4k.png`: the mark alone on a transparent background, 4K wide.
- `sutoor-logo4k-preview.png`: a check sheet with light and dark wallpapers, circle, squircle, and rounded masks, themed, 192→24px, the safe-zone diagnostic, and the splash.
- `sutoor-logo4k-concepts.png`: the concepts and the final version.

## Notes

- The manifest still sets `android:roundIcon="@mipmap/ic_launcher"`. That is fine, because the adaptive icon handles round masks.
- The alternate launcher icons (`ic_launcher_e_*`) keep their own designs.
- The admin app («لوحة سطور») keeps its separate icon on purpose.
