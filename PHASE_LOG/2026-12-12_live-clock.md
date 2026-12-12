---
date: 2026-12-12
title: Live clock — stored clocks, a one-second sweep and in-memory presence
---

# Live clock — stored clocks, a one-second sweep and in-memory presence

**What changed:** the last server task of plan 5.3. Live games run a clock of 10 minutes plus 5 seconds a move, and
go on turn-based when a player is away for more than 2 minutes. Migration `4.sqm` adds `game.white_clock_ms` and
`game.black_clock_ms`; `Presence` (in `Events.kt`) tracks who has the event stream open; `Games.sweepLive` runs every
`ServerConfig.liveClockTick`.

**Constraints introduced:**
- **A clock is stored as the time left when the turn started.** The side to move's time runs from
  `turn_started_at`; a move stores the mover's time left plus the increment. Nothing ticks in the database. The app
  draws the running clock from `clockStartedAt` and corrects its own drift with `serverNow`.
- **Unlike per-move deadlines, a live clock does not wait for someone to look.** A sweep every second ends the game
  of a side whose clock ran out, or turns a game turn-based, and publishes the event. Requests settle the same way
  before they read or act, so a move that arrives after the flag fell loses instead of being played.
- **Presence is the event stream, in memory.** A player counts as away while none of their devices has
  `/v1/events` open. After a restart everyone counts as away since the start; apps reconnect well within the grace.
  Being away also covers the side not to move: the plan says "si alguien se desconecta".
- **Falling back to turn-based gives 3 days per move** (`Games.FALLBACK_DAYS_PER_MOVE`, clocks NULL): a child
  whose connection dropped does not lose for it, and whoever is losing cannot escape the clock by closing the app
  and leaving the game hanging (owner's decision).
- **Everything due is applied in order, in the same transaction** (`settleIn`): a game seen late may have gone
  turn-based and then run out of its days since. A move that finds something due applies it and is tried again
  against the game as it is now: a fallen flag answers 409 `game_over`, as when the check before the transaction
  catches it.
- **The side that loses on time shows 0:00**: its stored clock is zeroed, since a finished game's clocks no longer
  run.
- **Flag and absence: whichever came first counts.** The side to move whose clock runs out before their 2 minutes
  of absence are up loses on time.
- **Tests turn the sweep off** (`TestServer` sets `liveClockTick = null`) and call `games.sweepLive()` on their own
  clock: a background thread over the shared in-memory database would make them flaky.
