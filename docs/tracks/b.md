# Track B — Reader: EPUB, PDF & scans, notes, accessibility (Sutoor 1.0)

Branch `track-b` (worktree `work/tracks/b`). Round 2, 2026-10-12. Last green CI run: see "CI" at the bottom.

## Status per feature

| # | Feature | Status | Notes |
|---|---|---|---|
| 17 | ReadEra top/bottom bars | done (P0 ✅ verified) | Unchanged; the search icon now also shows for PDFs opened with the Sutoor engine. |
| 18 | Settings drop-down card (EPUB/PDF) | done (P0 ✅ verified) | PDF card: two pages / smart crop / smart split / lock zoom are now **live** with the Sutoor engine (were disabled "soon"); "Enhance scans" switch and a "Sutoor tools ›" link added. "My fonts" listed in the font drop-down. |
| 19 | Corner taps Day⇄Night / bookmark + coach marks | done (P0 ✅ verified) | Track-B tap hook runs after the coach marks and before the zones. |
| 20 | Full selection menu | done (P0 ✅ verified) | EPUB menu unchanged. PDF (Sutoor engine): long-press selects a word, drag extends; bar with Copy · Quote · Note · Translate · Dictionary · Web search · Share. |
| 21 | Contents · Bookmarks · Quotes | done (P0 ✅ verified) | PDF TOC from Readium or, for protected PDFs, from the PDFium outline. |
| 22 | In-book search with highlights & back/forward | done (P0 ✅ verified) | + PDF search on the text layer (embedded or OCR), Arabic-insensitive (harakat, tatweel, hamza/alef/yaa/taa-marbuta folded), results highlighted by rectangle. |
| 23 | Page indicator 4 styles + clock/battery | done (P0 ✅ verified) | Unchanged. |
| 24 | Multi-document mode | done (P0 ✅ verified) | `FLAG_ACTIVITY_NEW_DOCUMENT` in MainActivity (unchanged). |
| 25 | Footnotes in a popup | done / partial | EPUB3 `noteref` links open a popup (text, "Go to note", Close) via Readium `shouldFollowInternalLink(FootnoteContext)`; option "popup / jump". **Partial:** books converted from FB2/DOCX get no popup because the converter (convert/, Track A area) doesn't mark notes as `epub:type="noteref"` yet — integrator: mark FB2 `type="note"` links and DOCX footnote refs. |
| 26 | Two-page spread (tablet/landscape, RTL-correct) | done | Readium `Spread` auto / never / always; RTL progression handled by Readium (first page right for Arabic). |
| 27 | My fonts (TTF/OTF upload) — Plus | done | SAF picker → `filesDir/user_fonts` (validated with `Typeface.createFromFile`, ≤ 8 MB); injected into each EPUB resource as a `data:` URL `@font-face` (Readium only serves app assets), family `SutoorUser`. |
| 28 | Auto-scroll (teleprompter) | done | EPUB: switches to scroll mode, JS scroll steps, next resource at the end, restores paging on stop; PDF: smooth scroll (vertical) or timed page turns (horizontal, 30 s → 6 s). Tap = pause, floating bar (−/+ speed, pause, stop), 10 levels. |
| 29 | Keyboard & Bluetooth page turners | done | `dispatchKeyEvent` hook (before the WebView eats keys): arrows (RTL-aware), Page Up/Down, Space/Shift+Space, Enter, media next/prev, headset/play-pause, camera, gamepad L/R. Volume keys stay as before. |
| 30 | Page animations slide/fade/curl | done | Slide & fade free, paper curl Plus. Curl is a pure-Canvas fold over a snapshot (works on every API) instead of an AGSL shader. Applies to taps, keys and volume keys (EPUB and PDF engine). |
| 31 | Per-book settings + "make default" | done | Typography (font, size, weight, line height, margins, align, hyphenation, paragraph, publisher styles, direction) saved per book; "Make default" and "Reset this book". |
| 32 | Image & table viewer | done | Double-tap an image (img/SVG image) or table → full-screen viewer (pinch zoom/pan; tables in a zoomable WebView with horizontal scroll). |
| 33 | PDF vertical/horizontal, fit width/page, night invert | done | Both engines; the Sutoor engine reuses the container colour filter for night modes. |
| 34 | Smart margin crop | done | Samples ≤ 8 pages, content box per page (`ScanImage.contentBox`), union → one crop for the book (stored per book), "Analyse again". |
| 35 | Split scanned double pages | done | Wide pages split into two virtual pages, RTL or LTR order. |
| 36 | Two pages in landscape + zoom & pan lock | done | Own PDFium renderer (`PdfPageView`); cover alone, RTL spreads; lock zoom keeps zoom **and** pan position across pages. |
| 37 | Page thumbnails — Plus | done | Full-screen grid, current page outlined, tap to jump. |
| 38 | Password-protected PDFs | done | Prompt (wrong-password state); optional "Remember" with AES-GCM key in Android Keystore (`sutoor_b_secrets`). Readium can't open them, so a minimal publication is built and the Sutoor engine shows the file. |
| 39 | PDF outline, internal links, text search | done | Outline, tap on internal links (jump) / URI links (browser), text search with highlights. |
| 40 | Highlights & notes on PDF text | done | Quotes store their rectangles in the locator (`sutoorRects`) in the shared annotations table; drawn by the engine in all 4 styles; exported like EPUB quotes (with page numbers). |
| 41 | Pen on PDF saved into the file — Plus | done | Pen mode (5 colours, 3 widths, undo); strokes kept in `sutoor_b.db` until "Save into the file" writes standard `/Ink` annotations **with appearance streams** (PDFBox), verified by re-opening before replacing the original; then the reader reloads. Password-protected files are refused (never drops protection). |
| 42 | Arabic + English OCR — 10 pages/day free | done | Tesseract4Android with bundled `ara`+`eng` tessdata_fast; page OCR free (10/day), whole-book OCR Plus; words → positioned text layer (searchable, selectable, reflowable, TalkBack). |
| 43 | Reflow scanned PDF after OCR — Plus | done | Mobile view on OCR text layers. |
| 44 | Scan enhancement | done | Auto-contrast, despeckle, deskew (projection profile) before display/OCR; switch in card & tools. |
| 45 | Mobile view for digital PDFs | done | Extracted text (logical Arabic order, presentation forms normalised) reflowed in the reader theme, A−/A+, read aloud (system TTS), tap a page header to jump back. In-view highlighting not included. |
| 82 | 5 highlight colours + notes | done (P0 ✅ verified) | Unchanged; now also on PDF text. |
| 83 | Central quotes & dictionary sections | done (P0 ✅ verified) | Unchanged. |
| 84 | Rating & review | done (P0 ✅ verified) | Unchanged. |
| 85 | Quote card maker — 3 free + Plus | done | 8 templates (Paper, Night, Sutoor free; Sunset, Manuscript frame, Minimal, Rose, Ocean Plus), Amiri / Noto Naskh / Scheherazade / Cairo, auto-fit text, 1080 px PNG shared via FileProvider. From the quote dialog or the tools sheet. |
| 86 | Camera quote from a paper book | done | System camera (`TakePicture`, no camera permission) → enhance → OCR → editable text + note → quote in the current book. |
| 87 | Highlight styles + colour-blind-safe palette | done | Highlight / underline / squiggly / strike (custom Readium `HtmlDecorationTemplate`s for EPUB, own painter for PDF), per-quote style, default style, Okabe–Ito palette with a symbol per colour. |
| 88 | Export TXT/MD/HTML free, PDF/DOCX Plus | done | Page references ("ص 12" / "p. 12" or %), RTL HTML/DOCX/PDF; PDF via Android `PdfDocument`, DOCX as real OOXML zip. |
| 89 | Obsidian/Notion Markdown + Anki — Plus | done | Obsidian: YAML front matter, callouts, block ids, `sutoor://open?book=…&ann=…` deep links; Notion Markdown; Anki CSV (vocabulary from the dictionary + quotes). Deep-link handling in the app is for the integrator. |
| 123 | Focus line / reading ruler | done | Dims all but N lines (1-6), draggable handle (only the handle takes touches). |
| 124 | Accessibility pack | done | Low-vision mode (Scheherazade large-harakat font, ≥150 %, line height ≥2.1, start-aligned, high contrast, word spacing) with undo snapshot; high-contrast switch; PDF page text exposed to TalkBack (`contentDescription`), new controls labelled. |
| 125 | Warm light schedule | done | Off / on / scheduled; sunset→sunrise from a NOAA calculation with a coarse location from the time zone (no location permission) or fixed times; 30-min ramps; strength slider. |
| 126 | OpenDyslexic + letter/word spacing | done | Readium's bundled OpenDyslexic (OFL); letter & word spacing via ReadiumCSS (letter spacing is not applied to Arabic by ReadiumCSS — shown as a note). |
| 127 | Reduce motion + font up to 200 % | done | System "remove animations" or own switch → page turns become fades/none, Readium adapter animation off; Track-B chips/segments grow with text; screenshots at 200 % font scale. |

