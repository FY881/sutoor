# Sutoor «سطور» — app logo

**Chosen mark: "the line-book" (concept D).** An open book drawn *only* with
lines of text: two rows of gull-wing strokes are the pages, an amber stroke is
the binding, and an amber pen-nib rhombus (the calligrapher's *nuqta*) sits above
the spine. «سطور» means *lines*: the book is literally made of سطور.

Arabic detail: the left page's second row stops short. In a right-to-left
paragraph the left page comes second, and the last line of a justified Arabic
paragraph ends early on that side. At small sizes it reads as an open book. Up
close it reads as handwritten text.

## Palette

| Role | Colour |
|---|---|
| Background (adaptive layer) | ink-teal `#0F4C5C`, the same as `AppIcons` "original" `bgColor` and the old `icon_bg` |
| Text lines | warm paper `#F6F1E7` |
| Binding + nuqta | amber `#E09F3E` |

Flat vector with no gradients or glass and no text.

## Concepts explored (`work/logo/`)

Sheets: `concepts_v1.png`, `concepts_v2.png`, `concepts_v3.png`. Each shows the raw
108dp canvas with the 66dp safe circle, circle and squircle masks, the themed
render, and 96/48/32px sizes.

1. **A, paper book.** A filled open book with teal lines and an amber ribbon (it
   refines the previous icon). It is clear but generic, it looks like every
   reader app, and its **themed icon collapses into a solid book blob** because
   the lines are knock-outs.
2. **B, three lines + nuqta.** A minimal right-aligned paragraph with an amber
   rhombus. It is very legible, but at launcher size it reads as a "menu/list"
   glyph, not a book.
3. **C, line-book** (C → C2 3-row → C3 bold → **D final**). This one is unique to
   «سطور» because the name *is* the drawing. It is iterated to two rows with
   heavier 5.6dp strokes, symmetric wings, and a properly trimmed (de Casteljau)
   short line, and it is checked to stay inside the r=33 safe zone including the
   round caps.

**Why D:** it is the only concept that is distinctive, tells the name's story
and survives every context. It reads at 24–32px (three bars + dot + V binding),
it is identical under every OEM mask because everything sits in the safe
circle, and the **monochrome layer is the same strokes**, so the Android 13
themed icon keeps the full design rather than a silhouette.

## Files

- `app/src/main/res/drawable/ic_launcher_foreground.xml`: the vector foreground (also used by the in-app icon picker, `AppIcons` "original")
- `app/src/main/res/drawable/ic_launcher_monochrome.xml`: the themed-icon layer (same geometry, one opaque colour)
- `app/src/main/res/values/ic_launcher_background.xml`: `@color/ic_launcher_background` = `#0F4C5C`
- `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`, `ic_launcher_round.xml`: the adaptive icon (background + foreground + monochrome)
- `app/src/main/res/mipmap-{m,h,xh,xxh,xxxh}dpi/ic_launcher.png`, `ic_launcher_round.png`: legacy PNGs at 48/72/96/144/192px. `minSdk` is 26, so these are only a fallback.
- `work/out/sutoor-logo-512.png`: the Play Store icon (512×512, full-bleed; Play applies its own mask)
- `work/out/sutoor-logo-preview.png`: the preview sheet (light/dark wallpaper, themed, masks, safe zone, real pixel sizes)
- `work/logo/concepts.py`, `render.py`, `build_final.py`: the single source. Paths are emitted to both SVG (preview) and VectorDrawable, so the preview is exactly what ships. Regenerate with `python3 work/logo/build_final.py` from the repo root (it needs `cairosvg` and Pillow).

## Notes

- The manifest still sets `android:roundIcon="@mipmap/ic_launcher"`. That is fine, because the adaptive icon handles round masks. `@mipmap/ic_launcher_round` exists if someone wants to point `roundIcon` at it later; the manifest was intentionally left untouched.
- The alternate launcher icons (`ic_launcher_e_*`: petrol, night, paper, kufi…) keep their own designs and were not changed.
- The admin app («لوحة سطور») keeps its separate "control dial" icon on purpose. It should look different from the reader on the same phone.
