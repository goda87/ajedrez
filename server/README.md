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
| `Errors.kt` / `Logging.kt` | JSON error codes, no internals; one log line per request, no IPs, typed codes masked |
| `src/main/sqldelight/migrations/N.sqm` | The schema, one migration per change (never edit a released one) |
| `src/main/sqldelight/…/*.sq` | The queries |
