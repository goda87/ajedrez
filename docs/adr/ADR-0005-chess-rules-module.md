# ADR-0005 — Reglas de ajedrez en `libs/chess`, Kotlin puro, tipos propios

- **Status:** Proposed (se acepta al cerrar el spike 1.1 de `docs/plans/01-nucleo-y-partida-local.md`)
- **Date:** 2026-12-08

## Context

Las reglas del ajedrez las usan el tablero, los bots, el entrenador, los puzzles **y el servidor** (validación de
jugadas online). Tienen que compilar en android, jvm, ios y wasmJs, y ser rápidas (los bots Kotlin y el entrenador
generan millones de posiciones). Existen librerías KMP (chess4kt, kchesslib) pero son jóvenes y su API no debe
filtrarse por todo el código.

## Decision

- Un módulo `libs/chess` en Kotlin puro (sin Compose, sin Ktor, sin Metro salvo `@Inject` si hiciera falta), con
  **tipos de dominio propios**: `Square`, `Piece`, `Side`, `Move`, `Position`, `Game`, `GameResult`, FEN/SAN/PGN.
- Si el spike demuestra que una librería pasa *perft* en todos los targets y tiene licencia compatible, se usa
  **detrás de un adaptador interno** a `libs/chess`. Si no, generador propio con bitboards.
- `Position` es inmutable; `Game` mantiene el historial.

## Consequences

- Cambiar de librería (o escribir la nuestra) no toca features ni servidor.
- El servidor comparte exactamente las mismas reglas que la app: no hay divergencias de validación.
- Coste: mantener la capa de adaptación y la batería de tests *perft*.
- Prohibido: importar tipos de la librería externa fuera de `libs/chess`.
