# Agent guidelines — Ajedrez

**Ajedrez** is a family chess app built with Compose Multiplatform — **Android, iOS, Desktop (JVM) and Web
(wasmJs)** from one Kotlin codebase: a parent plays with their child, the child plays bots of every level and
learns with a chess.com-style **coach**, and — later — plays remotely with classmates and close friends inside
**closed, invitation-only clubs**. Users are **children**: child safety and privacy rules are product requirements.

The project was created from `goda87/template_cmp`: UI, ViewModels, navigation and DI graph contributions live in
`commonMain`; each platform owns only a thin *shell* that builds the dependency graph and hosts `App()`.

`CLAUDE.md` is a symlink to this file. Keep one source of truth.

## Project context — read first

| Doc | What it answers |
|---|---|
| `docs/PRODUCT.md` | What we build, for whom, and what is explicitly out of scope |
| `docs/ROADMAP.md` | Phases, status, and **decisions still pending from the owner** |
| `docs/plans/NN-*.md` | The task list of each phase. Work from the plan; tick boxes as tasks land |
| `docs/SAFETY_PRIVACY.md` | Non-negotiable rules for anything that touches accounts, clubs or online play |
| `docs/research/` | Engines/libraries/datasets (`motores-ajedrez.md`) and hosting (`hosting-backend.md`) |

Language: **code, identifiers, commits, ADR/PHASE_LOG in English; product docs and UI text in Spanish**. The owner
writes in Spanish — answer in Spanish. The app follows the device's language, with **no in-app selector**: Spanish
is the default (`values/`), plus English (`values-en/`) and Catalan (`values-ca/`). Every string goes in all three
(`run_pr_checks.sh` checks it). Moves are shown with the language's piece letters (`localizedSan`, Spanish
`R D T A C`); games and PGN keep the English ones.

## Context system

Read these before any non-trivial task:

- **`SYSTEM_MAP.md`** — where things live. Find the right module without sweeping the tree.
- **`docs/adr/`** — Architecture Decision Records: the settled *why*. Do not reopen them without being asked.
- **`PHASE_LOG/`** — one file per architectural change, newest decisions win. See below.

### `PHASE_LOG/` — one decision per file

Name: `<YYYY-MM-DD>_<TICKET>_<kebab-title>.md` — underscores separate segments, hyphens live inside them, the
ticket segment is omitted entirely when there is none (`2026-11-19_template-bootstrap.md`). There is no index:
the sorted filenames *are* the index.

```bash
ls PHASE_LOG/ | sort -r | head -12      # most recent decisions first
ls PHASE_LOG/ | grep -i navigation      # everything about one area
```

When a change introduces or overturns an architectural constraint, **add a new file** — never edit an existing
entry (the one exception: append `> **Superseded by** <file>` to the entry you overturned).
`PHASE_LOG/README.md` has the format.

## Build commands

```bash
# Android
./gradlew :apps:android-app:assembleDebug
./gradlew :apps:android-app:installDebug

# Desktop (JVM)
./gradlew :apps:desktop-app:run

# Web (wasmJs) — dev server with hot reload
./gradlew :apps:web-app:wasmJsBrowserDevelopmentRun

# iOS — open apps/ios-app/iosApp/iosApp.xcodeproj in Xcode and run.
# The Xcode build phase calls :apps:ios-app:embedAndSignAppleFrameworkForXcode itself.
./gradlew :apps:ios-app:compileKotlinIosSimulatorArm64        # Kotlin + iOS Metro graph; works on Linux too
./gradlew :apps:ios-app:linkDebugFrameworkIosSimulatorArm64   # the framework itself, macOS only

# Backend — see server/README.md: one core (:server:core, jvm + js), two hosts (Ktor :server, Cloudflare :server:workers)
./gradlew :server:core:check :server:check :server:workers:check   # :server:check runs the Ktor suite twice (routerTest)
./gradlew :server:run                                   # Ktor host: http://localhost:8080/health
(cd server/workers && npm ci && npm run dev)            # Cloudflare host (workerd): http://localhost:8787/health

# Code quality — run before every commit
./scripts/run_pr_checks.sh
./gradlew spotlessApply

# Tests
./gradlew jvmTest                                      # fastest feedback loop: all modules, JVM target
./gradlew testAndroidHostTest                          # the same commonTest suites on the Android target
./gradlew :features:play:presentation:jvmTest          # one module
./gradlew :features:play:presentation:jvmTest --tests "*PlayViewModelTest*"
./gradlew :libs:chess:wasmJsNodeTest                   # libs/chess also runs on wasm (Node, no browser needed)
./gradlew iosSimulatorArm64Test                        # macOS only

# Coverage (aggregated through the Android shell)
./gradlew :apps:android-app:koverHtmlReport
```

