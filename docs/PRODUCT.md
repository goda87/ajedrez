# Producto — Ajedrez

> Documento vivo. Describe **qué** construimos y **para quién**. El *cómo* está en `docs/plans/` y el *por qué* en
> `docs/adr/`.

## Visión

Una app de ajedrez **familiar y segura** para que un padre juegue con su hijo, el niño aprenda con un
**entrenador** al estilo del "Coach" de chess.com, y pueda jugar **en remoto con sus compañeros de clase y amigos
cercanos** dentro de un círculo cerrado, sin desconocidos, sin chat libre y sin publicidad.

## Usuarios

| Perfil | Necesidad | Notas |
|---|---|---|
| **Niño/a (6–12 años)** — usuario principal | Jugar, aprender, retar a amigos | Lectura aún en desarrollo: iconos grandes, textos cortos, voz amable |
| **Padre/madre** — administrador de familia (uno o varios hijos) | Jugar con sus hijos en el mismo dispositivo, gestionar sus perfiles, dar consentimiento, controlar con quién juega | Es quien canjea la invitación |
| **Administrador del club** (el autor de la app) | Crear el club de la clase, generar invitaciones, expulsar/bloquear | Un único admin al principio; más adelante quizá un profesor |
| **Compañeros de clase y amigos** | Jugar entre ellos | Solo entran con invitación (o email del colegio si el club lo permite) |

Escala esperada: **≤ 30 usuarios**, 1–3 clubs. Esto condiciona todo: priorizamos coste ≈ 0 y simplicidad sobre
escalabilidad.

## Funcionalidades

### 0. Perfiles de jugador
- Una familia puede tener **varios hijos** (y adultos) en el mismo dispositivo. Al abrir la app: **"¿Quién juega?"**.
- Cada perfil (apodo + avatar) tiene su partida en curso, su historial, sus bots vencidos, su nivel del entrenador
  y de puzzles.
- Gestión de perfiles en Ajustes: crear, renombrar, cambiar avatar y borrar (borrar, protegido por el PIN parental).
- Online, la cuenta familiar agrupa a los hijos; cada hijo puede estar en clubs distintos (hermanos en clases
  distintas). Detalle: `plans/02-bots.md` (2.6) y `plans/05-online.md`.

### 1. Jugar en el mismo dispositivo (offline)
- Tablero 2D grande, arrastrar o tocar-tocar, resaltado de movimientos legales, última jugada, jaque.
- Partida "pasa y juega" (padre vs hijo) con opción de **girar el tablero** automáticamente.
- Reloj opcional (desactivado por defecto: los niños se agobian).
- Deshacer jugada (configurable), coronación con selector, tablas por repetición / 50 movimientos / material insuficiente.
- Guardar y reanudar partidas; exportar PGN.

### 2. Jugar contra bots por niveles (offline)
- Galería de **personajes** con nivel aproximado de Elo (≈ 100 → 2500+), cada uno con nombre, avatar y estilo.
- Niveles muy bajos que **cometen errores humanos creíbles** (no movimientos aleatorios absurdos).
- Detalle técnico en `docs/research/motores-ajedrez.md` y `docs/plans/02-bots.md`.

### 3. Entrenador ("Coach")
- **Durante la partida:** pistas progresivas (qué pieza → a qué zona → jugada), aviso de "¡cuidado, tu pieza está
  colgando!", flechas de amenaza opcionales, deshacer guiado ("prueba otra vez, había algo mejor").
- **Revisión de partida:** clasificación de cada jugada (brillante, mejor, buena, imprecisión, error, error grave,
  oportunidad perdida), precisión (%), gráfico de evaluación y **explicaciones en lenguaje de niño**.
- **Explicaciones por reglas** (motivos tácticos detectados en Kotlin puro): pieza colgada, horquilla, clavada,
  mate en 1 perdido, captura gratis no vista, principios de apertura.
- Opcional en fase tardía: explicaciones generadas por LLM a través del backend (desactivado por defecto).

### 4. Aprender (puzzles y lecciones)
- Puzzles de la base de datos de Lichess (dominio público, ~6 M, con rating y temas) filtrados por nivel del niño.
- Mini-lecciones: cómo se mueve cada pieza, jaque mate básico, enroque, captura al paso.
- Racha diaria y estrellas (motivación sin manipulación: nada de cajas de botín ni compras).

### 5. Jugar en remoto con la clase (online, cerrado)
- **Clubs cerrados**: solo ves y puedes retar a quien comparte un club contigo.
- Entrada por **invitación** (código/QR con caducidad y nº de usos) y, opcionalmente, por **dominio de email del
  colegio** verificado con código de un solo uso.
- Partidas **por turnos** (tipo correspondencia: juegas cuando puedes) y **en vivo** cuando ambos están conectados.
- Sin chat libre: solo reacciones predefinidas ("¡Buena jugada!", "👍", "¡Revancha?").
- Bloquear/reportar, y el administrador puede expulsar.
- Detalle en `docs/SAFETY_PRIVACY.md` y `docs/plans/05-online.md`.

### 6. Control parental y modo "solo offline"
- **"Solo offline" activado por defecto**: la app funciona entera sin red (jugar, bots, entrenador, puzzles).
- Para activar el online, un adulto crea un **PIN o contraseña**; también protege la gestión de cuenta y club, los
  enlaces externos y el borrado de datos.
- Si se olvida el PIN, restablecerlo vuelve a "solo offline" y desvincula el dispositivo (nunca da más acceso).
- Detalle: `docs/adr/ADR-0008-offline-only-mode-and-parental-gate.md`.

## No-objetivos (explícitamente fuera)

- Matchmaking con desconocidos, rankings públicos, perfiles públicos.
- Chat de texto libre, voz o vídeo.
- Publicidad, compras dentro de la app, analítica de terceros.
- Variantes de ajedrez (Chess960, etc.) — quizá algún día, no ahora.
- Escalar más allá de unas decenas de usuarios.

## Plataformas

Android, **iOS (app nativa KMP, TestFlight/App Store)**, Desktop (JVM) y **Web (wasmJs)** desde la plantilla
`template_cmp`. La web es además la vía sin instalación para quien la prefiera: ver
`docs/plans/06-distribucion.md`.

## Idioma

La app sigue el idioma del dispositivo, **sin selector propio**: **español** por defecto (strings en `values`), y
también **inglés** (`values-en`) y **catalán** (`values-ca`). Cualquier otro idioma ve la app en español. Las jugadas
se escriben con las letras del idioma (español y catalán: R, D, T, A, C; inglés: K, Q, R, B, N); el PGN exportado
usa siempre las inglesas, como pide el estándar.
Código, identificadores y commits en inglés; documentación de producto en español.
