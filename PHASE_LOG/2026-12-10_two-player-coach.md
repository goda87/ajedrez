# The coach in two-player games: each profile with its own settings

**Date:** 2026-12-10

Overturns "the coach runs only in games against a bot" from `2026-12-10_in-game-coach.md`.

## Decisions

- `ResolveCoachedSidesUseCase` gives the coached sides of a game, each with its settings. Sides whose coach is off
  are left out.
  - Against a bot: the person's side, with the active player's settings, as before.
  - In a two-player game: each side played by a profile, with **that profile's** settings
    (`CoachSettingsRepository.settingsOf`). Guests play without a coach.
- `CoachTurns` reviews the last move of any coached side, so for two players it acts **before the other player
  moves**. On a warning ("¿Seguro?"), nobody can move until the mover takes the move back (one move) or keeps it.
  Hints and threat arrows are for a coached side to move.
- The sentences stay in the second person: the coach speaks to whoever just moved.

## Constraints

- `PlayViewModel` waits until the coached sides are resolved for the current players before it acts on a move:
  it reviews nothing and lets no bot move until then. Without that wait, the bot could answer before the coach had
  looked at the move, as a test showed.
- `CoachSettingsRepository` implementations must read any profile's settings, not only the active one's.