**`./gradlew test` does not run KMP tests.** KMP modules have per-target tasks (`jvmTest`,
`testAndroidHostTest`, `iosSimulatorArm64Test`, `wasmJsTest`). `wasmJsTest` needs a headless browser and is
not part of the default checks.

**iOS needs macOS to link.** On Linux/Windows the iOS sources still compile (`compileKotlinIosSimulatorArm64`),
which validates the iOS Metro graph; linking the framework and running the app need Xcode.

## Module structure

```
apps/            Deliverables (shells). Nothing outside apps/ ships on its own.
  app/           KMP — the shared half of the composition root: App(), nav host, AppEntryPoint
  android-app/   Android application — Application, MainActivity, the Android @DependencyGraph
  ios-app/       KMP iOS framework + iosApp/ Xcode project — MainViewController, the iOS graph
  desktop-app/   JVM application — main(), the desktop graph
  web-app/       wasmJs application — main(), the web graph, index.html
features/<name>/ One vertical slice per feature: domain/ → data/ → presentation/
libs/            Cross-cutting building blocks: di, coroutines, logging, network, navigation, designsystem
build-logic/     Convention plugins (`template.*`). Module build files stay a few lines long.
```

Project modules (✅ exists; the rest are planned — create them as their phase starts, not before):

```
libs/chess ✅         Pure-Kotlin chess rules: Position, Move, FEN/SAN/PGN, legal moves, results. Also on the server.
libs/chessboard ✅    Stateless Compose board: pieces, legal-move dots, drag/tap, arrows, highlights, promotion
libs/engine ✅       ChessEngine interface, Stockfish adapter, Kotlin bots, bot profiles, win-probability
libs/coach ✅        Move classification, tactical motif detectors, game analysis (pure Kotlin)
libs/coachui ✅      The coach's face and voice in Compose: avatar, motif sentences, classification badges
libs/api-contract ✅ DTOs + WebSocket messages + error codes shared by app and server (KMP incl. jvm)
libs/api-client ✅  Ktor client for the backend, on top of libs/network; enforces OnlineAccessGate
libs/storage ✅      KeyValueStore and SecureStore + per-platform implementations, provided by each shell's graph factory
libs/parental ✅     Parental PIN/password (hashed), ParentalGate, OnlineAccessGate — offline-only by default
features/play ✅      Local pass-and-play and games vs bots (tab "Jugar")
features/profiles ✅  Local player profiles (several children per device): "¿Quién juega?", management, per-profile data
features/credits ✅   Credits and third-party licenses (pure UI, reached from Ajustes)
features/review ✅    Post-game review with the coach: "Mis partidas", analysis, key moments, retries
features/puzzles ✅   Lichess puzzles (daily, rated, by theme, streak)
features/lessons ✅   Lessons with stars: how pieces move, check, mate, castling, en passant…
features/medals ✅    Practice streak (rest days allowed) and milestone medals
features/account ✅  Invitation redeem, family profiles, linked devices
features/online ✅   Club members, challenges, online games
server/ ✅           Ktor (JVM) + SQLite backend, Docker image — the Ktor host of server/core
server/core ✅       Backend core (jvm + js): schema, services, ApiRouter — shared by both hosts (ADR-0009)
server/workers ✅    Cloudflare Workers + Durable Object host of server/core (Kotlin/JS, wrangler)
tools/              JVM utilities: bot-arena calibration ✅, puzzle-pack builder ✅
```

