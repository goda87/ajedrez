# Fase 3 — Entrenador ("Coach")

**Objetivo:** que el niño **aprenda mientras juega**, como con el Coach de chess.com: le avisa cuando va a regalar
una pieza, le da pistas cuando se atasca y, al acabar, le explica con palabras sencillas qué pasó.

## Alcance

- `libs/coach`: análisis y explicaciones (Kotlin puro + `ChessEngine`).
- Integración en la partida contra bots y en la partida local (opcional por jugador).
- `features/review`: revisión de partida terminada.

## Componentes

### 3.1 Clasificación de jugadas
Por cada jugada, analizar con Stockfish (MultiPV 2–3, profundidad fija ~12–14, cacheado por FEN) antes y después:

| Clasificación | Criterio (Δ = pérdida de probabilidad de victoria, en puntos %) |
|---|---|
| Mejor | Coincide con la mejor jugada |
| Excelente | Δ ≤ 2 |
| Buena | Δ ≤ 5 |
| Imprecisión | 5 < Δ ≤ 10 |
| Error | 10 < Δ ≤ 20 |
| Error grave | Δ > 20 |
| Oportunidad perdida | Había ganancia decisiva (mate o ≥ +3) y no se jugó |
| Brillante | Mejor jugada **y** sacrificio de material que el motor confirma (heurística: material baja ≥ 2 y eval ≥ antes) |

- Precisión por jugada (fórmula de Lichess): `acc = 103.1668 · e^(−0.04354·Δ) − 3.1669`, acotada a [0, 100].
- Umbrales en un único objeto configurable; probarlos con partidas reales del niño.
- [x] Hecho en `libs/coach` (`MoveClassifier`, `CoachThresholds`, `GameAnalyzer`). Ajustes tras probarlo con
      Stockfish real (`PHASE_LOG/2026-12-09_coach-move-classification.md`): *Oportunidad perdida* solo si cuesta al
      menos un error (Δ > 10) y el jugador no queda peor; *Brillante* exige no quedar peor tras el sacrificio, mirar
      4 medias jugadas para descartar cambios con jugada intermedia, y vale aunque ya se ganara si es el único mate.
      Partida de 40 jugadas: 4–16 s en escritorio (profundidad 12, MultiPV 3). Falta probar los umbrales con partidas
      reales del niño.

### 3.2 Detectores de motivos (explicaciones por reglas)
Funciones puras `(Position, Move, Analysis) -> List<Motif>`, cada una con tests:

- `HangingPiece` — pieza propia atacada y no defendida (o defendida por menos valor).
- `MissedCapture` — había una captura gratis.
- `MissedMateInOne` / `AllowedMateInOne`.
- `Fork`, `Pin`, `Skewer`, `DiscoveredAttack` (básicos).
- `BadTrade` — cambiar pieza de más valor por una de menos.
- Principios de apertura: desarrollar piezas menores, controlar el centro, enrocar pronto, no sacar la dama
  pronto, no mover la misma pieza dos veces sin motivo.
- [x] Hecho en `libs/coach` (`Motif`, `MotifDetector`, `Motifs.detect(MoveContext)`), sin motor: los mates en una
      se comprueban jugando cada jugada legal. Ataques en `libs/chess` (`Position.attacks/attackers/ray`). Una
      pieza solo "cuelga" si hay una captura **legal** (un atacante clavado no cuenta), y `MissedCapture` solo se
      señala si el motor quería esa captura (puede estar envenenada). Cada detector tiene ≥ 3 posiciones positivas y
      ≥ 2 negativas. Falta: las plantillas de texto, que irán con la UI del entrenador (3.3), porque `libs/coach`
      no puede depender de Compose.

`Motif` → texto con **plantillas** en `composeResources` (`values`, `values-en`, `values-ca`), con variables (pieza, casilla). Tono:
segunda persona, positivo, frases cortas. Ejemplo: *"¡Ojo! Tu alfil en c4 está solo y el peón negro puede
comérselo. ¿Puedes protegerlo o moverlo?"*

