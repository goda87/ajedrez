# SYSTEM_MAP.md

Where things live. Read this before exploring — it answers *where*; `docs/adr/` answers *why*; `docs/plans/`
answers *what's next*.

## Project docs

| File | Purpose |
|---|---|
| `docs/PRODUCT.md` | Vision, users, features, non-goals |
| `docs/ROADMAP.md` | Phases, status, pending owner decisions |
| `docs/plans/01…07-*.md` | Task lists per phase |
| `docs/SAFETY_PRIVACY.md` | Child-safety and privacy requirements (accounts, clubs, online) |
| `docs/research/motores-ajedrez.md` | Engines, chess libraries, open datasets |
| `docs/research/hosting-backend.md` | Backend options and hosting costs |

## Entry points

| File | Purpose |
|------|---------|
| `apps/app/src/commonMain/kotlin/com/goda87/ajedrez/app/App.kt` | Root composable on every platform: theme, ViewModel factory, nav host |
| `apps/app/src/commonMain/kotlin/com/goda87/ajedrez/app/navigation/AppNavHost.kt` | Builds tabs + screens from contributed `TopLevelDestination`s / `SubgraphContributor`s; bottom bar ↔ rail |
| `apps/app/src/commonMain/kotlin/com/goda87/ajedrez/app/di/AppEntryPoint.kt` | What `App()` reads from a graph. Every shell's graph extends it |
| `apps/app/src/commonMain/kotlin/com/goda87/ajedrez/app/di/AppConfigModule.kt` | Generated `AppBuildConfig` → `AppInfo`, `NetworkConfig` bindings |
| `apps/android-app/src/main/kotlin/com/goda87/ajedrez/android/` | `MainApplication` (owns the graph), `MainActivity`, `di/AndroidAppGraph` |
| `apps/ios-app/src/iosMain/kotlin/com/goda87/ajedrez/ios/` | `MainViewController()` (called from Swift), `IosAppGraph` |
| `apps/ios-app/iosApp/` | Xcode project. `iOSApp.swift` is the whole Swift side; `Configuration/Config.xcconfig` holds bundle id / team |
| `apps/desktop-app/src/main/kotlin/com/goda87/ajedrez/desktop/Main.kt` | Desktop `main()`, `DesktopAppGraph` |
| `apps/web-app/src/wasmJsMain/kotlin/com/goda87/ajedrez/web/Main.kt` | Web `main()`, `WebAppGraph`; `resources/index.html` |
| `gradle.properties` (`APP_*`) | App name, application id, base package, version, API base URL |
| `gradle/libs.versions.toml` | Every dependency version and the `template.*` plugin aliases |

## Shells (`apps/`)

| Module | Kind | Graph | HTTP engine |
|---|---|---|---|
| `apps/app` | KMP library — shared composition root | — (provides `AppEntryPoint`) | — |
| `apps/android-app` | Android application | `AndroidAppGraph` | OkHttp |
| `apps/ios-app` | KMP → `Shared.framework` + Xcode project | `IosAppGraph` | Darwin |
| `apps/desktop-app` | JVM application | `DesktopAppGraph` | CIO |
| `apps/web-app` | wasmJs application | `WebAppGraph` | Js |

## Features (`features/`)