### Chess-specific rules

- **All chess rules live in `libs/chess`** (ADR-0005). No feature re-implements move legality, check detection or
  notation. External chess-library types never leak outside `libs/chess`.
- **Engines only through `ChessEngine`** (ADR-0006). One Stockfish instance per app; every search is cancellable
  and runs off the main thread. Tests use a `FakeChessEngine`.
- `libs/chess`, `libs/coach` and `libs/api-contract` must stay free of Compose and Ktor: the server consumes them.
  `libs/chess` and `libs/api-contract` also build for Kotlin/JS (the Cloudflare host): keep them free of `java.*`.
- A backend endpoint lives in `server/core`'s `ApiRouter` **and** in the Ktor routes; `:server:routerTest` keeps
  them equal. Backend services stay synchronous: the Durable Object host runs each request without awaiting.
- Every rules change comes with tests: **perft** for move generation, FEN round-trips, SAN edge cases. Every coach
  motif detector has positive and negative FEN-based tests.
- The board is stateless (`ChessBoard(state, onMove…)`); game state lives in ViewModels / `Game`.

### Dependency rules

| From → To | Allowed? |
|---|---|
| `features/*/presentation` → own `domain` | ✅ |
| `features/*/data` → own `domain`, `libs/*` | ✅ |
| `features/*/domain` → anything but `kotlinx-*`, `libs/chess` and `libs/coach` | ❌ — domain is pure Kotlin (`libs/chess` and `libs/coach` are too) |
| `features/A/*` → `features/B/presentation` | ❌ — share through B's `domain` or a contract in `libs/` |
| `features/A/presentation` → `features/B/domain` | ⚠️ only when A genuinely consumes B's data; prefer a use case |
| `features/A/data` → `features/profiles/domain` | ✅ to store data per profile (`scopedKey`, `ProfileDataOwner`) |
| `libs/*` → `features/*` | ❌ never |
| `apps/app` → every feature and lib | ✅ **`api`**, see DI below |
| a shell → `apps/app` | ✅ and nothing feature-specific beyond that |

## Architecture

### Layers per feature

- **`domain/`** — models, repository *interfaces*, use cases (`operator fun invoke`, one action each). Pure
  Kotlin + coroutines; the only framework allowed is `@Inject` on use cases. No Compose, no Ktor. It is the
  contract the other two layers meet on.
- **`data/`** — `RepositoryImpl` (`@ContributesBinding(AppScope::class)`), DTOs, data sources. DTOs never leave
  this module: map to domain models at the repository boundary.
- **`presentation/`** — routes, screens, ViewModels, UI models. Applies `template.kmp.feature`.

A feature that is pure UI (an "about" screen) may have only `presentation/`. Add `domain`/`data` the moment it
owns data. `features/play` (persisted game state, use cases, Compose UI tests) and `features/settings` (local
state, observed by `App()`) are the reference implementations. Persistent local data goes through
`KeyValueStore` (`libs/storage`), which each shell provides.

### Presentation pattern — UiState + ViewModel

- One `StateFlow<XxxUiState>` per screen, where `XxxUiState` is a `sealed interface`
  (`Loading` / `Content` / `Error` / `Empty` …). The UI renders state; it holds no business logic.
- User actions are plain ViewModel methods (`viewModel.retry()`, `viewModel.onItemClick(id)`).
- One-shot effects (navigate, snackbar) go through a `Channel<XxxEvent>` exposed as a `Flow` — never as state.
- A failure becomes an `Error` state **and** is logged through the injected `Logger` — never swallowed.
  Rethrow `CancellationException`.
- Screens are split in two: `XxxRoute`-level entry (`entry<XxxRoute> { … metroViewModel() … }`) and a
  **stateless** `XxxScreen(state, onAction…)` composable that has a `@Preview` and is what tests target.
