# ADR-0004 — Platform decisions belong to the composition root

- **Status:** Accepted
- **Date:** 2026-11-19

## Context

Libraries tend to reach for `expect`/`actual` whenever something differs per platform. That hard-codes the
choice inside the library, makes it untestable with fakes and multiplies platform source sets.

## Decision

A library or feature receives platform choices as injected interfaces or values; the shell provides them
through its graph factory or a contributed binding. Examples: the Ktor `HttpClientEngineFactory`
(OkHttp / Darwin / CIO / Js), `@DebugBuild`, Android `Application`.

`expect`/`actual` is reserved for tiny, stateless platform facts (e.g. `ioDispatcher`).

## Consequences

- `libs/network` is 100% `commonMain` and is tested with `MockEngine`.
- Native SDKs that only exist in Swift are wrapped behind a Kotlin interface implemented on the Swift side and
  passed into `MainViewController(...)`.
