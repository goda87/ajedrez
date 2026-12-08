# ADR-0003 — Navigation 3 with feature-contributed subgraphs

- **Status:** Accepted
- **Date:** 2026-11-19

## Context

The app root must not import feature screens (it would couple every feature to `apps/app` and make
features hard to add or remove). The back stack must survive process death on every platform, and
Kotlin/Native and wasm have no reflection to restore route classes by name.

## Decision

- Navigation 3 (`navigation3-runtime` + JetBrains `navigation3-ui`), one back stack per top-level tab
  (`NavigationState`), mutated only through `Navigator`.
- Features contribute screens with a `SubgraphContributor` (`@ContributesIntoSet`) and tabs with a
  `TopLevelDestination` (`@IntoSet`).
- Routes are persisted with `PolymorphicSerializer(NavKey::class)` on **all** platforms; each contributor
  registers its routes in `routeSerializers` (abstract, no default).

## Consequences

- `apps/app` never changes when a feature is added.
- A route missing from `routeSerializers` crashes on first push on every platform — loud, early, uniform.
- Route arguments must be `@Serializable`.
