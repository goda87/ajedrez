# Agent guidelines

Compose Multiplatform application template — **Android, iOS, Desktop (JVM) and Web (wasmJs)** from one
Kotlin codebase. The UI, ViewModels, navigation and DI graph contributions all live in `commonMain`; each
platform owns only a thin *shell* that builds the dependency graph and hosts `App()`.

`CLAUDE.md` is a symlink to this file. Keep one source of truth.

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

# Code quality — run before every commit
./scripts/run_pr_checks.sh
./gradlew spotlessApply

# Tests
./gradlew jvmTest                                      # fastest feedback loop: all modules, JVM target
./gradlew testAndroidHostTest                          # the same commonTest suites on the Android target
./gradlew :features:home:presentation:jvmTest          # one module
./gradlew :features:home:presentation:jvmTest --tests "*HomeViewModelTest*"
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

### Dependency rules

| From → To | Allowed? |
|---|---|
| `features/*/presentation` → own `domain` | ✅ |
| `features/*/data` → own `domain`, `libs/*` | ✅ |
| `features/*/domain` → anything but `kotlinx-*` | ❌ — domain is pure Kotlin |
| `features/A/*` → `features/B/presentation` | ❌ — share through B's `domain` or a contract in `libs/` |
| `features/A/presentation` → `features/B/domain` | ⚠️ only when A genuinely consumes B's data; prefer a use case |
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
owns data. `features/home` (remote data) and `features/settings` (local state, observed by `App()`) are the
reference implementations.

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
  `metroViewModel()`. Route arguments use `@AssistedInject` + a `ManualViewModelAssistedFactory`
  (see `HomeDetailViewModel`) and `assistedMetroViewModel<VM, VM.Factory> { create(route.id) }`.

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
  feature and are prefixed with the feature name (`home_title`).
- Never hard-code user-visible text in a composable.

### Design system

`libs/designsystem` owns `AppTheme` (Material 3 color schemes, typography, shapes), spacing tokens and reusable
components (`LoadingContent`, `ErrorContent`, `EmptyContent`, `AppTopBar`). Features use these instead of styling
Material components ad hoc. If a component is missing, add it to the design system rather than building a one-off
in a feature.

## Code style

- Kotlin official style, 120 columns, trailing commas. Enforced by **Spotless (ktlint)** and **Detekt**:
  run `./gradlew spotlessApply` before committing; CI runs `./scripts/run_pr_checks.sh`.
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

1. Create `features/<name>/{domain,data,presentation}` (copy `features/home` and rename) and `include` them in
   `settings.gradle.kts`.
2. `domain`: models + repository interface (+ use cases). `data`: `@ContributesBinding` implementation.
3. `presentation`: route(s), `XxxScreen`, `XxxViewModel`, and a `@ContributesIntoSet SubgraphContributor` whose
   `routeSerializers` lists **every** route it registers. A tab also provides a `TopLevelDestination`.
4. Add the modules to `apps/app/build.gradle.kts` with **`api(...)`**.
5. Verify: `./gradlew :apps:desktop-app:compileKotlin :apps:android-app:assembleDebug` and the module's `jvmTest`.
6. Update `SYSTEM_MAP.md` (features table). Add a `PHASE_LOG` entry only if you introduced a constraint.

## Starting a new project from this template

```bash
./scripts/rename_project.sh com.acme.myapp "My App"
```

Rewrites the base package (`com.goda87.ajedrez`), source directories, the application id and the app name
(Android, iOS bundle, desktop, web). Then review `gradle.properties` (`APP_*` keys) and delete the sample
`features/home` content once the first real feature exists.

## Do not

- Do not add a module to `apps/app` with `implementation` — see DI.
- Do not reference a feature's route or screen from `apps/*` — contribute it.
- Do not put Android/iOS-only APIs in `commonMain`, or reach for `expect`/`actual` when an injected interface will
  do.
- Do not hand-edit generated code (`build/generated/**`, `AppBuildConfig`).
- Do not commit secrets: `local.properties`, `secrets/`, keystores and `*.jks` are git-ignored for a reason.
