---
date: 2026-12-08
title: libs/chess created on top of kchesslib, behind an internal adapter
---

# libs/chess created on top of kchesslib, behind an internal adapter

**What changed:** New `libs/chess` with our own types (`Square`, `Piece`, `Move`, `Position`, `Game`,
`GameResult`), SAN and PGN. Move generation, check detection and FEN normalisation come from kchesslib 1.0.5
(Apache-2.0) inside `KChessAdapter`. ADR-0005 accepted with the spike numbers.

**Why:** Both candidate libraries passed perft on JVM, Android and wasm; kchesslib was 2–3× faster.

**Constraints introduced:**
- `com.github.bhlangonijr.*` may only be imported in `libs/chess/.../KChessAdapter.kt`.
- `Position` is immutable and builds a fresh kchesslib `Board` per call — fine for UI and simple bots. A future
  fast search API for engines must be added inside `libs/chess`, not by exposing kchesslib.
- Draws by threefold repetition and the fifty-move rule are **automatic** (no claim), on purpose for children.
- `libs/chess` declares `wasmJs { nodejs() }` besides `browser()` so `wasmJsNodeTest` runs without a browser.
- Detekt/ktlint naming conflict for top-level constants: put constants in an `object` (`Geometry`).
