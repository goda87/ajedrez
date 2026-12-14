# server — the Ajedrez backend

Ktor (JVM, CIO engine) on SQLite through SQLDelight ([ADR-0007](../docs/adr/ADR-0007-backend-ktor-sqlite.md)).
Safety rules: [`docs/SAFETY_PRIVACY.md`](../docs/SAFETY_PRIVACY.md). Plan: [`docs/plans/05-online.md`](../docs/plans/05-online.md).

## Run

```bash
./gradlew :server:test                      # tests: in-memory SQLite, Ktor testApplication
./gradlew :server:run                       # http://localhost:8080/health, database in server/data/

# The production image, behind Caddy with a local certificate (needs Docker):
docker compose -f server/docker-compose.yml up --build    # https://localhost/health
```

## Administration

The same binary, with arguments, works on the database instead of serving it (no web panel in the MVP):

```bash
./gradlew :server:run --args="club create 4ºB"                       # prints the club's id
./gradlew :server:run --args="invite create <clubId> --uses 30 --days 14"
./gradlew :server:run --args="invite list <clubId>"
./gradlew :server:run --args="invite revoke <inviteId>"
./gradlew :server:run --args="club list"
./gradlew :server:run --args="report list"                         # open reports, oldest first
./gradlew :server:run --args="report resolve <reportId>"
./gradlew :server:run --args="profile find <nickname>"              # who an email request is about
./gradlew :server:run --args="family erase <profileId|accountId>"  # erase their whole family
./gradlew :server:run --args="family list-childless"                # families left without children

docker exec ajedrez /app/bin/server invite create <clubId>           # in the container
```

An invitation code (`TORRE-7KQ2X`) is printed only when it is made: the database keeps its hash. Never commit or
paste a real one into this public repo.

## API (plans 5.2–5.3)

| Method | Path | Who |
|---|---|---|
| GET | `/health` | anyone |
| GET | `/v1/me` | signed in |
| POST | `/v1/invites/{code}/redeem` | anonymous (new family) or the family's adult; rate-limited |
| DELETE | `/v1/invites/{id}` | admin of its club |
| GET | `/v1/clubs` · `/v1/family` | signed in |
| GET | `/v1/clubs/{id}/members` | in the club (an adult: through a child) |
| POST · GET | `/v1/clubs/{id}/invites` | admin of the club |
| POST | `/v1/devices/link-code` | adult |
| POST | `/v1/devices/link` | anonymous, with the code; rate-limited |
| GET · DELETE | `/v1/devices` · `/v1/devices/{id}` | adult |
| DELETE | `/v1/me/session` | signed in (sign out) |
| POST · GET | `/v1/challenges` | child (only to a sibling or clubmate, not blocked) |
| POST · POST · DELETE | `/v1/challenges/{id}/accept` · `/decline` · `/v1/challenges/{id}` | the challenged child · the challenger |
| GET | `/v1/games?status=active\|finished` · `/v1/games/{id}` | the game's players |
| POST | `/v1/games/{id}/moves` (`{ply, uci}`, idempotent per ply) · `/resign` · `/draw-offer` · `/draw-decline` · `/reactions` | the game's players |
| POST · GET · DELETE | `/v1/blocks` · `/v1/blocks/{profileId}` | child |
| POST · DELETE | `/v1/family/children` · `/v1/family` (erases the whole family) | adult |
| PATCH | `/v1/profiles/{id}` (`{nickname?, avatarId?}`) | the child's adult; a club admin renames only |
| DELETE | `/v1/profiles/{id}` (erases the child and everything about them) | the child's adult |
| POST · DELETE | `/v1/clubs/{clubId}/members` · `/v1/clubs/{clubId}/members/{profileId}` | the child's adult (a club the family is in) · or the club's admin |
| POST | `/v1/reports` (`{profileId, reason, gameId?}`, closed reasons, 10 a day) | anyone, about a profile they can see |
| POST | `/v1/events/ticket` | signed in |
| WS | `/v1/events?ticket=…` | with a ticket (30 s, one use) |

