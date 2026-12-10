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
- [x] `fr.axl-lvy:stockfish-multiplatform-lite` en Android, Desktop e iOS (compila; enlazar necesita Mac → CI).
- [x] Medido: ver `PHASE_LOG/2026-12-08_engine-stockfish-and-kotlin-bots.md`.
- [x] Web: **no** hace falta COOP/COEP. Usamos el build *single-threaded lite* de npm en un Web Worker propio,
      servido por nuestra web (la librería lo descargaba de un CDN de terceros y necesitaba SharedArrayBuffer).
- [x] Probar en un móvil Android real (tiempo de arranque y memoria). *(Pixel 4, Android 13, compilación release:
      arranque en frío 0,24–0,31 s y ~65 MB en reposo; en debug, ~330 MB de PSS mientras Stockfish analiza. Antes, en emulador: arranque en frío
      0,6–0,9 s, ~33 MB en reposo y ~230 MB con Stockfish cargado (la red NNUE). La prueba encontró que el APK no
      llevaba los recursos de Compose y la app se cerraba al arrancar; corregido y vigilado en `run_pr_checks.sh`.
      Detalle en `PHASE_LOG/2026-12-09_android-compose-resources.md`. Queda probar un móvil de gama baja.)*

### 2.2 `libs/engine`
- [x] `ChessEngine`, `SearchLimits` (profundidad, nodos, tiempo), `EngineLine` (jugadas + `EngineScore`).
- [x] `StockfishChessEngine` (UCI: `UCI_LimitStrength`, `UCI_Elo`, `MultiPV`; cancelación con `stop`).
- [x] `WinProbability` (fórmula Lichess) — la reutiliza el entrenador.
- [x] Bots Kotlin: aleatorio ponderado, 1–2 plies con ruido y "despistes", quiescencia opcional (tablas
      simplificadas de Michniewski en lugar de PeSTO: suficiente para ≤ 850).
- [x] `SampledStockfishBot`: MultiPV + softmax con temperatura + "despistes" configurables.
- [x] `FakeChessEngine` / `FakeUciBackend` en `commonTest`.

### 2.3 Galería de bots (UI)
- [x] 11 personajes con nombre, frase y Elo orientativo (≈ 100 … 2350 y "a tope", medidos en la arena 2.4). Avatar provisional: círculo de
      color con la inicial, hasta decidir personajes e ilustraciones.
- [x] Elegir color (blancas/negras/al azar). Un toque en el bot empieza la partida.
- [x] Interruptor "entrenador activo" (fase 3). *(En Nueva partida, por jugador; ver plan 3.3.)*
- [x] El bot "piensa" un tiempo humano variable (no responde instantáneo).
- [x] Frases en momentos clave: saludo, pensando, jaque (dado y recibido), victoria, derrota, tablas. Cada
      personaje tiene su propia voz para su lema, el jaque que da, su victoria y su derrota.
- [x] "Otra vez" (revancha con el mismo bot y colores) al terminar.

### 2.4 Calibración
- [x] `tools/bot-arena`: módulo JVM que enfrenta bots entre sí y con Stockfish `UCI_Elo=1320` (N partidas, salida
      con resultados y Elo estimado por BayesElo/ordo simplificado). *(`match`, `ladder` en procesos paralelos y
      `rate`: Bradley–Terry anclado en Stockfish 1320 = 1320.)*
- [x] Ajustar parámetros hasta tener una escalera monótona de niveles. *(4 rondas, ~1450 partidas: cada nivel gana
      al anterior entre el 78 % y el 90 %, Robot el 100 %. Detalle en `PHASE_LOG/2026-12-09_bot-ladder-calibration.md`.)*

### 2.5 Licencia
- [x] Con el propietario: confirmar ADR-0006 (repo bajo GPL-3.0 si se distribuye con Stockfish). Añadir `LICENSE`
      y pantalla de créditos/licencias (Stockfish, piezas, puzzles). *(`features/credits`, en Ajustes. Los puzzles
      de Lichess se añaden a la lista en la fase 4, cuando se incluyan. El enlace al código es texto seleccionable
      hasta que exista la puerta parental.)*

### 2.6 Perfiles de jugador (locales, sin servidor)
Una familia puede tener **varios hijos** (y uno o dos adultos) compartiendo dispositivo. Cada uno tiene su progreso.
- [x] `features/profiles` (domain/data/presentation): `PlayerProfile(id, nickname, avatar, color, kind = CHILD |
      ADULT)`, guardado en `KeyValueStore`. Solo apodo + avatar de un catálogo cerrado (`SAFETY_PRIVACY.md`):
      una pieza del set del tablero sobre un círculo de color.
- [x] Primer arranque: crear al menos un perfil. Con más de uno, pantalla **"¿Quién juega?"** con avatares grandes
      en cada arranque; "Cambiar de jugador" en Ajustes › Jugadores y con el avatar de la barra superior de Jugar.
- [x] Datos **por perfil**: partida en curso, archivo y resultados contra cada bot (`profile.<id>.play.*`). En la
      galería, los bots vencidos llevan una estrella con las victorias y el más débil sin vencer es «Tu siguiente
      reto». *(Si se deshace el final y se vuelve a terminar, cuenta el último resultado de la partida.)* Los ajustes
      de ayuda del entrenador (fase 3) y el rating de puzzles y la racha (fase 4) se guardarán igual.
- [x] Partida local: elegir quién lleva blancas y quién negras entre los perfiles (padre vs hijo, hermano vs
      hermano); los apodos van a las etiquetas `White`/`Black` del PGN. *(Cualquiera de los dos lados, o ambos, puede ser
      "Invitado" sin perfil. La partida en curso vive en el perfil activo; al archivarse va al archivo de cada
      jugador con perfil. Contra un bot, el nombre del bot va a su lado.)*
- [x] **Gestión de perfiles** (pantalla en Ajustes): crear, renombrar, cambiar avatar, reordenar, borrar (con sus
      partidas y progreso). Borrar perfiles y datos queda detrás de `ParentalGate` cuando exista PIN (fase 5.0);
      hasta entonces, confirmación doble.
- [x] Migración: la partida y el archivo de la fase 1 pasan al primer perfil creado.
- [x] Tests: repositorio (crear/borrar/aislamiento de datos entre perfiles), migración, ViewModel de selección.

## Criterios de aceptación
- Dos hermanos en el mismo dispositivo ven cada uno su partida en curso y sus bots vencidos, sin mezclarse.
- Los 4 targets juegan contra al menos un bot Kotlin y uno Stockfish (iOS: compilado; ejecutado si hay Mac).
- La escalera de bots es monótona en la arena (cada nivel gana > 65 % al anterior).
- Salir de una partida a medio cálculo no deja búsquedas huérfanas (test con `FakeChessEngine`).