| Feature | Modules | Responsibility |
|---|---|---|
| `play` | `domain`, `data`, `presentation` | Tab "Jugar" (start destination): game vs a person (pass and play) or a bot, persisted per profile in `KeyValueStore` (`profile.<id>.play.current` / `.play.archive` / `.play.bots`; `PlayProfileData` adopts/deletes them), undo/draw/resign/rematch, board rotation. `NewGameRoute`: two-player game with the profiles (or a guest) on each side + bot gallery + side picker. `Players` names both sides (shown, saved, PGN tags via `Game.toPgn(players)`). Results vs each bot: `RecordBotResultUseCase` (called by `PlayViewModel` when a bot game ends; the last ending of a game counts) + `StoredBotResultsRepository`; `ObserveBotProgressUseCase` gives beaten bots and the next one (weakest not beaten), shown in the gallery. `EngineBotPlayer` (data) adapts `libs/engine`; bot names/avatars live in `BotUi.kt`. Coach (plan 3.3; vs a bot, and each profile in a two-player game via `ResolveCoachedSidesUseCase`): `CoachSettings` per profile (`play.coach`, `StoredCoachSettingsRepository`; child on, adult off), `CoachTurns` in `PlayViewModel` (review before the bot answers, warning, praise, hints) over `libs/coach`'s `Coach`, `CoachPanel` in `CoachUi.kt` (sentences from `libs/coachui`), `CoachSettingsRoute` (a `SettingsLink`). "Mis partidas" button and "Revisar partida" (finished game) open the review through `GameReviewLinks` |
| `review` | `domain`, `data`, `presentation` | Post-game review (plan 3.4). `GamesRoute` "Mis partidas" (the finished game on the board + the archive, from play's use cases) and `ReviewRoute(gameKey)`, opened by play through `GameReviewLinks` (libs/navigation) with the game's `contentKey`. `AnalyseGameUseCase` (cache or `GameAnalyzer`, with progress) + `StoredReviewRepository` (`profile.<id>.review.analyses`, newest 50; `ReviewProfileData`). `KeyMoments` (3 costliest slips of the human sides), retries checked with `GameAnalyzer.classify` (`solvesMoment`: excellent or better). `OpeningBook` from the bundled Lichess `files/openings.tsv` (CC0), loaded once by `OpeningBookLoader`. Screen: board + arrows, `EvalGraph`, accuracies, coach card, key moments, move list with `MoveClassBadge` |
| `medals` | `domain`, `data`, `presentation` | "Mis medallas" (plan 4, motivation). Practice days per profile (`profile.<id>.medals.practice`, `StoredPracticeRepository`), recorded by puzzles and lessons through `RecordPracticeUseCase`; `PracticeStreak` (days in a row, one rest day allowed). `Medal` milestones decided by `MedalFacts` (lessons, puzzles, rating, practice). Opened from the Aprender and Problemas homes through `MedalsLink` (libs/navigation) |
| `lessons` | `domain`, `data`, `presentation` | Tab "Aprender" (plan 4): 12 lessons in `LessonCatalog` (piece moves, values, check, mate, ladder mate, castling, en passant), each a list of `LessonStep(fen, goal, maxMoves)`. `StepRun` plays a step: one-move goals reject other moves; in multi-move steps the other side passes (`Position.passTurn`) unless in check, except in the mates, where its king fights back (`Opponent`). Stars by slips (`Stars`), best kept per profile (`profile.<id>.lessons.progress`). Texts in `LessonTexts.kt` (`lesson_<id>_title`, `lesson_<id>_<n>`) |
| `puzzles` | `domain`, `data`, `presentation` | Tab "Problemas" (plan 4). `files/puzzles.tsv` (31k Lichess puzzles, CC0, built by `tools/puzzle-pack`) loaded once by `PuzzleBookLoader` (a `PuzzleBookSource`). `PuzzleAttempt` plays a puzzle (setup move first, any checkmate also solves), `PuzzleRating` (Glicko-2 without volatility, starts at 600), `PuzzlePicker` (near the rating, not seen lately), modes `PuzzleMode` daily / rated / theme / streak. Progress per profile (`profile.<id>.puzzles.progress`, `StoredPuzzleProgressRepository`, `PuzzlesProfileData`); `Today` gives the date. Screens: `PuzzlesRoute` (home) and `PuzzleRoute(mode, theme)` |
| `credits` | `presentation` | "Créditos y licencias" (a `SettingsLink`): free-software notice, source-code link (opened through `ParentalGate`), third-party credits (`Credits.kt`, keep in step with runtime deps) and the bundled license texts (`composeResources/files/licenses/`; the GPL copy must equal the root `LICENSE`, a test checks it) |
| `profiles` | `domain`, `data`, `presentation` | Local player profiles (nickname + piece avatar + colour + child/adult). `ProfileGate` (an `AppGate`): first-run "¡Hola!" form and "¿Quién juega?" when there are several. `ProfilesRoute` (from Ajustes): add/edit/reorder/delete (a confirmation, then the parental PIN), switch player (also `SwitchPlayerAction`, a `TopBarAction` in Jugar). Per-profile data: `ProfileId?.scopedKey()` + `ProfileDataOwner` set |
| `account` | `domain`, `data`, `presentation` | "Cuenta online" (a `SettingsLink` shown only when online is open, behind `ParentalGate`): redeem an invitation with the device's players, link a device by code, link online children to local players, and — with the adult here — add, rename, avatar, clubs, erase a child or the family, devices and link codes. `ServerOnlineAccountRepository` maps the backend to `AccountProblem`s; a PIN reset forgets the sessions |
| `online` | `domain`, `data`, `presentation` | The "Online" tab (`requiresOnline`): as the active player's linked session — "Te toca", challenges received and sent, siblings and clubmates to challenge (turn-based with optional days per move, or live 10+5), block and report; the online game screen (board on the player's turn only, server-refereed moves, draws, resignation, closed reactions, live clocks). Live updates through `OnlineEvents` reload what is on screen |
| `settings` | `domain`, `data`, `presentation` | Theme mode (observed by `App()`, stored in `KeyValueStore`), "Control parental" (the "Solo offline" switch and create/change PIN, both through `ParentalGate`), contributed `SettingsLink`s, app version |


