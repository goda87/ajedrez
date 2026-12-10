# Android: Compose resources must be packaged explicitly

**Date:** 2026-12-09

## What happened

The first run on an Android emulator crashed on launch:
`Missing resource with path: composeResources/com.goda87.ajedrez.profiles.presentation.resources/values/strings.commonMain.cvr`.
The APK held no `assets/composeResources/` at all, for any module. JVM UI tests, the desktop app and the web app
never noticed, because they read resources from the classpath or from the web distribution.

The Android KMP library plugin (`com.android.kotlin.multiplatform.library`, AGP 9) packages no Android resources
unless a module asks for them, and Compose Multiplatform ships its resources to Android as assets through that
mechanism.

The same run also showed `Let\'s play!` on screen. Compose resources are not processed by `aapt`, so `\'` is not
an escape and is shown as written.

## Constraints

- `template.kmp.library` sets `androidResources.enable = true` on every module that applies
  `org.jetbrains.compose` (`KmpLibraryPlugin`). A module that owns resources must keep applying that plugin
  itself (see `CLAUDE.md`, Resources).
- Write apostrophes plainly in `composeResources/**/strings.xml` (`Let's play!`), never `\'`.
- `scripts/run_pr_checks.sh` enforces both points:
  - it fails on `\'` in any `composeResources` XML;
  - it fails when a module with a `src/commonMain/composeResources` directory is missing from the debug APK's
    `assets/composeResources/`.

## Emulator measurements (Pixel-class `medium_phone`, Android 16 x86_64, release APK)

These come from an emulator on a desktop CPU, so times are optimistic compared with a low-end phone. Memory
figures are representative.

| | Value |
|---|---|
| Cold start (`am start -W`, TotalTime) | 0.64–0.88 s |
| Hot start | ~60 ms |
| Memory, idle on Jugar (PSS) | ~33 MB |
| Memory, after Stockfish's first move (PSS) | ~230 MB, of which ~195 MB is native heap: the NNUE network, loaded once and kept for the whole process |
| Release APK, all ABIs | 48 MB, of which ~43 MB is Stockfish (arm64, armv7, x86_64) |

- 16 KB page alignment: arm64-v8a and x86_64 libraries are aligned to 16 KB (`zipalign -c -P 16` passes).
- Publishing as an Android App Bundle gives per-ABI downloads (about 15 MB of Stockfish per device), so manual ABI
  splits are only needed for APKs distributed outside Play.
- Still to do on a real low-end phone: start time and Stockfish think time.
