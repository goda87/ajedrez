# ADR-0001 — One thin shell per platform, one shared composition root

- **Status:** Accepted
- **Date:** 2026-11-19

## Context

Compose Multiplatform lets UI, ViewModels and navigation live in `commonMain`. What cannot be shared is the
process entry point (`Activity`, `UIViewController`, `main()`), the platform's HTTP engine and native SDKs.
AGP 9 also forbids applying `com.android.application` to a Kotlin Multiplatform module.

## Decision

- `apps/app` is a KMP library holding everything shared at the top: `App()`, the navigation host, the
  `AppEntryPoint` contract and app-wide bindings.
- Each platform has its own shell under `apps/` (`android-app`, `ios-app`, `desktop-app`, `web-app`) that does
  three things only: build the dependency graph, provide platform inputs through the graph factory, call
  `App(graph)`.
- Nothing outside `apps/` is a deliverable.

## Consequences

- Adding a platform = adding a shell; no feature code changes.
- A shell must stay small. Logic that creeps into a shell is duplicated four times — move it to `apps/app` or
  a library.
