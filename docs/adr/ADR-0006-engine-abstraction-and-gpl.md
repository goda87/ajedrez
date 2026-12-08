# ADR-0006 — Motores detrás de `ChessEngine`; Stockfish (GPL-3) incluido en la app

- **Status:** Accepted (2026-12-08: el propietario acepta publicar el código)
- **Date:** 2026-12-08

## Context

Queremos bots desde ~100 hasta ~2500 Elo y un entrenador que evalúe jugadas. Stockfish es la mejor opción para
análisis y niveles medios/altos, y existe empaquetado KMP (Stockfish-Multiplatform, 4 targets). Stockfish es
**GPL-3.0**: distribuir binarios que lo incluyen obliga a ofrecer el código fuente de la obra completa bajo GPL-3.
Por debajo de ~1320 Elo Stockfish no está calibrado y hacen falta bots propios.

## Decision

- `libs/engine` define `ChessEngine` (interfaz en `commonMain`) y los perfiles de bot. Implementaciones:
  `StockfishEngine`, `SampledStockfishBot`, `KotlinBots` (y en el futuro Maia). Se contribuyen con Metro.
- Una sola instancia de Stockfish por app (`@SingleIn(AppScope::class)`), búsquedas cancelables.
- **Licencia del repositorio: GPL-3.0-or-later** desde el primer commit; el repositorio es **público**
  (<https://github.com/goda87/ajedrez>). Pantalla de créditos en la app con licencias de terceros y enlace al
  código fuente.

## Consequences

- Features y entrenador dependen de la interfaz, testeables con `FakeChessEngine`.
- El código es público: **nunca** se commitean secretos (claves, keystores, `.env`, tokens); van en
  `local.properties`, variables de entorno del servidor o secretos de GitHub Actions.
- Publicar en App Store con GPL es controvertido (los términos de Apple añaden restricciones de uso). Siendo
  nosotros los titulares del código propio, el riesgo está en Stockfish; ver `docs/plans/06-distribucion.md`.
- Alternativa si la GPL no es aceptable: quitar Stockfish y usar solo bots Kotlin + un motor con licencia
  permisiva para análisis (peor calidad del entrenador). Requeriría un ADR que lo sustituya.
