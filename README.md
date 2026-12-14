# Ajedrez ♟️

App de ajedrez familiar para **Android, iOS, Desktop y Web**, hecha con Kotlin y Compose Multiplatform.

- **Jugar en casa**: padre/madre contra hijo/a en el mismo dispositivo.
- **Bots por niveles**: desde "acabo de aprender" (~100 Elo) hasta Stockfish a plena potencia.
- **Entrenador** al estilo del Coach de chess.com: avisos, pistas y revisión de partida explicada para niños.
- **Puzzles y lecciones** (base de puzzles de Lichess, dominio público).
- **Online cerrado** para la clase y amigos cercanos: solo por invitación, sin chat libre, sin desconocidos.

Estado: **fases 1–4 terminadas** (partida local, bots, entrenador, puzzles y lecciones en las 4 plataformas); en curso la
**fase 5** (backend y online cerrado) y después la **fase 6** (distribución). Ver [`docs/ROADMAP.md`](docs/ROADMAP.md).

## Documentación

| | |
|---|---|
| [`docs/PRODUCT.md`](docs/PRODUCT.md) | Qué es y qué no es la app |
| [`docs/ROADMAP.md`](docs/ROADMAP.md) | Fases y decisiones pendientes |
| [`docs/plans/`](docs/plans/) | Plan detallado de cada fase |
| [`docs/SAFETY_PRIVACY.md`](docs/SAFETY_PRIVACY.md) | Seguridad infantil y privacidad |
| [`docs/research/`](docs/research/) | Motores de ajedrez y hosting barato |
| [`docs/adr/`](docs/adr/) · [`PHASE_LOG/`](PHASE_LOG/) | Decisiones de arquitectura |
| [`AGENTS.md`](AGENTS.md) · [`SYSTEM_MAP.md`](SYSTEM_MAP.md) | Convenciones y mapa del código (para personas y agentes) |

## Arrancar

Requisitos: JDK 21, Android SDK (`local.properties` → `sdk.dir=…`), Xcode 16+ en macOS para iOS.

```bash
./gradlew :apps:android-app:installDebug               # Android
./gradlew :apps:desktop-app:run                        # Desktop
./gradlew :apps:web-app:wasmJsBrowserDevelopmentRun    # Web
open apps/ios-app/iosApp/iosApp.xcodeproj              # iOS (TEAM_ID en Configuration/Config.xcconfig)

./scripts/run_pr_checks.sh                             # formato, lint, tests, todos los shells
```

## Licencia

[GPL-3.0-or-later](LICENSE) — la app incluye Stockfish (GPL-3). Ver ADR-0006.
