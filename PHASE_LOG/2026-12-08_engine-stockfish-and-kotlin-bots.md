---
date: 2026-12-08
title: libs/engine — Stockfish 18 lite on every target, Kotlin bots for beginners
---

# libs/engine — Stockfish 18 lite on every target, Kotlin bots for beginners

**What changed:** New `libs/engine`: `ChessEngine` (`bestMove`, `analyse` with MultiPV), `WinProbability`
(Lichess curve), the bot ladder (`BotCatalog`, `BotStrategy`, `BotFactory`) and two Stockfish backends behind
`UciBackend`. New intermediate source set `nonWebMain` (android + jvm + iOS) in build-logic.

**Spike results (task 2.1):**

| Target | Backend | Notes |
|---|---|---|
| JVM (desktop) | `fr.axl-lvy:stockfish-multiplatform-lite` 0.2.0 (JNI) | start 0.4 s, depth 10 in ~50 ms; bundles linux-x64/mac/win natives + small NNUE (+3.9 MB jar) |
| Android | same artifact | arm64/armv7/x86_64 `.so`; debug APK (all ABIs) 65 MB — use ABI splits / AAB for release |
| iOS | same artifact | compiles; link/run needs macOS (CI job) |
| Web | npm `stockfish@18.0.5`, **single-threaded lite** build in our own Web Worker | depth 12 in ~0.3 s in headless Chrome, `crossOriginIsolated=false` |

**Why the web does not use the library's wasm backend:** it downloads the engine from `unpkg.com` (a third-party
CDN, against `docs/SAFETY_PRIVACY.md`) and uses the multi-threaded build, which needs SharedArrayBuffer and thus
COOP/COEP headers on every host. The single-threaded build needs neither, and a children's app does not need the
extra strength. The library's JS patches also do not apply to the single-threaded build.

**Constraints introduced:**
- Stockfish binaries are never committed: the JVM/Android/iOS ones come from Maven, the web ones are downloaded
  by `:apps:web-app:fetchStockfishWeb` from the npm registry and checked against the published sha512 integrity.
  Bumping the npm version means updating URL **and** integrity.
- The web engine is served at `stockfish/` next to `index.html`; `WorkerStockfishBackend.WORKER_URL` depends on it.
- One `StockfishChessEngine` per app (`@SingleIn(AppScope)`): the native engine is a process-wide singleton.
  Cancelling a caller sends `stop` and waits for `bestmove` before releasing the engine.
- `UCI_Elo` starts at 1320. Below it the ladder uses Kotlin bots (≤ 850) and sampled shallow Stockfish (≈ 1100).
- Bot ids in `BotCatalog` are persisted with games: never rename one.
- Kotlin bots search on the immutable `Position` (a few thousand nodes at most). Deeper Kotlin search would need a
  fast make/unmake API inside `libs/chess` first.
