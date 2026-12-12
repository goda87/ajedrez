---
date: 2026-12-12
title: Online screens — the active player's session plays, the server's answer is the board
---

# Online screens — the active player's session plays, the server's answer is the board

**What changed:** `features/online` (plan 5.4): the "Online" tab and the online game screen.

**Constraints introduced:**
- **The active player ("¿Quién juega?") is who plays online.** `ServerOnlinePlay` uses the session linked to the
  active local profile; switching player switches lists, games and event stream. An open game closes when the
  player changes or the session ends, and anything fetched for the previous player is dropped. A player without a linked session
  sees why and the screen asks the server nothing.
- **The tab is `requiresOnline`**: it disappears with "solo offline", like the account link.
- **The board shows the server's game, not a local one.** A move is sent as `{ply, uci}` and the board stays still
  until the answer; the answer (or a reload after a refusal) is what is drawn. The online game has its own
  ViewModel rather than the local play one: nothing is played locally first.
- **Live updates only reload.** `OnlineUpdate.Reload` / `GameChanged` make the screen fetch again; nothing is
  patched from an event's payload, so a lost event costs nothing (the stream starts with `ready`).
- **Live clocks run on screen from the server's numbers**: what passed on the server before it answered
  (`serverNow - clockStartedAt`) plus what passed here since (a monotonic `TimeSource`). They tick only while a
  clock is running, so nothing ticks on a turn-based or finished game.
- **Reactions are words, not emoji** (localized strings per id): emoji need fonts the web build does not ship.
- **Blocking and reporting are offered from the mates list and from a game**; a report from a game carries it.
  Each has its own feedback (a block tells nobody; a report reaches an adult) and neither hides the other.
- **The board never steps back**: an answer with fewer moves than the one shown (out of order) is ignored.