Live games run a clock of 10 minutes plus 5 seconds a move (`whiteClockMs`, `blackClockMs` and `clockStartedAt`
in the game). A player away from the event stream for 2 minutes turns the game turn-based, with 3 days per move
(`game_mode_changed`).

Errors are `{"error": "<code>"}` (`ErrorCodes` in `libs/api-contract`'s `Errors.kt`); validation problems are 422.

Production (Oracle VM, Cloudflare Tunnel, Litestream → R2) lives in `server/deploy/`; the steps are in
`docs/runbooks/backend.md`.

## Two hosts, one core (ADR-0009)

The rules, the schema and the API are in [`core/`](core) (`:server:core`, JVM + JS). This module is the **Ktor
host**; [`workers/`](workers) is the **Cloudflare host** (Workers + one Durable Object, plan
[05b](../docs/plans/05b-backend-cloudflare.md), runbook `docs/runbooks/backend-cloudflare.md`). Same endpoints,
same codes, same tests:

```bash
./gradlew :server:core:check      # services and ApiRouter on the JVM and on Node; migration verification
./gradlew :server:check           # this suite through the Ktor routes, then through ApiRouter (routerTest)
./gradlew :server:workers:check   # the Durable Object host on a fake ctx (presence, alarm, backups)
cd workers && npm ci && npm run dev   # the Worker on http://localhost:8787 (workerd); prints its admin token
AJEDREZ_CONTRACT_URL=http://localhost:8787 AJEDREZ_CONTRACT_ADMIN_TOKEN=<that token> \
  ./gradlew :server:contractTest   # the app's client plays two games against it
```

A new or changed endpoint goes in both `ApiRouter` and the Ktor routes; `routerTest` fails if they drift.

## Configuration (environment)

| Variable | Default | |
|---|---|---|
| `PORT` | `8080` | |
| `AJEDREZ_DATABASE` | `data/ajedrez.db` (`/data/ajedrez.db` in the image) | The SQLite file; its folder is the volume Litestream backs up |
| `AJEDREZ_ALLOWED_ORIGINS` | none | Comma-separated origins of the web app (`https://ajedrez.example`), for CORS |
| `AJEDREZ_BEHIND_PROXY` | `false` | `true` only behind Caddy/cloudflared: then `X-Forwarded-For` is the client's address for rate limits |

## Layout

| File | |
|---|---|
| `Application.kt` | `module(dependencies)`: plugins and routes; `ServerDependencies` |
| `Auth.kt` | Bearer device tokens; `signedIn { }`, `withRole(…) { }`, `inClub(role, …) { }` |
| `DeviceTokens.kt` | Issue, check (180 days unused → expired) and revoke device sessions; only SHA-256 hashes are stored |
| `Invites.kt` / `DeviceLinks.kt` | Invitations (create, redeem with consent) and 6-digit device link codes |
| `Policies.kt` | Nickname filter (`core/blocked-nicknames.txt`), avatar catalogue, terms version, platforms |
| `AccountRoutes.kt` | Routes for invitations, clubs, family and devices |
| `AdminCli.kt` | `server club …` / `server invite …` / `server report …` |
| `Profiles.kt` / `ProfileRoutes.kt` | Managing the family's profiles (add, rename, avatar, clubs, erase) and reports |
| `Challenges.kt` / `Games.kt` | Challenges and blocks; games refereed with libs/chess, draws, resignation, time per move, reactions |
| `Events.kt` / `GameRoutes.kt` | In-memory event hub and WebSocket tickets; challenge, game, block and event routes |
| `Errors.kt` / `Logging.kt` | JSON error codes, no internals; one log line per request, no IPs, typed codes masked |
| `core/src/commonMain/sqldelight/migrations/N.sqm` | The schema, one migration per change (never edit a released one) |
| `core/src/commonMain/sqldelight/…/*.sq` | The queries |
