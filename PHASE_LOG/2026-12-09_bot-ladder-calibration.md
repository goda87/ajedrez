---
date: 2026-12-09
title: The bot ladder is calibrated in tools/bot-arena, on an Elo scale anchored at Stockfish UCI_Elo 1320
---

# The bot ladder is calibrated in tools/bot-arena, on an Elo scale anchored at Stockfish UCI_Elo 1320

**What changed:** `tools/bot-arena` (JVM-only, never shipped) plays the bots of `BotCatalog` against each other and
against `sf1320` — the shipped Stockfish lite build at `UCI_Elo` 1320, 500 ms per move — and fits an Elo per player
(Bradley–Terry by maximum likelihood, one virtual draw per pairing as prior, colour ignored), anchored at
`sf1320 = 1320`. Four tuning rounds (~1450 games) changed the strategies and `approxElo` of the catalog:

| Bot | Strategy | approxElo (measured) | Beats the previous level |
|---|---|---:|---:|
| ant | Kotlin(0) — weighted random | 100 | — |
| rabbit | Kotlin(1, noise 250, blunder 0.35) | 350 | 84 % |
| cat | Kotlin(1, quiescence, noise 200, blunder 0.30) | 650 | 84 % |
| owl | Kotlin(2, noise 90, blunder 0.12) | 1000 | 90 % |
| fox | Kotlin(2, quiescence, noise 80, blunder 0.11) | 1250 | 82 % |
| wolf | SampledStockfish(depth 6, 4 lines, T 120, blunder 0.06) | 1450 | 78 % |
| bear | StockfishElo(1800, 400 ms) | 1700 | 79 % |
| eagle | StockfishElo(2150, 500 ms) | 1900 | 80 % |
| lion | StockfishElo(2550, 600 ms) | 2150 | 80 % |
| dragon | StockfishElo(2800, 800 ms) | 2350 | 80 % |
| robot | Stockfish full strength, 1 s | 3000 | 100 % |

**Why:** the first run showed the hand-picked ladder was not monotone (bear lost 75 % to wolf) and had walls
(cat +560 over rabbit, fox +440 over owl). Children climb one bot at a time ("Tu siguiente reto"), so every step
must be beatable and every next bot must be noticeably stronger: steps of ~200–300 points (75–85 %).

**Constraints introduced:**
- `approxElo` is **arena Elo**, not FIDE or online rating: it only orders the ladder and sizes its steps. Do not
  present it to users as a real rating.
- `StockfishElo(elo)` is **not** the bot's Elo. At our short move times Stockfish's limiter is compressed (`UCI_Elo`
  2550 plays like ≈ 2150 here), so the parameter is tuned for the measured result.
- The quiescence search is the largest single strength jump in the Kotlin bots; noise and blunder chance are the
  fine knobs.
- Any change to a `BotStrategy`, to the Kotlin search or evaluation, or to the Stockfish build needs a new arena run
  (`bot-arena ladder`) and keeps every level above 65 % against the previous one (plan 02 acceptance criterion).
- The arena runs one native Stockfish per **process** (it is a process-wide singleton), hence `ladder` spawns one
  JVM per match.

**Verified:** `bot-arena rate` over the final matches: every adjacent pair ✅ (> 65 %), 20–60 games per pair.
