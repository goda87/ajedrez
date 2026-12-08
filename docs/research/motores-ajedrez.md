# Investigación — Motores y recursos de ajedrez open source

> Fecha de la investigación: 2026-12-08. Versiones y licencias deben **re-verificarse** al integrar cada pieza
> (los enlaces a Maven Central / GitHub son la fuente de verdad).

## Resumen y recomendación

| Rango de nivel | Qué usamos | Por qué |
|---|---|---|
| **≈ 100–800** (principiante, el hijo al empezar) | **Bots propios en Kotlin** sobre el núcleo de reglas, con "personalidad" y probabilidad de error | Stockfish no baja de ~1300 Elo de forma creíble; un bot aleatorio es frustrante y no enseña |
| **≈ 800–1300** | **Stockfish con MultiPV + selección probabilística** (elige entre las N mejores jugadas con "temperatura") | Errores humanos creíbles, coste de cálculo mínimo |
| **≈ 1320–3190** | **Stockfish** con `UCI_LimitStrength` + `UCI_Elo` (o `Skill Level` 0–20) | Calibrado oficialmente |
| **Análisis del entrenador** | **Stockfish** a profundidad fija, MultiPV 2–3 | Evaluación fiable para clasificar jugadas |
| **Estilo humano (fase opcional)** | **Maia** (redes que predicen la jugada humana a un Elo dado) vía ONNX Runtime | Juega "como un niño de 1100", no como una máquina capada |

Una única interfaz `ChessEngine` en `libs/engine` oculta todas estas implementaciones (ver
`docs/adr/ADR-0006-engine-abstraction-and-gpl.md`).

## 1. Stockfish (motor principal)

