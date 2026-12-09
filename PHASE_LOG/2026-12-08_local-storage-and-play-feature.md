---
date: 2026-12-08
title: KeyValueStore provided by each shell; features/play replaces the template sample
---

# KeyValueStore provided by each shell; features/play replaces the template sample

**What changed:** New `libs/storage` (`KeyValueStore` + SharedPreferences / NSUserDefaults / `.properties` file /
`localStorage` implementations). Every shell passes its store to the graph factory (`@Provides store`). Settings
and the local game are persisted through it. `features/home` (template sample) removed; `features/play` is the
start tab. `Game.undo()` now removes a declared result (resignation, agreement, timeout) before removing moves.
Detekt's `LongParameterList` ignores `@Inject` constructors.

**Why:** Persistence on all four targets including wasm without a third-party library that has not been
published since 2024 (`multiplatform-settings` 1.3.0). Android needs a `Context`, which by ADR-0004 enters
through the shell.

**Constraints introduced:**
- Local persistence goes through `KeyValueStore`; values are small JSON strings (kilobytes). Anything bigger
  (puzzle packs, engine data) belongs in resources or a dedicated store, not here.
- Stored formats are versionless JSON with `ignoreUnknownKeys`; unreadable data is logged and replaced by
  defaults rather than crashing. Changing a stored format must stay backward compatible or migrate.
- Feature `domain` modules may depend on `libs/chess` (pure Kotlin).
- The shells' `HttpClientEngineFactory` input is unused until phase 5 (Metro warns `UnusedGraphInputs`); kept on
  purpose for the backend client.