## Libraries (`libs/`)

| Lib | Purpose |
|---|---|
| `chess` | Chess rules (ADR-0005): `Square`, `Piece`, `Move`, `Position` (immutable, legal moves, check/mate, SAN, castling rights, `passTurn` for lessons; `attacks`/`attackers`/`ray` in `Attacks.kt`), `Game` (history, undo, automatic draws, PGN), `GameResult`. kchesslib only inside `KChessAdapter` |
| `di` | `@DebugBuild`, `@ApplicationScope` (graph-lifetime `CoroutineScope`), `AppInfo` |
| `chessboard` | `ChessBoard(state, onMove)`: stateless Compose board — tap/drag, legal-move dots, last move, check, promotion picker, arrows/highlights, a11y per square (`square_e4` test tags). `BoardUiState`, `BoardColors` presets. `localizedSan(san)`: moves in the language's piece letters (`board_san_pieces`). Pieces: cburnett (GPLv2+) from `tools/pieces/` |
| `engine` | `ChessEngine` (`bestMove` with `UCI_Elo`, MultiPV `analyse`), `StockfishChessEngine` over `UciBackend` (`NativeStockfishBackend` in `nonWebMain`, `WorkerStockfishBackend` in wasm, served from `stockfish/`), `WinProbability`, `BotCatalog` / `BotStrategy` / `BotFactory` (Kotlin bots up to ≈ 1250, Stockfish above; `approxElo` measured by `tools/bot-arena`) |
| `coach` | The coach (phase 3), pure Kotlin on top of `engine`. `MoveClassifier` (pure): `PositionEval` before/after → `MoveVerdict` (`MoveClass` best … blunder, missed win, brilliant; win-chance loss; Lichess accuracy), thresholds in `CoachThresholds`. `PositionEvaluator` (one per app, FEN cache) and `GameAnalyzer` (one move, or a whole game in N + 1 searches). `jvmTest` checks the thresholds against the real Stockfish. `Motifs.detect(MoveContext)`: engine-free `MotifDetector`s (mate in one missed/allowed, hanging piece, missed capture, bad trade, fork, pin/skewer, discovered attack, opening principles); texts live in the UI |
| `coachui` | The coach's face and voice in Compose, shared by play and review: `CoachAvatar`, `coachName()`, `motifText(Motif)`, `yourPiece`/`theirPiece`, `MoveClass.label()`/`.color`, `MoveClassBadge`. Public `Res` (tests check sentences against it) |
| `coroutines` | `@IoDispatcher` / `@DefaultDispatcher` / `@MainDispatcher` bindings |
| `storage` | `KeyValueStore` (+ `InMemoryKeyValueStore`); `SharedPreferencesStore` / `UserDefaultsStore` / `PropertiesFileStore` (`~/.ajedrez/`) / `LocalStorageStore`, chosen by each shell's graph factory. `SecureStore` for tokens: `KeystoreSecureStore` / `KeychainStore` / `PrivateFileSecureStore` / `BrowserSecureStore` |
| `logging` | `Logger` seam, `ConsoleLogger` default binding, `NoOpLogger` for tests/previews |
| `network` | `createHttpClient()`, `NetworkModule` (the app's `HttpClient`), `HttpError`, `AppJson`. Engine injected by the shell |
| `navigation` | `Navigator`, `NavigationState`, `SubgraphContributor`, `TopLevelDestination`, `PopUpTo`, `NavKeySerializer`, `AppGate` (UI shown before the app, nested by `App()`), `SettingsLink` (a settings entry opening another feature's route), `TopBarAction` (a button another feature puts in a tab's top bar), `GameReviewLinks` (the review's routes, for play), `MedalsLink` |
| `parental` | Parental control (ADR-0008), device-wide: `ParentalPin` (PBKDF2-HMAC-SHA256 + salt in `Pbkdf2.kt`, lock-out after 5 wrong tries), `OnlineAccessGate` / `OnlineAccess` ("Solo offline", closed on a new install), `ParentalGate` (`requestUnlock(reason)`, `changePin()`) drawn app-wide by `ParentalGateHost` (an `AppGate`), `ParentalResetListener` (online features sign out on "He olvidado el PIN"), `rememberExternalLinkOpener` (the only way to open an external link) |
| `api-contract` | DTOs, `ServerEvent`, roles and `ErrorCodes` shared by app and server (`AccountDtos.kt`, `GameDtos.kt`, `Roles.kt`, `Errors.kt`). kotlinx-serialization only: no Compose, no Ktor |
| `api-client` | The only way to the backend: `ApiClient.http` refuses every request with `OnlineDisabledException` while the gate is closed; `whileOnline { }` runs long-lived connections (WebSocket) and cancels them when it closes. `AccountApi`, `FamilyAdminApi`, `ChallengesApi`, `GamesApi` (every endpoint, `ApiException` with the server's code), `OnlineSessions` (tokens in `SecureStore`, linked to local profiles), `OnlineEvents` (event stream with reconnection and backoff) |
| `designsystem` | `AppTheme` (colors, spacing), `AppTopBar`, `LinkCard`, `LoadingContent` / `ErrorContent` / `EmptyContent`, `common_*` strings. Re-exports Material 3 + icons |

## Server (`server/`)

The backend (phase 5, ADR-0007, ADR-0009), never part of `apps/app`: one core, two hosts.

| Module | What |
|---|---|
| `server/core` (`:server:core`, jvm + js) | SQLDelight schema (`src/commonMain/sqldelight/migrations/N.sqm`, queries in `*.sq`), the services (`Invites`, `DeviceLinks`, `DeviceTokens`, `Profiles`, `Challenges`/`Blocks`, `Games`, `Policies.kt`), `ServerServices` (all of them + `clubRoleOf` and the account reads), `AdminCli`, and `ApiRouter`: the whole REST API, host-independent and synchronous (auth, roles, club checks, errors, CORS, rate limits, `POST /v1/admin/command`). `Platform.kt` (secure random, SHA-256, NFD) per platform. jsMain: `SyncSqlDriver` (SQLDelight over a synchronous `SqlBackend`) and `SqlDump` (backups as SQL text) |
| `server` (`:server`, Ktor) | The Ktor host, described below; `routerTest` runs its suite through `ApiRouter`, `contractTest` plays the end-to-end scenario against `AJEDREZ_CONTRACT_URL` |
| `server/workers` (`:server:workers`, Kotlin/JS) | The Cloudflare host (plan 05b): `WorkerServer` runs the core in one Durable Object (SQLite, WebSockets with the Hibernation API, `SocketPresence`, alarm for live clocks / revoked sessions / daily R2 backup); `worker/index.js` is the runtime glue, `wrangler.toml` the deployment, `scripts/worker-admin.sh` the admin CLI. Runbook: `docs/runbooks/backend-cloudflare.md` |

The Ktor host: a JVM application on Ktor (CIO) + SQLite through the core's SQLDelight schema. `Application.module(ServerDependencies)`
installs everything; `DeviceTokens` (hashed bearer tokens, 180 days unused → expired); `Auth.kt` route helpers
`signedIn` / `withRole` / `inClub` (outsiders get 404); `codeEntry` (strict rate limit); `redactPath` masks typed
codes in logs. Plan 5.2: `Invites` (codes like `TORRE-7KQ2X`, redeem with parental consent → family account, adult
+ children, sessions), `DeviceLinks` (6-digit link codes), `Policies.kt` (`Nicknames` filter with
`resources/blocked-nicknames.txt`, `Avatars`, `Terms`, `Platforms`), `AccountRoutes.kt` (invites, clubs, family,
devices), `AdminCli` (`server club create …`, `server invite create …`). The "who may play whom" rule is the
`mayPlay` query in `Profile.sq`. Plan 5.3: `Challenges` + `Blocks`, `Games` (every move checked with libs/chess,
idempotent per ply, draws, resignation, days per move, reactions), `EventHub` + `EventTickets` (`WS /v1/events`),
routes in `GameRoutes.kt`; read-then-write work goes through `writeTransaction`. `server/Dockerfile` (built by CI), `server/docker-compose.yml` with Caddy. See
`server/README.md`.

## Tools (`tools/`)

Developer utilities: JVM-only, never shipped, not part of `apps/app`.

| Tool | Purpose |
|---|---|
| `bot-arena` | Bot calibration (plan 2.4). `match` plays two bots (or the anchor `sf1320`, Stockfish at `UCI_Elo` 1320), `ladder` runs the calibration matches in parallel processes (one native Stockfish per process), `rate` fits Elo (Bradley–Terry, anchored) and checks each level beats the previous > 65 %. Run: `./gradlew :tools:bot-arena:installDist && tools/bot-arena/build/install/bot-arena/bin/bot-arena ladder` |
| `puzzle-pack` | Builds the puzzles pack from the Lichess puzzle database (never committed): rating 400–1600, popular, short, child-friendly themes, 2500 per 100-point band, every move checked with libs/chess. See `tools/puzzle-pack/README.md` |
| `pieces` | `svg_to_vector.py`: converts the cburnett SVGs to vector drawables for composeResources |

## Build logic (`build-logic/convention/`)

| Plugin | Use it for |
|---|---|
| `template.kmp.library` | Any KMP module. Then call `kotlin { configureTargets() }` |
| `template.kmp.compose` | Compose UI in a non-feature KMP module (design system, `apps/app`) |
| `template.kmp.feature` | A feature's `presentation` module: library + compose + Metro + serialization + nav/designsystem deps |
| `template.metro` | Metro DI in any module (adds `:libs:di`, and `metrox-viewmodel` with Compose) |
| `template.android.application` | The Android shell: identity from `gradle.properties`, build types, signing |
| `template.ios.application` | The iOS shell: `Shared` static framework + compose resource packaging |
| `template.codequality` | Detekt + Spotless. Applied by all of the above |
| `template.kover` | Coverage aggregation (applied to `apps/android-app`) |

`buildlogic.configureTargets()` declares jvm + wasmJs + iosArm64 + iosSimulatorArm64 (Android comes from the
plugin) and the `nonAndroidMain` / `nonIosMain` intermediate source sets.
`buildlogic.tasks.GenerateBuildConfigTask` writes `AppBuildConfig` for `apps/app`.

## Finding things

| Question | Where |
|---|---|
| Where does a feature register its screens / tab? | `grep -rn "SubgraphContributor\|TopLevelDestination" features/<name>/` |
| Why does a shell report `[Metro/MissingBinding]`? | The providing module is missing from `apps/app/build.gradle.kts`, or is `implementation` instead of `api` |
| Why does pushing a route crash with "not found in the polymorphic scope"? | The route is missing from its contributor's `routeSerializers` |
| Where is the app name / id / version set? | `gradle.properties` (`APP_*`), `apps/ios-app/iosApp/Configuration/Config.xcconfig` for iOS |
| Why is it built this way? | `docs/adr/`, then `PHASE_LOG/` |
