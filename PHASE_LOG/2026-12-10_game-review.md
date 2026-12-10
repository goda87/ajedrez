# Game review: a feature of its own, reached from play through a navigation contract

**Date:** 2026-12-10

## Decisions

- **`features/review`** (domain, data, presentation) owns "Mis partidas" and the review screen (plan 3.4).
  - It reads the games through play's domain use cases: the finished game on the board, and the archive.
  - Its domain depends on `libs/coach`. Like `libs/chess`, `libs/coach` is pure Kotlin (no Compose, no Ktor), and
    `GameAnalysis` *is* what a review is: wrapping it in look-alike domain types would only copy them.
    `AGENTS.md`'s dependency table now allows `libs/coach` in a domain.
- **Play opens the review through `GameReviewLinks`** (`libs/navigation`), bound by the review feature: `games`
  and `review(gameKey)`. Play never imports a review route.
- A game is named by **`Game.contentKey`** (play domain): FNV-1a over the start FEN and the UCI moves.
  - Archived games have no ids, and the same moves are the same analysis, whatever the ending.
  - The key travels in `ReviewRoute(gameKey)`. The review looks for it on the board first, then in the archive.
- **Analyses are cached per profile** (`profile.<id>.review.analyses`, newest 50, like the archive) and deleted
  with the profile (`ReviewProfileData`).
- **The analysis starts when the review opens**, not when the game ends.
  - There is one Stockfish per app. A background analysis would make the bot of the next game wait behind it.
  - The screen shows a progress bar, and the moves can already be stepped through.
  - Leaving the screen cancels the analysis. Positions already evaluated stay in `PositionEvaluator`'s cache.
- **Key moments** are the 3 costliest slips (inaccuracy or worse) of the **human** sides: a side with a profile, or
  with no name (a guest). A bot has a name and never a profile, so its mistakes are never offered for a retry.
- **"Reintentar este momento"**: the board goes back to before the move. A try counts if `GameAnalyzer.classify`
  rates it excellent or better (`solvesMoment`). After a wrong try, the person can ask for the solution.
- **Opening names**: the Lichess `chess-openings` TSV (CC0, ≈ 400 KB) ships as a Compose resource of the review
  presentation. It is parsed once, off the main thread, into positions keyed by placement, side and castling.
  - The game's name is that of its deepest named position, so transpositions work.
  - Names are in English, as in the data set.
- **`libs/coachui`** holds the coach's Compose face and voice: avatar, motif sentences, piece names and
  classification labels and badges. Play and review share them. `libs/coach` stays free of Compose. Its `Res` is
  public so the features' tests can check sentences against it.

## Constraints

- A feature that opens another feature's screen goes through a contract in `libs/navigation` (`SettingsLink`,
  `TopBarAction`, `GameReviewLinks`), never through the other feature's route.
- `Game.contentKey` must stay stable: cached analyses are stored under it. Changing what it hashes orphans every
  cached review; they are then analysed again.
- A new motif needs its sentence in `libs/coachui` (both languages), not in a feature.
- The review's state is derived **synchronously** from its model on the main thread (`ReviewViewModel.update`).
  Stepping through moves must answer at once.
- In landscape, the review's board column is exactly as wide as the board. With `fillMaxWidth` arrows under it, it
  took the whole row and left the panel 0 px wide; a desktop UI test caught it.
- In portrait, a retry puts a compact coach card **above** the board and scrolls to it. On a Pixel 4, the card
  below the board was off-screen.

## Verified

- Unit and UI tests in every review module, plus play's entry points, `Game.contentKey` and the game-over coach
  message.
- `OpeningBookLoaderTest` reads the real data set: 3864 positions in ≈ 1.2 s on desktop.
- End to end on a **Pixel 4** (Android 13):
  - Against Hormi: 2.Ba6??, 3.Qf3?? and 4.Qxf7+?? came out as the key moments, with their explanations.
  - Retrying 2.Ba6: Ba6 again and Qh5 were "not the best", the solution arrow showed d2-d4, and Nf3 was "¡Eso es!".
  - A 40-move game (81 positions) was analysed in ≈ 13 s. The acceptance criterion is under 30 s on a mid-range
    Android phone; the web is not measured yet.
- Also fixed on the Pixel 4:
  - Play's button rows wrap: "Rendirse" was cut in two.
  - When the game is over, the coach invites to the review instead of offering hints.
