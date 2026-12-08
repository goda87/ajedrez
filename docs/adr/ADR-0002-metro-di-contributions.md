# ADR-0002 — Metro for DI, contributions over hand-written modules

- **Status:** Accepted
- **Date:** 2026-11-19

## Context

DI must work on every Kotlin target (no reflection on Native/wasm) and catch missing bindings at compile time.

## Decision

- [Metro](https://zacsweers.github.io/metro/) on every module that needs DI (`template.metro`).
- Bindings are contributed (`@ContributesBinding`, `@ContributesIntoSet`, `@ContributesIntoMap`,
  `@ContributesTo` binding containers). There is no central list of modules.
- Each shell declares its own `@DependencyGraph(AppScope::class)`, extending `AppEntryPoint`. Metro merges
  contributions where the graph is declared, so the graph cannot be shared as a compiled artifact.
- `apps/app` depends on every feature and library with `api`, which puts every contribution on each shell's
  compile classpath.

## Consequences

- A missing binding is a compile error in the shell (`[Metro/MissingBinding]`), not a runtime crash.
- `implementation` in `apps/app` silently drops a module's contributions — always `api`.
- Every binding must be constructible on every target the shells build.
