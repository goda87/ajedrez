# Coach: move classification rules

**Date:** 2026-12-09

`libs/coach` classifies a move from two engine evaluations: the position before (MultiPV 3) and the position after
(best line). Winning chances use Lichess's curve (`WinProbability`), and the loss is measured in percentage points.
Plan 3.1 sets the thresholds; running the classifier on real Stockfish games added the rules below.

## Decisions

- **Missed win** (`MISSED_WIN`) needs all of the following:
  - a decisive advantage before the move: a mate, or ≥ 300 cp;
  - a move that is not the best one;
  - a loss of more than a mistake's threshold (> 10 points), with the mover still not worse (≥ 50 %).
  A smaller drop (+3.5 → +2.5) leaves a clearly better game, so it stays an inaccuracy. A drop into a lost position
  is graded by the loss (blunder). With a 5-point threshold, the first real games flagged inaccuracies as "lost
  wins", which is too alarming for a child.
- **Brilliant** (`BRILLIANT`) needs all of the following:
  - the best move;
  - a sacrifice: the mover stays ≥ 2 pawns down at every ply of the engine's line, up to **4 plies**. With only 2
    plies, an exchange with an in-between capture (`e6 cxd4 exd7`) passed as a sacrifice;
  - not being worse afterwards (≥ 50 %). Otherwise it is desperation: a real game had a "brilliant" move at 0 %;
  - winning chances ≤ 90 % before the move, **unless** it is the only mate (the second line does not mate). A queen
    sacrifice for a back-rank mate is exactly what to celebrate, even though "mate in 2" already counts as 100 %.
- Analysis depth is fixed at **12** with **3 lines**: a verdict must not depend on the device's speed.
- Evaluations are cached by FEN in `PositionEvaluator`: one per app, 512 entries. A whole game costs N + 1 searches,
  because the position after a move is the one before the next.
- Mate and stalemate positions are scored without the engine: 0 % and 50 % for the side to move.

## Constraints

- The curve saturates at ±1000 cp. Hanging the queen from an equal position costs about 38 points, not 50: do not
  write tests that expect bigger losses.
- Stockfish with MultiPV is not deterministic from run to run. Tests against the real engine (`jvmTest`) must assert
  only clear-cut cases, such as allowing mate or hanging the queen.
