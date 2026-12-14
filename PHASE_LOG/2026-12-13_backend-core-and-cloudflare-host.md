---
date: 2026-12-13
title: Backend core shared by the Ktor host and a Cloudflare Durable Object host
---

# Backend core shared by the Ktor host and a Cloudflare Durable Object host

**What changed:** plan 05b (ADR-0009) split the backend in three modules.
- `:server:core` (jvm + js) is new. The schema (`server/core/src/commonMain/sqldelight/`), the services,
  `AdminCli` and `ApiRouter` moved there. `blocked-nicknames.txt` moved to `server/core/` and becomes a generated
  Kotlin constant.
- `:server` keeps the Ktor routes and the Docker image.
- `:server:workers` is new. It is the Durable Object host: Kotlin/JS plus `worker/index.js` and `wrangler.toml`.
- `libs/chess` and `libs/api-contract` gained a `js` target.
- PGN's tag regex now escapes `]`: Kotlin/JS compiles regexes with the `u` flag, which rejects a lone `]`.

**Why:** Oracle's free tier had no capacity, and the owner wants a 0 € host without losing the Ktor one. Two hosts
over one core keep the referee and the privacy filters in one place.

**Constraints introduced:**
- **Schema:**
  - It changes only through a new `server/core/src/commonMain/sqldelight/migrations/N.sqm`. This replaces the path
    in `2026-12-11_server-base.md`; its other rules stand.
  - No `PRAGMA` in a migration: Durable Objects refuse most of them.
- **Synchronous services:** no `suspend`, no threads, no awaiting inside a request. The Durable Object depends on it.
- **API changes go in both hosts:** each new or changed endpoint goes in `ApiRouter` *and* in the Ktor routes.
  `./gradlew :server:routerTest` (part of `:server:check`) runs the Ktor suite through `ApiRouter`. A test that
  needs a Ktor-only route is listed in its exclusions.
- **Platform facts:** randomness, SHA-256 and Unicode decomposition come from `Platform.kt`, which uses
  `expect`/`actual` (JVM, or Node/Workers via `node:crypto`). Never `java.*` in `commonMain`.
- **Durable Object specifics** (see ADR-0009):
  - Each request runs in `transactionSync`.
  - Events are buffered until commit.
  - Rows changed come from `changes()`.
  - The host's own tables are prefixed `ajedrez_` and are left out of backups.
- **Tests:**
  - JS tests use Node's `node:sqlite` (Node ≥ 22) behind the same `SyncSqlDriver` the Durable Object uses.
  - Mocha's timeout is 30 s for the JS modules.
- **Contract:** `./gradlew :server:contractTest` with `AJEDREZ_CONTRACT_URL` plays the end-to-end scenario with the
  app's client against any running server. CI runs it against `wrangler dev`.
