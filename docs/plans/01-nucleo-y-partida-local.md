# Fase 1 — Núcleo de ajedrez y partida local

**Objetivo:** padre e hijo juegan una partida completa y correcta en el mismo dispositivo, en las 4 plataformas.

## Alcance

- `libs/chess`: reglas completas en Kotlin puro (KMP: android, jvm, ios, wasmJs).
- `libs/chessboard`: componente Compose del tablero, reutilizable por partida, bots, entrenador, puzzles y online.
- `features/play`: pantalla de partida local "pasa y juega", con guardado/reanudación.
- Retirar `features/home` (muestra de la plantilla).

Fuera: bots, reloj competitivo, online.

## Tareas

### 1.1 Spike de librería de reglas (½–1 día)
- [x] Añadir `chess4kt` y `kchesslib` en un módulo temporal; ejecutar **perft** (posición inicial a profundidad 5,
      "Kiwipete" a 4, y las posiciones 3–6 de la Chess Programming Wiki) en `jvmTest` y `wasmJsTest`/iOS compile.
- [x] Verificar licencias (LICENSE en cada repo).
- [x] Decidir: librería detrás de adaptador **o** generador propio. Registrar en ADR-0005 (pasar a *Accepted*). → **kchesslib** detrás de adaptador.

### 1.2 `libs/chess` — dominio
- [x] Tipos propios: `Square`, `Piece`, `Side`, `Move` (UCI), `Position` (inmutable), `GameState`,
      `GameResult` (`Checkmate`, `Stalemate`, `Repetition`, `FiftyMoves`, `InsufficientMaterial`, `Resign`,
      `Agreement`, `Timeout`).
- [x] `Position.legalMoves()`, `Position.play(move)`, detección de jaque/mate/ahogado/tablas.
- [x] FEN (parse/serialize), SAN (parse/format, con desambiguación), UCI, PGN (export; import básico).
- [x] `Game`: historial, deshacer, repetición triple (hash Zobrist o FEN sin contadores).
- [x] Tests: perft, FEN round-trip, SAN de casos raros (enroque, al paso, coronación con jaque, desambiguación
      doble), finales de partida.
- [x] Sin dependencias de Compose/Ktor (es usado por el **servidor** en fase 5).

### 1.3 `libs/chessboard` — UI del tablero
- [x] `ChessBoard(state: BoardUiState, onMove, orientation, …)` sin estado de juego propio (stateless).
- [x] Piezas en **SVG/vector** ("cburnett", Colin M.L. Burnett, **GPLv2+**; convertidas a vector XML con
      `tools/pieces/svg_to_vector.py`) como `composeResources`. Atribución en créditos (pendiente, fase 2.5).
- [x] Interacción: tocar-tocar y arrastrar; puntos de jugadas legales; resaltado de última jugada y jaque;
      selector de coronación; animación de movimiento.
- [x] Flechas y resaltados de casillas (API genérica: la usarán el entrenador y los puzzles).
- [x] Accesibilidad: casillas con `contentDescription` ("caballo blanco en f3"), tamaño mínimo táctil.
- [x] Temas de tablero (`BoardColors.Meadow/Classic/Ocean`) — en `libs/chessboard`, no en `designsystem`: son específicos del ajedrez.
- [x] Tests de UI en `jvmTest` (tocar pieza → muestra destinos; coronación).

### 1.4 `features/play` — partida local
- [x] `domain`: `LocalGameRepository` (partida actual + archivo), casos de uso `PlayMove`, `UndoMove`,
      `EndGame` (rendirse/tablas), `StartNewGame`, `SetRotateBoard`.
- [x] `data`: JSON en `KeyValueStore` (`libs/storage`, propio: SharedPreferences / NSUserDefaults / fichero
      `.properties` / `localStorage`). Ver `PHASE_LOG`.
- [x] `presentation`: `PlayRoute`, `PlayScreen`, `PlayViewModel`, estado de fin de partida, opción "girar tablero cada turno", deshacer, abandonar, ofrecer tablas.
- [x] Pestaña "Jugar" como `TopLevelDestination` (orden 0).
- [x] Strings en `values-es` y `values`.

### 1.5 Limpieza de plantilla
- [x] Borrar `features/home` y sus `include`, actualizar `apps/app/build.gradle.kts`.
- [x] Persistir `settings` (tema) en vez de en memoria (misma solución de persistencia que 1.4).
- [ ] Icono y colores provisionales. *(pendiente: lo dejamos para cuando haya nombre/estética definitivos)*

## Criterios de aceptación
- Perft correcto en las posiciones de referencia en **jvm** (y compila en los 4 targets).
- Una partida completa (incluyendo enroque, al paso, coronación y mate) se juega en Android, Desktop y Web.
- Cerrar la app y reabrirla reanuda la partida.
- `./scripts/run_pr_checks.sh` en verde.

## Riesgos
- Rendimiento del generador en wasm: medir perft(4) en navegador; el bot de fase 2 lo necesita rápido.
- Arrastrar piezas en web/desktop con ratón vs táctil: probar ambos.
