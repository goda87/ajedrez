# ADR-0009 — One backend core, two hosts: Ktor and Cloudflare Workers + Durable Objects

- **Status:** Accepted (the architecture). Which host serves the families is the owner's call: `docs/ROADMAP.md`.
- **Date:** 2026-12-13

## Context

ADR-0007 put the backend (Ktor + SQLite) on an Oracle Cloud Always Free VM and named Cloudflare Workers + Durable
Objects as the way out "if the cost must be 0 € and Oracle gives no capacity". On 2026-12-13 Oracle had no capacity
for either free shape (A1 or E2.1.Micro), and the other permanent free tier (Google's e2-micro) is US-only. The
owner asked for the Cloudflare host **without deleting the Ktor one**, to keep it for another hosting later.

The rules must stay in one place: the server referees games with libs/chess (ADR-0005), filters every list by the
circle in SQL (`docs/SAFETY_PRIVACY.md`), and the app has one client (libs/api-client) for whichever host answers.

## Decision

- **`:server:core`** (KMP: jvm + js) holds everything that is not hosting: the SQLDelight schema and migrations,
  the services (`Invites`, `Profiles`, `Challenges`, `Games`, …), `AdminCli`, and **`ApiRouter`**, the whole REST API
  as a synchronous function `ApiRequest → ApiResponse` (auth, roles, club checks, errors, CORS, rate limits).
- **`:server`** (Ktor, JVM) keeps its own routes over the core's services and its Docker deployment
  (`server/deploy/`). Its test suite also runs **through `ApiRouter`** (`:server:routerTest`), so both hosts answer
  to the same tests.
- **`:server:workers`** (Kotlin/JS) runs the core inside **one Durable Object** with SQLite storage, in the EU
  jurisdiction. `worker/index.js` is the thin glue the runtime requires (the stateless Worker forwards everything to
  the object). Events go over WebSockets with the **Hibernation API**. The live clocks, the closing of revoked
  sessions and a daily backup to R2 run on the object's **alarm**.
- **Kotlin/JS, not TypeScript or Kotlin/Wasm**: it reuses libs/chess (kchesslib publishes `js`), libs/api-contract and
  the services as they are. The bundle is about 290 KB gzipped, against the Free plan's limit of about 3 MB.

## Consequences

- One set of rules and one schema, two deployments. A change to the API is made once, in `ApiRouter` *and* in
  the Ktor routes. `routerTest` catches any drift between them.
- The core is synchronous and single-threaded-friendly. **Do not add `suspend` or real concurrency to the
  services**: the Durable Object relies on each request running to the end without awaiting.
- Durable Objects forbid `BEGIN`/`SAVEPOINT` and `PRAGMA user_version`:
  - Each request runs in `ctx.storage.transactionSync`. An unexpected error rolls it back; a refusal
    (`ApiProblem`) commits what came before it, as each service's own transaction does on Ktor.
  - Events are buffered until the request commits.
  - The schema version lives in the `ajedrez_schema` table.
  - Rows changed come from `changes()`, never `rowsWritten` (that one counts index rows too).
- Anything only one host has is that host's: the Ktor `EventHub`/`InMemoryPresence`, and the Durable Object's
  `SocketPresence` (sockets survive hibernation, departures are kept in SQLite).
- The daily backup is SQL text that `sqlite3` loads into a file the Ktor host opens unchanged (it sets
  `user_version`). That is the way back from Cloudflare.
- **Open privacy question:** the Durable Object's SQLite has a 30-day point-in-time recovery, longer than the 7-day
  backup limit of `SAFETY_PRIVACY.md`. Real families' data goes there only after the owner decides this, with an ADR
  if the rule changes.
- Moving off the single object (one per club or per game) would need its own ADR; at ≤ 30 users it is not needed.
