# In-game coach: review before the bot answers

**Date:** 2026-12-10

## Decisions

- The coach runs **only in games against a bot**, for the active profile. Coaching a two-player game for each
  player with a profile is left for later.
- Settings are stored per profile (`profile.<id>.play.coach`). Until a profile saves its own:
  - children get the coach on, with a warning after blunders only;
  - adults get it off, and with no warnings even if they turn it on (owner's decision);
  - threat arrows are off for everyone.
- `PlayViewModel` reviews the person's move **before** asking the bot to move (`CoachTurns.reviewBeforeBot`).
  - When the warning setting applies, it shows "¿Seguro?" and the bot waits. "Sigo así" lets the bot answer;
    "Deshacer" takes back only the person's move.
  - A failed review (engine error) is logged and the bot answers: the coach never blocks a game.
- Hints and warnings belong to one exact `Game`, compared **by identity**: an undo followed by another move is a
  new game, so its move is reviewed again. Praise stays until the next review.
- `play/presentation` depends on `libs/coach` directly. The coach library already *is* the pure logic, so a play
  domain wrapper would only copy its types. Settings still go through the play domain
  (`CoachSettingsRepository`).
- Motif texts are templates in the play feature's `strings.xml`. Piece names come in two sets, "tu X" and "el X
  rival", so Spanish never needs gendered pronouns.

## Constraints

- Every motif carries the piece types its text needs (`HangingPiece.attackerType`, `Pin.pinnedType`…). A new motif
  must do the same, and get a template in both languages.
- The play screen's portrait layout **scrolls**, with the board as a full-width square. Squeezing the coach panel,
  the move list and the buttons into the screen height made them draw over the board, as seen on the Android
  emulator.

> **Superseded by** `2026-12-10_two-player-coach.md` (the coach also runs in two-player games).
