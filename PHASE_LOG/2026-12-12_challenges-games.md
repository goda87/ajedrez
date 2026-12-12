---
date: 2026-12-12
title: Challenges and games — server-refereed moves, idempotent plies, in-memory events with tickets
---

# Challenges and games — server-refereed moves, idempotent plies, in-memory events with tickets

**What changed:** plan 5.3 added, on the server only (the app is plan 5.4):
- Migration `3.sqm`: `block`, `challenge`, `game`, `game_move`, `reaction`, and the `game_card` view.
- `Challenges` and `Blocks`; `Games`; `EventHub` and `EventTickets`; routes in `GameRoutes.kt`.

**Constraints introduced:**
- **Who plays whom is `mayPlay`, now with blocks.** Sending and accepting a challenge both ask it; a profile one may
  not play gets the same 404 as one that does not exist. Accepting re-checks it, so a block or leaving the club
  since the challenge was sent ends it. Only children play (`withRole(CHILD)`).
- **The server is the referee.** A move is `{ply, uci}`; the server rebuilds the game from the stored moves with
  libs/chess (`Game.fromUci`), checks turn and legality, stores the SAN and the new FEN, and ends the game when
  libs/chess says so. Illegal: 422 `illegal_move`. Wrong turn or ply, or game over: 409.
- **Moves are idempotent per ply.** The same move again at a ply already played, by the player who played it,
  returns the game as it is (a retry after a lost response). A different move there is 409 `ply_conflict`.
  `game_move`'s primary key `(game_id, ply)` backs this, and moves run in `writeTransaction`.
- **Games are visible only to their two players** (`gameOfPlayer` filters in SQL). Not even a player's sibling.
- **Time per move (turn-based) is settled lazily.** There is no timer: listing games, loading one or acting on one
  first ends any game whose side to move is past `turn_started_at + days_per_move`, with the deadline as its end
  time. The player check comes first, and only an overdue game takes a write; a plain read never takes the write
  lock. Live games have no clock yet.
- **Draw offers:** offering when the opponent has an offer standing agrees to it; the opponent's move declines it;
  the offerer's own move keeps it.
- **Challenges:** one pending between two children at a time (either direction), 10 pending from one child at most,
  pending for 7 days (expiry is a time comparison, nothing updates rows). A pending challenge is listed and counted
  only while the two still share a club or a family, so removing a member from a club (5.4) needs no clean-up.
- **Blocks are silent:** pending challenges between the two are cancelled without an event; reactions to a profile
  one may no longer play are accepted (204) and dropped.
- **Reactions:** a closed list (`Reactions.ALL`), one every 2 s and 30 a game per player.
- **Events are in memory and never replayed** (one server process, ADR-0007). An event is published only after its
  transaction commits. Each connection starts with `ready`; the app reloads the REST state then, so nothing lost
  while it was away matters. A slow connection drops its oldest events.
- **WebSocket auth by ticket:** browsers cannot send `Authorization` when opening a WebSocket, so the app trades its
  token for a ticket (`POST /v1/events/ticket`: 256 bits, 30 s, one use, kept hashed in memory) and opens
  `/v1/events?ticket=…`. Logs keep the path only, so the ticket never reaches them. The session is checked when the
  stream opens (a ticket does not outlive it) and every `ServerConfig.sessionCheck` (1 min) after, closing the
  stream when the device is revoked.
- **SQLDelight puts types generated from `.sqm` files in the `migrations` package** (`migrations.Game_card`,
  `migrations.Challenge`).

**Pending:**
- The live clock (10+5) and switching to turn-based when someone is disconnected over 2 minutes.
- Reconnection with backoff in the app (`libs/api-client`, 5.4).
- Reports (with their screen, 5.4).

**Verified:** `./gradlew :server:test`, 76 tests:
- challenges (circle, blocks, limits, expiry, who may answer);
- games (a mate, illegal moves, wrong turns and plies, retries, players only, resignation, draws, time per move,
  reactions);
- the event stream (challenges, moves, reactions, end of game, silent blocks, tickets, revocation);
- racing moves on a file database.
