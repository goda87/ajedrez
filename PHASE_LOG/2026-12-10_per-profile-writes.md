---
date: 2026-12-10
title: Per-profile data changes through update, under the same lock as the switch of profile
---

# Per-profile data changes through update, under the same lock as the switch of profile

**What changed:** The repositories that hold the active profile's data (current game, lesson stars, puzzle
progress, practice days) no longer take a finished value with `save(x)`. They take a change, `update { x -> … }`,
applied under the same lock as the switch of profile. `ProfileScopedState` (`features/profiles/domain`) holds that
logic for the simple ones; `StoredLocalGameRepository` keeps its own lock because the archive also needs the owner.
`ProfileRepository.add` now checks the nickname and, for the first profile, adopts the data played before
profiles existed, all in one step and before the new profile is visible.

**Why:** A review of PRs #12–#18 found the same race in every per-profile repository. The caller read the old
profile's value, a switch happened, and the result was written under the new profile's key: one child's stars,
rating or game ended up with another child. A reload that started before a save could also undo the save. Separately,
creating the first profile made it active before its data was adopted, so the game in progress loaded empty and
was overwritten.

**Constraints introduced:**
- A new per-profile repository exposes `update(transform)`, not `save(value)`, and builds on `ProfileScopedState`
  (or the same lock discipline). Use cases compute the new value inside the transform, from the value they are
  given, never from a `StateFlow.value` read earlier.
- Work that must happen before a profile is seen (adopting unowned data) goes in `ProfileRepository.add`'s
  `beforeFirst`, not after `add` returns.
- Archived games record `botSide`; code that needs to tell the child from the bot uses it (or `Opponent` for the
  current game), not the names.
- Earned milestones are never recomputed from a value that can go down or be trimmed. Practice days are no longer
  trimmed (this overturns "the last 400" in `2026-12-10_medals.md`; the best streak was worked out from the trimmed
  list). The level medals use `PuzzleProgress.peakRating`.

**Verified:** `ProfileScopedStateTest`, `StoredLocalGameRepositoryTest`, `StoredProfileRepositoryTest`, and the
full `jvmTest` suite.
