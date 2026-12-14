---
date: 2026-12-13
title: A new PIN needs an adult challenge, profile deletion needs the PIN, tab state is keyed by route
---

# A new PIN needs an adult challenge, profile deletion needs the PIN, tab state is keyed by route

**What changed:** Fixes from the 2026-12-13 repository audit that introduce constraints:

- `ParentalGateController` asks an `AdultChallenge` (a multiplication) whenever a PIN is created without an old
  one to verify: on a new install and after "He olvidado el PIN". Changing a PIN after verifying the old one does
  not ask it.
- Deleting a local profile asks `ParentalGate.requestUnlock(UnlockReason.DELETE_PROFILE)` after one confirmation.
  The "two confirmations until the PIN exists" stop-gap is gone.
- `rememberNavigationState` and `decoratedEntries` wrap each tab's saved state in `key(route)`; the selected tab is
  not reset when the set of tabs changes.

**Why:** A child could tap "He olvidado el PIN" (which only makes the app stricter), create their own PIN and walk
through the gate to open external links: the App Store Kids category requires a gate a child cannot pass. A child
could also delete a sibling's profile and all their progress. And switching "Solo offline" inserted or removed the
Online tab in the middle of the tabs: Compose matched saved state by position, so tabs swapped back stacks (an
offline tab could show online screens) and the adult was thrown out of Ajustes.

**Constraints introduced:**
- Anything that creates the parental PIN goes through `ParentalGateController` so the challenge applies; never set
  `ParentalPin` directly from UI.
- Destructive actions on a child's local data go through `ParentalGate` with their own `UnlockReason`.
- Per-tab state in `libs/navigation` is keyed by the tab's route, never by its index. Tabs may appear or disappear
  at runtime (`requiresOnline`).

**Verified:** `ParentalGateTest`, `PinDialogUiTest`, `ProfilesViewModelTest`, `NavigationStateUiTest`.