## Files (all new code under `app.sutoor.reader.reader.b` and `.reader.pdf`)
- `reader/b/ReaderB.kt` — controller beside the activity (EPUB extras, PDF engine glue, notes, accessibility).
- `reader/b/ReaderBApi.kt` — `ReaderBState`, `ReaderBActions`, `ReaderBHost` (the overlay talks to Track B without touching `ReaderHost`).
- `reader/b/ReaderBUi.kt` — overlay layer (warm light, ruler, auto-scroll bar, PDF selection & pen bars, footnote, image/table viewer, thumbnails, mobile view, export, quote card, camera quote, password, Plus prompt, quote extras).
- `reader/b/ReaderBSheet.kt` — "Sutoor tools" sheet (Reading · PDF & scans · Quotes & notes · Accessibility & comfort), `BChip`/`BChoice`.
- `reader/b/BLogic.kt` — KeyFlip, BookStyle, WarmLight, Motion, HlPalette, AutoScroll, OcrQuota (pure).
- `reader/b/NotesExport.kt`, `NotesPdf.kt`, `QuoteCard.kt`, `HlStyles.kt`, `CurlOverlay.kt`, `Ocr.kt`, `PdfPasswords.kt`, `PrefsB.kt`, `BDb.kt`.
- `reader/pdf/PdfDoc.kt` (PDFium), `PdfPageView.kt` (renderer & gestures), `SutoorPdfFragment.kt` (Readium-compatible navigator), `PdfBox.kt` (text layer, ink writer), `TextAssembly.kt` (glyphs → logical text), `PdfLayout.kt`, `PdfTextLogic.kt`, `ScanImage.kt`.
- `assets/tessdata/{ara,eng}.traineddata`, `assets/licenses/TrackB-NOTICE.txt`.
- Strings: `res/values/strings_b.xml` (Arabic, 152) + `res/values-en/strings_b.xml` (English).
- Tests: `test/.../reader/pdf/PdfLogicTest.kt`, `TextAssemblyTest.kt`, `test/.../reader/b/BLogicTest.kt` (+ NotesExportTest); screenshots `screenshotTest/.../screenshots/TrackBScreenshotTest.kt` (48 PNGs, prefix `b_`).

