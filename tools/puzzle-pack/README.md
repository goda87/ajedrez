# puzzle-pack

Builds `features/puzzles/presentation/src/commonMain/composeResources/files/puzzles.tsv`, the puzzles the app
bundles, from the [Lichess puzzle database](https://database.lichess.org/#puzzles) (CC0).

The database itself (~300 MB compressed) is **never committed**: download it, run the tool, and commit the pack.

```bash
curl -LO https://database.lichess.org/lichess_db_puzzle.csv.zst
./gradlew :tools:puzzle-pack:run --args="$PWD/lichess_db_puzzle.csv.zst \
  $PWD/features/puzzles/presentation/src/commonMain/composeResources/files/puzzles.tsv \
  lichess_db_puzzle.csv.zst-of-YYYY-MM-DD"
```

The third argument goes into the pack's header, so the pack says which download it came from. A `.zst` input
needs the `zstd` command.

## What it keeps

Rules in `Selection.kt` (`PackRules`, `Themes.KIDS`):

- **Rating** 400–1600.
- **Reliable and liked**: rating deviation ≤ 90, popularity ≥ 85, at least 300 plays.
- **Short**: the opponent's setup move plus at most three moves for the child.
- **At least one child-friendly theme**: mate in 1 or 2, hanging piece, fork, pin, skewer, discovered attack,
  back-rank mate, promotion, trapped piece, removing the defender, double check, smothered mate. Only these themes
  are written.
- The **2500 most popular** of each 100-point rating band, each checked move by move with `libs/chess`.

The current pack, from the database of 2026-12-01, has 31,128 puzzles and is 2.8 MB. It loads in about 0.5 s on
desktop.
