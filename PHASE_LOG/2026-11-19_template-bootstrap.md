---
date: 2026-11-19
title: Compose Multiplatform template bootstrapped
---

# Compose Multiplatform template bootstrapped

**What changed:** Initial skeleton: shells for Android, iOS, desktop (JVM) and web (wasmJs) under `apps/`;
shared composition root `apps/app`; libraries `di`, `coroutines`, `logging`, `network`, `navigation`,
`designsystem`; sample features `home` (remote list/detail) and `settings` (theme mode); convention plugins
`template.*` in `build-logic/`. Structure derived from a production multi-brand KMP app, with the
brand/flavour machinery removed.

**Why:** A reusable base where a new app starts by renaming (`scripts/rename_project.sh`) and adding features,
not by re-solving DI, navigation persistence and per-platform wiring.

**Constraints introduced:**
- Every shell's `@DependencyGraph` extends `AppEntryPoint`; `apps/app` depends on all modules with `api`
  (ADR-0002).
- Features contribute screens/tabs; nothing in `apps/` imports a feature route (ADR-0003).
- Routes are persisted with the polymorphic `NavKey` serializer on every platform; every contributor must list
  its routes in `routeSerializers` (ADR-0003).
- HTTP engine and other platform choices are provided by shells, never chosen in libraries (ADR-0004).
- Domain modules may use `@Inject` on use cases and nothing else from a framework.