- **Qué es:** el motor open source más fuerte; red neuronal NNUE. Licencia **GPL-3.0**.
- **Integración KMP:** [Stockfish-Multiplatform](https://klibs.io/project/Axl-Lvy/Stockfish-Multiplatform)
  (`fr.axl-lvy:stockfish-multiplatform`, Maven Central) empaqueta **Stockfish 18** compilado para **JVM, Android,
  iOS y wasmJs** con una API `suspend` (`getStockfish()`, `search()`).
  - Variante **`-lite`**: solo la red NNUE pequeña → descarga mucho menor. **Es la que queremos** (sobra fuerza).
  - En web necesita cabeceras **COOP/COEP** (SharedArrayBuffer): el hosting web debe permitir cabeceras
    personalizadas (Cloudflare Pages sí, GitHub Pages no).
  - Versión 0.1.x (joven): hacer un *spike* en la fase 2 antes de depender de ella. Alternativas si falla:
    binario nativo vía NDK en Android + `stockfish.wasm` (npm) en web + compilación propia en iOS.
- **Control de fuerza:**
  - `UCI_LimitStrength=true` + `UCI_Elo` en el rango **1320–3190** (calibrado a 120 s + 1 s contra CCRL 40/4).
  - `Skill Level` 0–20 (el 0 equivale a ~1320 en la escala anterior).
  - Por debajo de 1320 no existe calibración oficial → técnicas propias (abajo).
- **Implicación de licencia:** distribuir la app con Stockfish dentro obliga a que la app sea compatible con
  GPL-3 (publicar el código fuente). Ver ADR-0006.

### Técnica para niveles bajos con Stockfish ("MultiPV + temperatura")
1. Pedir a Stockfish las `N` mejores jugadas (MultiPV = 5–10) a poca profundidad (4–8).
2. Convertir cada evaluación a probabilidad de victoria (fórmula de Lichess:
   `win% = 50 + 50 · (2 / (1 + e^(−0.00368208·cp)) − 1)`).
3. Elegir con *softmax* sobre la pérdida de win% y una temperatura que depende del nivel; añadir con cierta
   probabilidad "despistes" típicos (no ver una captura, dejar una pieza colgada) **solo** si son jugadas legales
   plausibles.
4. Calibrar jugando bots entre sí y contra Stockfish `UCI_Elo=1320` (script en `tools/`, fase 2).

## 2. Bots propios en Kotlin (niveles principiante)

Construidos sobre el núcleo de reglas (`libs/chess`), sin dependencias nativas y con licencia nuestra:

| Bot | Algoritmo | Elo orientativo |
|---|---|---|
| "Peón despistado" | Aleatorio ponderado: prefiere capturas y jaques, ignora amenazas | ~100–250 |
| "Caballito glotón" | Greedy 1-ply por material; captura todo lo que puede | ~300–450 |
| "Alfil curioso" | Minimax 2-ply + tablas pieza-casilla, 15 % de probabilidad de jugada "humana" subóptima | ~500–700 |
| "Torre prudente" | Alfa-beta 3–4 ply + quiescencia simple | ~800–1000 |

Referencias de algoritmo (no código a copiar sin revisar licencia):
[Chess Programming Wiki](https://www.chessprogramming.org/) — minimax, alfa-beta, PeSTO (tablas pieza-casilla),
quiescence search.

## 3. Maia (estilo humano, fase opcional)

- **Maia-1:** pesos para **Lc0** entrenados con partidas de Lichess de jugadores de 1100–1900 (`maia-1100.pb.gz`…).
  Predicen la jugada que haría un humano de ese nivel. [CSSLab/maia-chess](https://github.com/CSSLab/maia-chess).
- **Maia-2:** modelo unificado condicionado por Elo, código y modelo **MIT**
  ([CSSLab/maia2](https://github.com/CSSLab/maia2)); no es compatible con Lc0, es PyTorch.
- **Maia-3:** sucesor, anunciado como libre y open source
  ([blog Lichess](https://lichess.org/@/ashtonanderson/blog/introducing-maia-3-free-and-open-source/vCPPRtX3)).
- **Integración posible:** convertir a **ONNX** (hay conversiones comunitarias, p. ej.
  [cstr/maia-chess-onnx-opset15](https://huggingface.co/cstr/maia-chess-onnx-opset15)) y ejecutar con ONNX Runtime
  (Android/iOS/JVM; ONNX Runtime Web en wasm). Hay que implementar la codificación tablero → tensor y
  tensor → jugada. **Coste de implementación alto**; solo si los bots de la fase 2 no convencen.
- ⚠️ Verificar licencia de los pesos `.pb.gz` de Maia-1 y de las conversiones ONNX antes de redistribuirlos.

## 4. Otros motores (referencia, no previstos)

| Motor | Licencia | Comentario |
|---|---|---|
| Leela Chess Zero (Lc0) | GPL-3 | Red neuronal; pesado para móvil salvo redes pequeñas. Base de Maia-1 |
| Fairy-Stockfish | GPL-3 | Variantes; innecesario |
| Phalanx, Crafty, GNU Chess | GPL / varias | Tienen modos de debilitación, pero no calibrados a Elo |
| Sunfish | GPL-3 | Motor mínimo en Python (~111 líneas); útil como lectura didáctica |

## 5. Librerías de reglas (generación de jugadas) para KMP

Necesitamos: jugadas legales, FEN, SAN, PGN, detección de mate/tablas, *perft* correcto.

| Librería | Targets | Licencia | Notas |
|---|---|---|---|
| [chess4kt](https://central.sonatype.com/artifact/io.github.lunalobos/chess4kt) | JVM, Android, iOS, wasm/JS | ⚠️ verificar | 1.0.0-beta (2026); la más alineada con KMP |
| [kchesslib](https://github.com/cvb941/kchesslib/) | KMP (fork de bhlangonijr/chesslib) | Apache-2.0 (heredada, ⚠️ verificar) | Perft incluido; última versión may-2025 |
| [chess-core-kmp](https://klibs.io/project/alluhemanth/chess-core-kmp) | KMP | ⚠️ verificar | Generador pseudo-legal; menos completo |
| chess.kt (krossovochkin) | KMP | AGPL-3 | Descartado por licencia y alcance |

**Decisión propuesta (ADR-0005):** nuestros propios tipos de dominio (`Position`, `Move`, `Square`…) en
`libs/chess`, con la librería elegida detrás de un adaptador. Spike en fase 1: pasar la batería de *perft*
estándar en `jvmTest`; si ninguna librería la pasa en todos los targets, escribir el generador nosotros
(bitboards, ~1.500 líneas, bien documentado en Chess Programming Wiki).

## 6. Datos abiertos

| Recurso | Uso | Licencia |
|---|---|---|
| [Base de puzzles de Lichess](https://database.lichess.org/) — ~6 M puzzles con rating y temas | Puzzles por nivel y tema | Dominio público / CC0 |
| [lichess-org/chess-openings](https://github.com/lichess-org/chess-openings) — ~3.500 aperturas con ECO | Nombrar la apertura en la revisión | CC0 (⚠️ confirmar en el repo) |
| Partidas de Lichess (database.lichess.org) | Libro de aperturas propio para bots (opcional) | CC0 |

Los puzzles se **pre-filtran** (p. ej. rating ≤ 1500, ~50 k puzzles) con un script en `tools/` y se empaquetan como
recurso comprimido; no se descarga la base completa en el dispositivo.

## Fuentes

- Stockfish UCI options: <https://github-wiki-see.page/m/official-stockfish/stockfish/wiki/UCI-Protocol-and-Stockfish-Commands>
- Mínimo de UCI_Elo = Skill Level 0: <https://github.zerozr99.workers.dev/official-stockfish/Stockfish/discussions/4434>
- Stockfish-Multiplatform: <https://klibs.io/project/Axl-Lvy/Stockfish-Multiplatform>,
  <https://central.sonatype.com/artifact/fr.axl-lvy/stockfish-multiplatform>
- Maia: <https://github.com/CSSLab/maia-chess>, <https://github.com/CSSLab/maia2>,
  <https://arxiv.org/abs/2409.20553>, <https://lichess.org/@/lichess/blog/introducing-maia-a-human-like-neural-network-chess-engine/X9PUixUA>
- Bots débiles en Lichess: <https://lichess.org/forum/general-chess-discussion/any-beginner-level-uci-chess-engine>
- Librerías KMP: <https://github.com/cvb941/kchesslib/>, <https://klibs.io/project/alluhemanth/chess-core-kmp>,
  <https://github.com/krossovochkin/chess.kt>
- Datos Lichess: <https://database.lichess.org/>, <https://github.com/lichess-org/chess-openings>,
  <https://huggingface.co/datasets/Lichess/chess-openings>
