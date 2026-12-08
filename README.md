# Compose Multiplatform App Template

A production-shaped starting point for **Android, iOS, Desktop (JVM) and Web (wasmJs)** apps with one Kotlin
codebase: UI, ViewModels, navigation and DI all in `commonMain`, a thin shell per platform.

| | |
|---|---|
| UI | Compose Multiplatform 1.12, Material 3, adaptive bottom bar ↔ navigation rail |
| Navigation | Navigation 3 — one back stack per tab, persisted on every platform, screens contributed by features |
| DI | [Metro](https://zacsweers.github.io/metro/) — compile-time, contribution-based, works on every target |
| Networking | Ktor 3 + kotlinx.serialization, engine chosen per platform |
| Architecture | Feature modules `domain → data → presentation`, UiState + ViewModel |
| Build | Gradle 9, AGP 9, Kotlin 2.4, convention plugins in `build-logic/`, version catalog |
| Quality | Spotless (ktlint), Detekt, Kover, `kotlin.test` + Turbine, Ktor `MockEngine` |

## Quick start

Requirements: JDK 21, Android SDK (`local.properties` → `sdk.dir=…`), Xcode 16+ on macOS for iOS.

```bash
./scripts/rename_project.sh com.acme.myapp "My App"   # once: package, ids, app name

./gradlew :apps:android-app:installDebug               # Android
./gradlew :apps:desktop-app:run                        # Desktop
./gradlew :apps:web-app:wasmJsBrowserDevelopmentRun    # Web
open apps/ios-app/iosApp/iosApp.xcodeproj              # iOS (set TEAM_ID in Configuration/Config.xcconfig)

./scripts/run_pr_checks.sh                             # format, lint, tests, every shell
```

## Layout

```
apps/        app (shared composition root) + android-app, ios-app, desktop-app, web-app shells
features/    home (sample: remote list/detail), settings (theme, version)
libs/        di, coroutines, logging, network, navigation, designsystem
build-logic/ template.* convention plugins
docs/adr/    why it is built this way
PHASE_LOG/   architectural changes over time
```

Start with **`AGENTS.md`** (conventions, architecture, checklists — written for humans and coding agents alike)
and **`SYSTEM_MAP.md`** (where everything lives).

## Adding a feature

Copy `features/home`, rename, register the modules in `settings.gradle.kts`, add them to
`apps/app/build.gradle.kts` with `api(...)`. The feature contributes its screens (`SubgraphContributor`) and,
optionally, a tab (`TopLevelDestination`) — no other file changes. Full checklist in `AGENTS.md`.
