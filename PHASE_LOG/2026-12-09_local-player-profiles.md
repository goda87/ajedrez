---
date: 2026-12-09
title: Local player profiles scope per-profile data by key prefix and gate the app
---

# Local player profiles scope per-profile data by key prefix and gate the app

**What changed:** `features/profiles` adds local player profiles (several children and adults per device). The
app shows nothing until someone is playing: a first-run form creates the first profile, and with several
profiles a "¿Quién juega?" screen opens on every start and after "Cambiar de jugador". `features/play` now keeps
the current game and the archive per profile.

**Why:** siblings share a tablet. Each needs their own game in progress and progress, without accounts or a
server.

## Constraints introduced

- **Per-profile data lives under `ProfileId?.scopedKey(key)`** (`profile.<id>.<key>`). The `null` profile is
  the unscoped key, i.e. data written before profiles existed. A feature that stores per-profile data:
  1. reads `ProfileRepository.activeProfileId` and switches when it changes. `StoredLocalGameRepository`
     collects it on the `@ApplicationScope` and captures the owner profile at the moment of the in-memory update,
     so a late save cannot land in the next profile;
  2. contributes a `ProfileDataOwner` (`@ContributesIntoSet`) that moves the unscoped keys to the first profile
     (`adoptUnownedData`) and removes a deleted profile's keys (`deleteDataOf`). It works on the
     `KeyValueStore` only: depending on the feature's repository would create a cycle with the profiles.
  `KeyValueStore` cannot list keys, so a feature that forgets step 2 leaks a deleted child's data.
- `features/*/data` may depend on `features/profiles/domain` for this (AGENTS.md dependency table).
- **`AppGate`** (`libs/navigation`): UI that must be satisfied before the app. `App()` nests every contributed
  gate around `AppNavHost`, the lowest `order` outermost. While a gate shows its own screen, the app leaves
  composition, so after switching player the navigation restarts on the first tab (intended: a sibling starts
  fresh on "Jugar").
- **`SettingsLink`** (`libs/navigation`): a feature adds an entry to Ajustes that opens its own route, without
  the settings feature importing that route. Credits/licenses (2.5) and the parental PIN should use it too.
- Profiles hold only a nickname (≤ 16 characters, unique, case-insensitive), a piece avatar, a colour and
  child/adult. No real names, ages or photos (`docs/SAFETY_PRIVACY.md`). The last profile cannot be deleted.
  Deleting takes two confirmations until `ParentalGate` exists (phase 5.0), then it moves behind the PIN.
- Enum values are persisted by name (`ProfileAvatar`, `ProfileColor`, `ProfileKind`): never rename an entry.
  Unknown names from a newer version fall back to the defaults.
