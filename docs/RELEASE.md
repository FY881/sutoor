# Sutoor 1.0 — release build guide (rc3)

> **Google Play publishing is deferred** (Omar, 2026-10-15): rc3 ships as installable APKs only. The drafts in `docs/PLAY/` are kept as they are for later.

## Versions
| App | applicationId | versionName | versionCode |
|---|---|---|---|
| Reader «سطور» | `app.sutoor.reader` (debug: `app.sutoor.reader.dev`) | 1.0.0-rc3 | 103 |
| Admin «لوحة سطور» | `app.sutoor.admin` (debug: `app.sutoor.admin.dev`) | 1.0.0-rc3 | 103 |

Rule: `1.0.0-rcN` ⇒ versionCode `100 + N`; the final `1.0.0` must be ≥ 110 (`ReleaseHardeningTest`, admin `ReleaseConfigTest`).

## Signing
| Build | Key | Where |
|---|---|---|
| Debug (both apps) | committed debug-only key `signing/debug.jks` (alias `androiddebugkey`, pass `android`) | repo, so every debug APK (CI or local) installs over rc1/rc2 |
| Reader release + AAB | `sutoor.jks`, alias `sutoor` | **outside the repo**: `work/keys/sutoor.jks`, password in env `SUTOOR_KS_PASS`; path override `SUTOOR_KS` |
| Admin release | `sutoor-admin.jks` | **outside the repo**: `work/keys/sutoor-admin.jks`; password `SUTOOR_ADMIN_KS_PASS` or a file named by `SUTOOR_ADMIN_KS_PASSFILE` (default `work/keys/admin-pass`); path override `SUTOOR_ADMIN_KS` |

When a release keystore is missing (CI, other checkouts) the release variant is built **unsigned** instead of failing.
Never commit keystores, passwords or the owner pairing file. Back the two release keystores up offline: losing them means
a release APK can never be updated in place again.

A release APK and a debug APK have different signatures and package names (`.dev` suffix for debug), so both can be
installed side by side; a release APK does **not** install over a debug one.

## Build (local, arm64 sandbox)
```
cd work
SUTOOR_DIR=$PWD/tracks/g SUTOOR_KS=$PWD/keys/sutoor.jks bash tools/build.sh <log> --build-cache --max-workers=1 \
  :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease :app:bundleRelease
SUTOOR_DIR=$PWD/tracks/g/admin SUTOOR_ADMIN_KS=$PWD/keys/sutoor-admin.jks SUTOOR_ADMIN_KS_PASS=$(cat keys/admin-pass) \
  bash tools/build.sh <log> --build-cache --max-workers=1 :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease
cd tracks/g/backend && npm test
```
The Gradle daemon can be OOM-killed when other builds share the RAM; re-run the same command (the build cache keeps
finished tasks). R8 on the reader wants a bigger heap: add `"-Dorg.gradle.jvmargs=-Xmx2304m -XX:MaxMetaspaceSize=640m"`.
GitHub Actions on FY881 is currently blocked by billing, so builds are local.

## R8 / shrinking
- Reader and admin release: `isMinifyEnabled = true`, `isShrinkResources = true`, `proguard-android-optimize.txt` + `proguard-rules.pro`.
- Reader keeps whole: Readium (`org.readium.**`), PDFium (`com.shockwave.pdfium.**`) + AndroidPdfViewer, Tesseract/Leptonica (JNI),
  PdfBox-Android, xz; plus `app.sutoor.reader.privacy.NetGuard`, `@JavascriptInterface` methods and app enums stored by name.
- Admin keeps Tink (`com.google.crypto.tink.**`, shaded protobuf-lite fields).
- `RemoteNet` now calls `NetGuard` directly. It used to find it by reflection, which R8 broke in the minified build
  (the backend path silently bypassed full offline mode).
- `mapping.txt` for crash de-obfuscation: `app/build/outputs/mapping/release/mapping.txt`; a copy per release is kept next to
  the APK in `work/out/` (never committed).

## AAB
`bundleRelease` → ABI + density splits on, **language split off**: the in-app picker for 17 languages must find every
translation on the device without Play Core downloads. Kept for later; not uploaded anywhere.

## rc3 outputs and checks
See `docs/tracks/g.md` § rc3 for the file list with sha256/size, the apksigner certificate check (debug cert = rc2 cert),
`aapt2 dump badging` and the dexdump/mapping checks of the kept classes.

## Known build quirk: release APK missing resources (arm64 sandbox)
On this arm64 sandbox, with `android.aapt2FromMavenOverride`, `optimizeReleaseResources` finishes but writes no `.ap_`. As a result,
`packageRelease` produced an `app-release.apk` with no `AndroidManifest.xml` / `resources.arsc` (the AAB is fine: it uses
proto resources). Workaround used for rc3: rebuild the APK from R8's `shrunk_resources_binary_format/*.ap_` plus the
APK's dex/lib/assets, then zipalign and apksigner sign (script `work/tools/fix-release-apk.sh`, outside the repo). On x86_64 CI
with the stock aapt2 this does not happen. Always verify a release APK with `aapt2 dump badging` + `apksigner verify`.
