# ADR-0005 — Reglas de ajedrez en `libs/chess`, Kotlin puro, tipos propios

- **Status:** Accepted (2026-12-08, tras el spike 1.1)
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

### Resultado del spike (2026-12-08)

Perft de las 6 posiciones de referencia de la Chess Programming Wiki (1,6 M nodos en total) con ambas candidatas:

| Librería | Licencia | JVM | Android (host) | wasm (Node) | iOS | Perft |
|---|---|---|---|---|---|---|
| **kchesslib 1.0.5** | Apache-2.0 | 0,9 s | 1,0 s | 2,2 s | compila | ✅ |
| chess4kt 1.0.0-beta.13 | Apache-2.0 | 2,1 s | 2,6 s | 4,6 s | compila | ✅ |

**Elegida: kchesslib** (fork KMP del veterano `bhlangonijr/chesslib`; 2–3× más rápida; hacer/deshacer mutable,
útil para los bots). Se usa **solo** para generación de jugadas, jaque y FEN, dentro de `KChessAdapter`
(`internal`). SAN, PGN, resultados y validación de FEN son código propio. Si el proyecto upstream se abandona, la
licencia permite *vendorizar* el código.

## Consequences

- Cambiar de librería (o escribir la nuestra) no toca features ni servidor.
- El servidor comparte exactamente las mismas reglas que la app: no hay divergencias de validación.
- Coste: mantener la capa de adaptación y la batería de tests *perft*.
- Prohibido: importar tipos de la librería externa fuera de `libs/chess`.
