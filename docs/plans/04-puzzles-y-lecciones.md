# Fase 4 — Puzzles y lecciones

**Objetivo:** práctica corta y diaria adaptada al nivel del niño.

## Puzzles

- Fuente: base de puzzles de Lichess (dominio público / CC0): `PuzzleId, FEN, Moves, Rating, RatingDeviation,
  Popularity, NbPlays, Themes, GameUrl, OpeningTags`.
- `tools/puzzle-pack`: script JVM que filtra (rating ≤ 1600, popularidad alta, temas útiles para niños:
  `mateIn1`, `mateIn2`, `hangingPiece`, `fork`, `pin`, `short`…) y genera un paquete compacto (~30–50 k puzzles,
  JSON/CBOR comprimido) en `composeResources/files/`.
- El repo **no** guarda la base completa; el script documenta la versión y fecha de descarga.
- Rating de puzzles del niño con Glicko-2 simplificado, local.
- Modos: "Puzzle del día", "Por tema", "Racha" (sin tiempo).
- Reutiliza `libs/chessboard` (flechas/resaltados) y el entrenador (explicación de la solución).
- [x] Hecho (`features/puzzles`, `tools/puzzle-pack`, `PHASE_LOG/2026-12-10_puzzles.md`).
  - Paquete: 31.128 problemas de rating 400–1600, de la base del 2026-12-01, en TSV de 2,8 MB. Carga en 0,6 s
    en un Pixel 4 (build debug) y en 0,5 s en escritorio.
  - Modos: «Problema del día», «Entrenar» (a tu nivel), «Por tema» (13 temas) y «Racha» (cada vez más difícil,
    sin reloj; un fallo la acaba y no cuenta para el nivel).
  - Nivel con Glicko-2 sin volatilidad: empieza en 600. Un fallo, o ver la solución, cuenta como no resuelto.
    La primera pista (qué pieza mover) no penaliza.
  - Al terminar se muestran los temas y lo que hizo la jugada clave, con las frases del entrenador.

## Lecciones

- Contenido propio y declarativo (JSON/YAML en recursos): cada lección = lista de pasos
  `{texto, FEN, objetivo (mover pieza a X / dar mate / capturar), pistas}`.
- Lecciones iniciales: cómo se mueve cada pieza (minijuegos "come todos los peones con la torre"), jaque, jaque
  mate, mate de la escalera (dos torres), enroque, captura al paso, coronación, valor de las piezas.
- Progreso local con estrellas.
- [x] Hecho en `features/lessons` (`PHASE_LOG/2026-12-10_lessons.md`): **12 lecciones**, pestaña «Aprender».
  - La torre, el alfil, la dama, el caballo, el rey y el peón (con la coronación).
  - El valor de las piezas, el jaque y el jaque mate.
  - El mate de la escalera, el enroque y la captura al paso.
  - Las lecciones están en Kotlin (`LessonCatalog`) y sus textos en `strings.xml`, en los tres idiomas, en lugar de
    JSON: así comprueba los pasos el compilador y los textos se traducen como el resto.
  - En los minijuegos el rival no se mueve: «pasa» salvo si está en jaque. En el mate de la escalera, su rey se
    defiende.
  - Estrellas: 3 sin fallos, 2 con hasta dos fallos o reinicios, 1 con más; se guarda la mejor.
  - Un test resuelve cada paso de cada lección, la escalera incluida, contra el rey que se defiende.

## Motivación (sin patrones oscuros)
- Racha diaria con "días de descanso" incluidos, estrellas, medallas por hitos.
- Nada de notificaciones insistentes, ni compras, ni comparaciones públicas.
- [x] Hecho en `features/medals` (`PHASE_LOG/2026-12-10_medals.md`).
  - Racha de **días seguidos practicando** (un problema o una lección). Un día de descanso no la rompe; dos
    seguidos, sí.
  - **18 medallas por hitos**: lecciones (primera, mitad, todas, todas con tres estrellas), problemas resueltos
    (10, 50, 200 y 1000), racha de problemas (5, 10 y 20), nivel (800, 1000, 1200 y 1500) y días seguidos (3, 7
    y 30).
  - Solo cuenta el progreso propio, sin comparar con nadie. Se abren desde «Aprender» y «Problemas».

## Criterios de aceptación
- El paquete de puzzles pesa < 5 MB y carga en < 1 s.
- 10 lecciones jugables de principio a fin.
