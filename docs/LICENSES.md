# Sutoor — third-party licences

Inventory of everything shipped in, or used to build/test, the Sutoor reader (`app/`), the owner admin app «لوحة سطور» (`admin/`) and the Cloudflare backend (`backend/`).
The in-app credits screen is `app/src/main/java/app/sutoor/reader/integration/Licences.kt`; full licence texts that must ship live in `app/src/main/assets/licenses/`.
No dependency is GPL/AGPL/copyleft-for-linking. Keep this file in sync when a dependency is added.

## Content and data

| Item | Where | Licence | Obligations |
|---|---|---|---|
| Tanzil Quran Text (Uthmani, v1.1) + Quran metadata — © 2007-2021 Tanzil Project, https://tanzil.net | `app/src/main/assets/quran/tanzil-uthmani.txt.gz` | CC BY 3.0 (+ Tanzil terms of use) | Attribute Tanzil with a link to tanzil.net; text must be used verbatim, never modified; keep the Tanzil copyright notice. Done in `Licences.kt`. |
| tessdata_fast `ara` + `eng` OCR models | `app/src/main/assets/tessdata/` | Apache-2.0 | Notice in credits. |
| Fonts: Amiri, Cairo, Literata, Noto Naskh Arabic, Scheherazade New | `app/src/main/assets/fonts/` | SIL OFL 1.1 | Ship `licenses/OFL.txt`; do not sell fonts on their own. |
| Microsoft Fluent Emoji | assets | MIT | Ship `licenses/FluentEmoji-MIT.txt`. |
| Track B notices (PDF/OCR engine) | `licenses/TrackB-NOTICE.txt` | Apache-2.0 notices | Ship NOTICE text. |
| Sutoor art pack v1 (empty-state and onboarding illustrations, streak badges, reading-garden stages, seasonal / time-of-day banners, finish and recap backgrounds, quote-card backgrounds; 51 files) and the Sutoor logo | `app/src/main/res/drawable-nodpi/art_*.webp`, `splash_logo.png`, launcher icons | Original artwork generated with an AI image model for this project (Dec 2026); owned by the Sutoor project. No third-party images, photos, stock art or trademarks used as input. | None to third parties. Keep the sources in `work/art/src` and the generation notes; wiring plan in `docs/ART_PLAN.md`. |

## Reader app (`app/`) runtime dependencies

| Dependency | Version | Licence |
|---|---|---|
| AndroidX Compose (BOM), Activity, AppCompat, Fragment, Core, Lifecycle, DocumentFile, Biometric | BOM 2026.09.00 etc. | Apache-2.0 |
| **androidx.media3:media3-exoplayer** (audiobooks MP3/M4B, #98) | 1.8.0 | Apache-2.0 |
| **androidx.media3:media3-session** (background playback session) | 1.8.0 | Apache-2.0 |
| **androidx.work:work-runtime-ktx** (scheduled auto backup) | app 2.10.1 · admin 2.11.2 | Apache-2.0 |
| Kotlin coroutines | 1.11.0 | Apache-2.0 |
| Readium Kotlin toolkit (shared, streamer, navigator, adapter-pdfium) | 3.4.0 | BSD-3-Clause |
| jsoup | 1.23.2 | MIT |
| Haze (blur/glass) | 2.0.1 | Apache-2.0 |
| Apache Commons Compress | 1.27.1 | Apache-2.0 |
| XZ for Java | 1.10 | 0BSD / public domain |
| ZXing core | 3.5.3 | Apache-2.0 |
| PdfiumAndroid (marain87) | 1.9.8 | Apache-2.0 (PDFium: BSD-3-Clause) |
| PdfBox-Android | 2.0.27.0 | Apache-2.0 |
| Tesseract4Android | 4.9.0 | Apache-2.0 |
| desugar_jdk_libs | 2.1.5 | GPL-2.0 with Classpath Exception (linking allowed) |

## Admin app (`admin/`) extra runtime dependencies

| Dependency | Version | Licence |
|---|---|---|
| **androidx.work:work-runtime-ktx** | 2.11.2 | Apache-2.0 |
| Google Tink (android) | 1.23.0 | Apache-2.0 |
| org.json | 20250517 | Public domain (JSON License removed since 2023) |

## Test-only (never shipped in an APK)

| Dependency | Version | Licence |
|---|---|---|
| **Robolectric** | 4.17 | MIT |
| **Roborazzi / roborazzi-compose** (screenshot tests) | 1.76.0 | Apache-2.0 |
| JUnit 4 | 4.13.2 | EPL-1.0 (test only) |
| Compose ui-test-junit4 / ui-test-manifest | BOM | Apache-2.0 |

## Backend (`backend/`, Cloudflare Worker) — dev dependencies only

| Dependency | Version | Licence |
|---|---|---|
| **@cloudflare/workers-types** | ^4.20260702.1 | MIT OR Apache-2.0 |
| TypeScript | ^5.6.0 | Apache-2.0 |
| Vitest | ^2.1.0 | MIT |

The Worker bundle has no runtime npm dependencies.
