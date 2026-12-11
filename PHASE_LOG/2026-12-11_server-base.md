---
date: 2026-12-11
title: Server base — Ktor CIO, SQLDelight migrations, device tokens and club checks
---

# Server base — Ktor CIO, SQLDelight migrations, device tokens and club checks

**What changed:** plan 5.1 added the `:server` module.
- Ktor on CIO, with ContentNegotiation, StatusPages, CallLogging, CORS, RateLimit and WebSockets.
- SQLite in WAL mode through **SQLDelight**.
- Bearer device tokens.
- Route helpers for server roles and club membership.
- A Docker image, and a docker-compose with Caddy.
- CI builds the image and waits for its healthcheck.

**Why SQLDelight over Exposed:**
- Queries are plain SQL, so a reviewer checks the "filter by shared club in the query" rule by reading them.
- `verifyMigrations` checks each `.sqm` at build time.
- The schema is derived from the migrations, so there is no second description to drift.
- It could later run on the client too.
- Exposed's DSL hides the SQL that the safety rules are about.

**Why CIO:** pure Kotlin and light on the 1 GB-class VM. Nothing here needs Netty.

**Constraints introduced:**
- **Migrations:**
  - The schema changes only through a new `server/src/main/sqldelight/migrations/N.sqm`.
  - A migration that has run anywhere is never edited.
  - `.sq` files hold queries only, never `CREATE TABLE`.
- **Ids:** they are random UUIDs, never autoincrement, so counts are not guessable from ids.
- **Clubs outlive their creator:** `club.created_by` is nullable with `ON DELETE SET NULL`, so erasing that profile (plan 5.4) never blocks on its clubs.
- **Device tokens:**
  - Only `SHA-256(token)` is stored, and the token leaves the server once, when issued.
  - A session is valid only if it is not revoked, its profile is not deleted, and it was used in the last 180 days.
- **Who may see what:**
  - Club routes go inside `inClub(role, …)`.
  - A profile outside the club gets **404**, the same as for a club that does not exist. Only a member asking for an admin action gets 403.
  - The `OWNER` acts as admin of every existing club.
  - `withRole` and `inClub` fail closed. Used outside `signedIn` by mistake they answer 401, and nested they answer once.
- **Errors:**
  - Every error is a JSON `ApiError(code)`, with no message or stack trace.
  - Error logs carry the path only, never the query string.
- **CORS:** `AJEDREZ_ALLOWED_ORIGINS` is parsed at startup, and an entry a browser's `Origin` could never match stops the server.
- **Checks:** PR checks run `:server:check`, because SQLDelight's migration verification hangs off `check`, not `test`.
- **Logs:**
  - Logs carry status, method, path and time, never client addresses or headers.
  - `redactPath` masks `/invites/{code}` and `/link-codes/{code}`. A new route with a typed secret in its path must be added there.
- **Client addresses:**
  - `X-Forwarded-For` is trusted only with `AJEDREZ_BEHIND_PROXY=true`, so a client cannot invent its address to dodge the rate limits.
  - Even then, only its **last** entry is used: the one our own proxy appended. Earlier entries are whatever the client sent.
  - This assumes exactly one appending hop in front of the server. A deployment with two (Cloudflare edge → Caddy) must revisit it in 5.5, for example by reading `CF-Connecting-IP`.
- **Code entry:** routes where people type a code go inside `codeEntry { }`, the stricter rate limit.
- **Database calls:** they run in `Dispatchers.IO`. The JDBC driver blocks.
- **Kover:** the Android shell's merged coverage leaves `:server` out, because a root-level project is configured before Kover can hook it.

**Pending for later phases:**
- Browsers cannot set `Authorization` on a WebSocket, so 5.3 must authenticate `/v1/events` some other way, for example with a short-lived ticket from a REST call.
- Log retention is by size in docker-compose. The 14-day rule is for the host in 5.5.

**Verified:**
- `ServerBaseTest` and `DatabaseTest` (23 tests):
  - tokens, expiry and revocation, a deleted profile, hash-only storage;
  - owner-only routes;
  - an outsider cannot tell a club from no club;
  - member versus admin;
  - errors without internals;
  - both rate limits, and forwarded addresses with and without a proxy, including a spoofed first address;
  - checks used outside `signedIn`, and nested checks;
  - CORS for the web app's origin only, and a misspelled origin;
  - log masking;
  - WAL and foreign keys, and the schema's role check.
- `installDist` started locally: the health check, a 401, and masked log lines.
- The Docker image was not built locally (no Docker here). CI builds it and waits for Docker's own `HEALTHCHECK` status.