### 3.3 Durante la partida (modo entrenador activo)
- **Aviso preventivo**: si la jugada que el niño acaba de soltar es *Error grave*, el entrenador pregunta
  "¿Seguro?" con la explicación del motivo y ofrece **deshacer** (configurable: siempre / solo errores graves /
  nunca).
- **Pistas progresivas** (botón 💡): 1) qué pieza mover → 2) resalta zona/casilla → 3) flecha con la jugada.
- **Amenazas** (opcional): flecha roja a la pieza propia atacada sin defensa.
- **Personaje entrenador** con avatar y bocadillo de texto; nunca bloquea el tablero.
- [x] Hecho para las partidas **contra un bot** (`CoachTurns`, `CoachPanel`, plantillas en `strings.xml`).
  - Ajustes por jugador (`play.coach`):
    - Activado por defecto en perfiles de niño y desactivado en adultos; los adultos, además, sin avisos.
    - Aviso por defecto: solo errores graves. Amenazas: apagadas.
    - Interruptor en Nueva partida; el resto, en Ajustes › Entrenador.
  - La jugada del niño se revisa **antes** de que el bot responda; mientras hay un aviso, el bot espera.
  - Las buenas jugadas reciben elogio, con el motivo si lo hay (desarrollo, horquilla…).
  - Personaje provisional: «Profe Peón» (círculo con inicial), hasta tener ilustraciones.
  - Probado en el emulador con Stockfish: 2. Aa6?? dispara el aviso «El peón rival puede capturar tu alfil en a6».
- [x] También en la **partida a dos**: cada lado con perfil usa los ajustes de entrenador de ese perfil; los
  invitados juegan sin él. Un aviso bloquea el tablero hasta que quien movió deshace o sigue
  (`PHASE_LOG/2026-12-10_two-player-coach.md`). Probado en un Pixel 4.

### 3.4 Revisión de partida (`features/review`)
- Lista de jugadas con iconos de clasificación, gráfico de evaluación, precisión de cada jugador.
- "Momentos clave": las 3 jugadas con mayor Δ, con explicación y botón **"Reintentar este momento"** (convierte la
  posición en un mini-puzzle).
- Nombre de la apertura (dataset CC0 de Lichess).
- El análisis se ejecuta en segundo plano tras la partida con barra de progreso; resultados cacheados.
- [x] Hecho en `features/review` (`PHASE_LOG/2026-12-10_game-review.md`).
  - Se entra por «Revisar partida» al acabar una partida y por «Mis partidas» (icono de lista en la barra de Jugar).
  - Lista de jugadas con insignias, gráfico de quién va ganando (se puede tocar), precisión de cada jugador,
    nombre de la apertura y la explicación del entrenador para la jugada en el tablero, con flecha a la mejor.
  - Momentos clave: los 3 peores errores de las personas (nunca los del bot). «Reintentar este momento» vale si el
    motor da la jugada por excelente o mejor; si no, «Prueba otra vez» y «Ver la solución».
  - El análisis se calcula al abrir la revisión, con barra de progreso, mientras ya se pueden recorrer las jugadas,
    y se guarda por perfil (las 50 últimas). No se lanza solo al acabar la partida: competiría con el bot de la
    partida siguiente por el único Stockfish.
  - Aperturas: el dataset de Lichess (CC0) va en el APK (≈ 400 KB) y se lee la primera vez (≈ 1,2 s en escritorio).
    Los nombres están en inglés.
  - Medido en un Pixel 4: 40 jugadas (81 posiciones) analizadas en ≈ 13 s (criterio: < 30 s). Falta medir en web.

### 3.5 (Fase 7) Explicaciones con LLM
Solo si las plantillas se quedan cortas: el backend recibe **solo** FEN + jugada + motivos detectados (ningún dato
personal) y devuelve una explicación infantil. Desactivado por defecto, con límite de coste. Ver
`plans/07-opcionales.md`.

## Criterios de aceptación
- Tests de cada detector con posiciones FEN concretas (≥ 3 positivos y ≥ 2 negativos por detector).
- En una partida de prueba, un error grave real dispara el aviso con un motivo correcto.
- La revisión de una partida de 40 jugadas termina en < 30 s en un móvil medio (Android) y < 60 s en web.