## Dependencies (all Apache-2.0)
- `com.github.marain87:PdfiumAndroid:1.9.8` (already in the app through Readium's adapter; now a direct dependency) — Apache-2.0 (PDFium BSD/Apache).
- `com.tom-roush:pdfbox-android:2.0.27.0` — Apache-2.0.
- `com.github.adaptech-cz.Tesseract4Android:tesseract4android:4.9.0` (JitPack) — Apache-2.0; models tessdata_fast `ara`, `eng` (≈5.5 MB) — Apache-2.0.
- OpenDyslexic comes with Readium (OFL). No GPL/AGPL. APK grows noticeably (PDFBox + Tesseract natives + models): integrator may want ABI splits.

## Data
- **DB:** no change to `Db.kt` (no v4 used). Own `sutoor_b.db` v1: `ann_style`, `page_text` (PDF/OCR text layers with packed boxes), `ink`.
- **Prefs:** own `sutoor_b` (ReaderBSettings, per-book styles, default style, PDF crop per book, OCR quota, a11y snapshot, `plus_override`) and `sutoor_b_secrets` (Keystore-encrypted PDF passwords).
- Plus gating: `ReaderB.isPlus = BuildConfig.DEBUG || prefsB.plusOverride` until the integrator wires real entitlements.

## Shared-file hooks (all marked `// [track-b]`)
- `reader/ReaderActivity.kt`: implements `ReaderBHost`; `rb` field; `refreshAnnotations`/`resubmitPrefs` callbacks; `rb.openPdf` before Readium opens; `rb.pdfFactory` for the PDF fragment; `rb.epub(...)` wraps `EpubPreferences`; `rb.configure(this)` (decoration templates); `shouldFollowInternalLink`; `rb.onOpened`; `rb.onTap` + `rb.tapFlip` in the tap listener; adapter animation off with reduce-motion; `next()/prev()` → `rb.flip`; `dispatchKeyEvent`; `rb.decorationStyle(a)`; `rb.onAnnotationCreated(id)`; PDF search branch; `goToPosition` fallback; `submit` → `SutoorPdfFragment.applyConfig`.
- `reader/ReaderOverlay.kt`: `ReaderBLayer(h)`; PDF search icon condition; ⋮ "Sutoor tools" + export opens the export dialog; `QuoteExtras(h, q)` in the quote dialog.
- `reader/ReaderSettingsCard.kt` (reader package): live PDF switches + enhance, "Sutoor tools ›", My fonts in the font drop-down.
- `app/build.gradle.kts`: the three dependencies above.

## Known issues / not verified
- Verified by CI only (compile, 60+ JVM unit tests, Robolectric screenshots). The PDF engine, OCR, PDFBox ink writing and the EPUB JS features (auto-scroll, image/table viewer, user-font injection) need a real-device pass: PDFium/Tesseract natives and Readium WebViews don't run in Robolectric.
- Arabic text extraction from PDFs uses a visual→logical heuristic (`TextAssembly`); unusual PDFs (vertical text, complex mixed bidi) may extract imperfectly.
- Curl snapshot uses `View.drawToBitmap()` on the navigator; if a device returns an empty WebView snapshot the curl shows a blank flap (fallback: slide).
- #25 converted FB2/DOCX footnotes (see above); #45 no highlighting inside the mobile view.
- Ink save rewrites the original file (after verifying the new copy opens); read-only SAF locations fail with a message.
- Screenshot note: dialogs holding text fields (password, camera quote) are captured as inline cards because Robolectric never idles with them in a dialog window.

## CI
- Green runs this round: 38234687636 (first, tests for the round-1 logic), 38239965177 (ReaderB + UI + hooks), **38243670715** (`f9c39e0`: build + all unit tests + Roborazzi incl. 48 Track-B screenshots). The report commit that follows only touches this file and one string isolate; its run id is given in the hand-off summary.
- Screenshots reviewed (RTL mirroring, overflow at 200 %, contrast): fixed nested scrolling in the sheet, mixed Arabic/Latin strings, chips that clipped at large font scales, quote-card brand overlapping the frame, file-name bidi in the password dialog.
