---
date: 2026-12-08
title: Play against bots in the "Jugar" tab; repository writes are non-cancellable
---

# Play against bots in the "Jugar" tab; repository writes are non-cancellable

**What changed:** `LocalGame` gained an `Opponent` (`Human` | `Bot(botId, botSide)`), persisted as an optional
`bot` field (old saves decode as pass and play). The domain talks to bots through `BotPlayer`
(`EngineBotPlayer` in data, on top of `libs/engine`). `PlayViewModel` asks the bot to move whenever
`isBotTurn`, with `collectLatest`, so an undo or a new game cancels the pending request. New `NewGameRoute`
(gallery + side picker) replaces the "new game" confirmation: starting another game archives the current one.

**Why the write change:** a real run in the browser showed bot moves vanishing after a reload. Repositories update
their in-memory `StateFlow` first and then write to disk; the new value reaches `collectLatest`, which cancels the
coroutine that is still saving. The write now runs in `withContext(io + NonCancellable)` (play and settings).

**Constraints introduced:**
- A repository that updates an observable value and then persists it must persist in `NonCancellable`; the test
  `saveIsWrittenEvenIfTheCallerIsCancelledRightAfterTheUpdate` shows the pattern.
- `features/*/domain` never sees `libs/engine`: bots are `BotInfo(id, approxElo)` + `BotPlayer`.
- Against a bot: undo takes back the bot's reply too, resigning loses for the person whatever the side to move,
  there is no draw by agreement, and the board faces the person's side.
- The sampled bot does not blunder in the first 10 plies (`OPENING_PLIES`).
- UI tests compare texts through `getString(Res.string.…)`: the dev machine runs in Spanish, CI in English.
