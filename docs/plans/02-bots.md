# Fase 2 — Bots por niveles

**Objetivo:** el niño elige un personaje y juega contra un rival de su nivel, desde "acabo de aprender cómo se
mueven las piezas" hasta "le gano a papá".

Contexto técnico: `docs/research/motores-ajedrez.md`. Arquitectura: ADR-0006.

## Alcance

- `libs/engine`: interfaz `ChessEngine` + implementaciones.
- Galería de bots en `features/play` (pantalla "Elige rival").
- Herramienta de calibración en `tools/`.
- **Perfiles de jugador locales** (`features/profiles`): una familia puede tener varios hijos en el mismo
  dispositivo, cada uno con su progreso (2.6).

## Diseño

```kotlin
public interface ChessEngine {
    public suspend fun bestMove(position: Position, limits: SearchLimits): EngineMove
    public suspend fun analyse(position: Position, limits: SearchLimits, multiPv: Int = 1): List<PrincipalVariation>
}

public data class BotProfile(
    val id: BotId,
    val displayName: StringResource,
    val avatar: DrawableResource,
    val approxElo: Int,
    val strategy: BotStrategy,          // KotlinBot(...) | StockfishSampled(...) | StockfishElo(elo)
    val thinkTime: IntRange,            // ms de "pensar" visibles, para parecer humano
    val openingBook: OpeningBookId?,
)
```

- `ChessEngine` es una interfaz en `commonMain`; las implementaciones se **contribuyen con Metro**
  (`@ContributesBinding`) — no `expect/actual`.
- El motor Stockfish es un recurso caro: **uno por app** (`@SingleIn(AppScope::class)`), con cola de peticiones y
  cancelación cooperativa (cancelar la búsqueda al salir de la partida).
- Todo cálculo fuera del hilo principal (`@DefaultDispatcher`); en wasm, Stockfish corre en un Worker.

## Tareas

### 2.1 Spike Stockfish-Multiplatform (1 día)
- [ ] Añadir `fr.axl-lvy:stockfish-multiplatform-lite` y obtener `bestmove` en **Android, Desktop y Web**; compilar
      para iOS.
- [ ] Medir: tamaño añadido al APK/IPA/wasm, tiempo a profundidad 10, memoria.
- [ ] Web: servir con cabeceras COOP/COEP en el dev server (webpack config) y anotar lo necesario para Cloudflare
      Pages (`_headers`).
- [ ] Si falla en algún target: plan B (NDK en Android, `stockfish.wasm` en web) documentado en `PHASE_LOG`.

### 2.2 `libs/engine`
- [ ] `ChessEngine`, `SearchLimits` (profundidad, nodos, tiempo), `PrincipalVariation` (jugadas + `Score.Cp`/
      `Score.Mate`).
- [ ] `StockfishEngine` (adaptador UCI: `UCI_LimitStrength`, `UCI_Elo`, `Skill Level`, `MultiPV`).
- [ ] `WinProbability` (fórmula Lichess) — la reutiliza el entrenador.
- [ ] `KotlinBots`: aleatorio ponderado, greedy material, minimax 2-ply + PeSTO, alfa-beta 3–4 ply + quiescencia.
- [ ] `SampledStockfishBot`: MultiPV + softmax con temperatura + "despistes" configurables.
- [ ] `FakeChessEngine` en `testFixtures`/`commonTest` para tests de ViewModels.

### 2.3 Galería de bots (UI)
- [ ] 8–10 personajes con avatar, nombre, frase y Elo orientativo (≈ 150, 300, 450, 650, 850, 1100, 1350, 1600,
      2000, 2500+).
- [ ] Elegir color (blancas/negras/aleatorio) y si el entrenador está activo (fase 3).
- [ ] El bot "piensa" un tiempo humano variable (no responde instantáneo).
- [ ] Frases del personaje en momentos clave (inicio, jaque, victoria, derrota) — texto fijo, divertido.

### 2.4 Calibración
- [ ] `tools/bot-arena`: módulo JVM que enfrenta bots entre sí y con Stockfish `UCI_Elo=1320` (N partidas, salida
      con resultados y Elo estimado por BayesElo/ordo simplificado).
- [ ] Ajustar parámetros hasta tener una escalera monótona de niveles.

### 2.5 Licencia
- [ ] Con el propietario: confirmar ADR-0006 (repo bajo GPL-3.0 si se distribuye con Stockfish). Añadir `LICENSE`
      y pantalla de créditos/licencias (Stockfish, piezas, puzzles).

### 2.6 Perfiles de jugador (locales, sin servidor)
Una familia puede tener **varios hijos** (y uno o dos adultos) compartiendo dispositivo. Cada uno tiene su progreso.
- [ ] `features/profiles` (domain/data/presentation): `PlayerProfile(id, nickname, avatarId, kind = CHILD | ADULT,
      createdAt)`, guardado en `KeyValueStore`. Solo apodo + avatar de un catálogo cerrado (`SAFETY_PRIVACY.md`).
- [ ] Primer arranque: crear al menos un perfil. Con más de uno, pantalla **"¿Quién juega?"** con avatares grandes;
      cambiar de perfil desde la barra superior.
- [ ] Datos **por perfil**: partida en curso y archivo, resultados contra cada bot (bots vencidos, siguiente
      sugerido), ajustes de ayuda del entrenador (fase 3), rating de puzzles y racha (fase 4).
- [ ] Partida local: elegir quién lleva blancas y quién negras entre los perfiles (padre vs hijo, hermano vs
      hermano); los apodos van a las etiquetas `White`/`Black` del PGN.
- [ ] **Gestión de perfiles** (pantalla en Ajustes): crear, renombrar, cambiar avatar, reordenar, borrar (con sus
      partidas y progreso). Borrar perfiles y datos queda detrás de `ParentalGate` cuando exista PIN (fase 5.0);
      hasta entonces, confirmación doble.
- [ ] Migración: la partida y el archivo de la fase 1 pasan al primer perfil creado.
- [ ] Tests: repositorio (crear/borrar/aislamiento de datos entre perfiles), migración, ViewModel de selección.

## Criterios de aceptación
- Dos hermanos en el mismo dispositivo ven cada uno su partida en curso y sus bots vencidos, sin mezclarse.
- Los 4 targets juegan contra al menos un bot Kotlin y uno Stockfish (iOS: compilado; ejecutado si hay Mac).
- La escalera de bots es monótona en la arena (cada nivel gana > 65 % al anterior).
- Salir de una partida a medio cálculo no deja búsquedas huérfanas (test con `FakeChessEngine`).