- ViewModels are contributed with `@ViewModelKey @ContributesIntoMap(AppScope::class)` and obtained with
  `metroViewModel()`. Route arguments use `@AssistedInject` + a `ManualViewModelAssistedFactory` and
  `assistedMetroViewModel<VM, VM.Factory> { create(route.id) }` (the template's `HomeDetailViewModel` showed it;
  see `goda87/template_cmp`).

### Dependency injection — Metro

[Metro](https://zacsweers.github.io/metro/) is the compile-time DI framework, on every target.

- Bindings are **contributed**, never listed by hand: `@ContributesBinding`, `@ContributesIntoSet`,
  `@ContributesIntoMap`, `@ContributesTo` + `@BindingContainer` objects with `@Provides`.
- **Each shell declares its own `@DependencyGraph(AppScope::class)`.** Metro merges contributions where the graph
  is *declared*, so a graph cannot be shared as a binary: every shell compiles its own.
- **`apps/app` depends on every feature/lib with `api`, not `implementation`.** Contributions are discovered from
  the compile classpath of the module that declares the graph (the shell). A module behind `implementation`
  contributes nothing, and the symptom is `[Metro/MissingBinding]` in a shell, naming a type nobody touched.
- Adding a module to `apps/app` therefore means every binding it contributes must be constructible **on every
  target**. Verify with a shell compile (`:apps:desktop-app:compileKotlin` is the fastest), not the module's own.
- Platform inputs that exist before the graph (Android `Context`, the HTTP engine, the debug flag) enter through
  the graph's `@DependencyGraph.Factory` as `@Provides` parameters.

### Platform decisions live in the composition root

Library and feature code receives platform choices — the HTTP engine, a platform service, a native SDK — as
injected interfaces; it does not pick them. Prefer, in this order:

1. **Pure `commonMain`** code (most code).
2. **An interface in `commonMain`, bound per platform by the shell** (e.g. `HttpClientEngineFactory`, a
   `ShareService`). Keeps the library testable with fakes.
3. **`expect`/`actual`** only for tiny, stateless platform facts (`ioDispatcher`, `platformName`).

Intermediate source sets exist for code shared by a subset of targets: `nonAndroidMain` (jvm + wasmJs + ios) and
`nonIosMain` (android + jvm + wasmJs), plus Kotlin's default `appleMain`, `webMain`… (see
`build-logic/.../KotlinMultiplatform.kt`).

### Navigation — Navigation 3, contributed per feature

- Routes are `@Serializable` classes/objects implementing `NavKey`, living next to their screen.
- A feature registers its screens with a `@ContributesIntoSet(AppScope::class) SubgraphContributor`:
  `contribute()` adds the `entry<Route> { … }` calls; `routeSerializers` registers every route it adds in the
  polymorphic `NavKey` scope. **No app or shell code imports a feature route.**
- `routeSerializers` is abstract on purpose. The back stack is persisted with a `PolymorphicSerializer(NavKey)`
  on **every** platform (Kotlin/Native and wasm have no reflection), so a route missing from it crashes with
  `Serializer for subclass 'X' is not found in the polymorphic scope of 'NavKey'` the first time it is pushed.
- Bottom-bar tabs are contributed as `TopLevelDestination` (`@Provides @IntoSet`), ordered by `order`.
- Navigate through `Navigator` (`navigate`, `goBack`, `PopUpTo`), handed to `contribute()`. Each tab keeps its own
  back stack.

### Resources and strings

- Compose Multiplatform resources (`src/commonMain/composeResources/`). A module that owns resources applies
  `alias(libs.plugins.jetbrains.compose)` itself (the convention plugins do not, on purpose: it registers ~100
  tasks per module).
- Strings shared by many features live in `libs/designsystem` (`common_*` keys). Feature strings live in the
  feature and are prefixed with the feature name (`play_title`).
- Never hard-code user-visible text in a composable.

### Design system

`libs/designsystem` owns `AppTheme` (Material 3 color schemes, typography, shapes), spacing tokens and reusable
components (`LoadingContent`, `ErrorContent`, `EmptyContent`, `AppTopBar`). Features use these instead of styling
Material components ad hoc. If a component is missing, add it to the design system rather than building a one-off
in a feature.

## Code style

- Kotlin official style, 120 columns, trailing commas. Enforced by **Spotless (ktlint)** and **Detekt**:
  run `./gradlew spotlessApply` before committing; CI (`.github/workflows/ci.yml`) runs `./scripts/run_pr_checks.sh` on Linux plus the iOS link and tests on macOS.
- **Explicit API mode** is on in every library: declare `public`/`internal` explicitly. Default to `internal`;
  only what another module needs is `public`.
- Import types in the file's import block; use a fully qualified name in code only when two imports clash.
- No `!!`. No `GlobalScope`. Inject dispatchers (`@IoDispatcher`) instead of calling `Dispatchers.IO`.
- Comments explain *why*, not *what*. A constraint that is not visible in the code deserves a comment or a
  `PHASE_LOG` entry.

## Testing

- `commonTest` with `kotlin.test`, `kotlinx-coroutines-test` and Turbine. Fakes over mocks: write a `FakeXxx`
  implementing the domain interface (mocking libraries do not run on Kotlin/Native or wasm). `NoOpLogger`
  stands in for the `Logger`.
- Test names are camelCase (`loadsItemsSortedByTitle`), not backticked sentences: `commonTest` also compiles
  for Native and wasm, which reject spaces in function names.
- Network code is tested with Ktor's `MockEngine`.
- ViewModels: `Dispatchers.setMain(StandardTestDispatcher())` in `@BeforeTest`, `resetMain()` in `@AfterTest`.
- Compose UI tests run on the JVM target (`jvmTest` + `libs.jetbrains.compose.ui.test`), no device needed.
- A bug fix comes with a test that fails without it.

## Adding a feature — checklist

1. Create `features/<name>/{domain,data,presentation}` (copy `features/play` and rename) and `include` them in
   `settings.gradle.kts`.
2. `domain`: models + repository interface (+ use cases). `data`: `@ContributesBinding` implementation.
3. `presentation`: route(s), `XxxScreen`, `XxxViewModel`, and a `@ContributesIntoSet SubgraphContributor` whose
   `routeSerializers` lists **every** route it registers. A tab also provides a `TopLevelDestination`.
4. Add the modules to `apps/app/build.gradle.kts` with **`api(...)`**.
5. Verify: `./gradlew :apps:desktop-app:compileKotlin :apps:android-app:assembleDebug` and the module's `jvmTest`.
6. Update `SYSTEM_MAP.md` (features table). Add a `PHASE_LOG` entry only if you introduced a constraint.

## Do not

- Do not add a module to `apps/app` with `implementation` — see DI.
- Do not reference a feature's route or screen from `apps/*` — contribute it.
- Do not put Android/iOS-only APIs in `commonMain`, or reach for `expect`/`actual` when an injected interface will
  do.
- Do not hand-edit generated code (`build/generated/**`, `AppBuildConfig`).
- Do not commit secrets: `local.properties`, `secrets/`, keystores and `*.jks` are git-ignored for a reason.
- Do not add open discovery, global search, public profiles, free-text chat, ads, third-party analytics or
  in-app purchases — see `docs/SAFETY_PRIVACY.md`. Relaxing a safety rule needs a new ADR and the owner's approval.
- Do not return profiles or games that the caller does not share a club with; filter in the query, not in memory.
- Do not trust the client in online games: the server validates every move with `libs/chess`.
- Do not add a client SDK that lacks a wasmJs target for online features (ADR-0007).
- Do not make network calls outside `libs/api-client`, bypass `OnlineAccessGate`, or ship online enabled by
  default (ADR-0008). External links go through `ParentalGate`.
- The repo is **public** (GPL-3.0-or-later, ADR-0006): never commit secrets, real invite codes, `TEAM_ID`-style
  personal identifiers you are unsure about, or data about real children.
- Do not commit the full Lichess puzzle database or engine binaries/NNUE files by hand; they come from
  dependencies or `tools/` scripts.
