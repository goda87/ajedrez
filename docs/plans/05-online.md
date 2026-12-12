# Fase 5 — Backend y juego online cerrado

**Objetivo:** el niño reta a un compañero de clase o amigo cercano y juegan desde casa, cada uno en su
dispositivo, sin que nadie de fuera pueda verlos ni contactarlos.

Requisitos de seguridad: `docs/SAFETY_PRIVACY.md` (obligatorio leerlo antes de tocar esta fase).
Hosting: `docs/research/hosting-backend.md`. Decisión: ADR-0007 (propuesta).

## Arquitectura

```
┌────────── Apps KMP (Android · iOS · Desktop · Web) ──────────┐
│ features/account   features/online   libs/api-client (Ktor)  │
└──────────────┬────────────────────────────────┬──────────────┘
               │ HTTPS (REST/JSON)              │ WSS (partida en vivo / eventos)
┌──────────────▼────────────────────────────────▼──────────────┐
│ :server  — Ktor (JVM) en Docker                              │
│   auth (tokens de dispositivo) · clubs · invitaciones        │
│   retos · partidas (valida con libs/chess) · eventos         │
│   SQLite (WAL) ──Litestream──▶ Cloudflare R2 (backup)        │
└──────────────────────────────────────────────────────────────┘
       libs/api-contract (KMP, incluye jvm): DTOs + rutas compartidas
```

- **`libs/api-contract`**: DTOs `@Serializable`, rutas tipadas y mensajes WebSocket, compartidos por cliente y
  servidor → un cambio de contrato rompe la compilación en ambos lados.
- **`libs/api-client`**: cliente Ktor sobre `libs/network` (motor por plataforma, ya resuelto en la plantilla);
  WebSockets de Ktor funcionan en los 4 targets.
- **`:server`**: módulo JVM en este mismo build (plugin `kotlin("jvm")` + Ktor server), dependiendo de
  `libs/chess` y `libs/api-contract` (target jvm). Persistencia con **SQLite** vía Exposed o SQLDelight (decidir en
  5.1; SQLDelight permitiría reutilizar en cliente).

## Modelo de datos (borrador)

```
account(id, email_hash?, created_at)                       -- adulto
profile(id, account_id, nickname, avatar_id, role, created_at, deleted_at?)   -- N hijos por cuenta
device_session(id, profile_id, token_hash, platform, created_at, last_seen_at, revoked_at?)
club(id, name, allowed_email_domains?, created_by)
club_member(club_id, profile_id, role, joined_at)          -- role: CLUB_ADMIN | MEMBER
invite(code_hash, club_id, created_by, expires_at, max_uses, uses, revoked_at?)
block(blocker_profile_id, blocked_profile_id, created_at)
report(id, reporter_profile_id, target_profile_id, game_id?, reason_code, created_at, resolved_at?)
challenge(id, from_profile_id, to_profile_id, club_id, mode, color, time_control?, status, created_at)
game(id, white_profile_id, black_profile_id, mode, time_control?, status, result?, pgn, fen, updated_at)
game_move(game_id, ply, uci, san, fen_after, played_at)
reaction(game_id, profile_id, reaction_id, created_at)
```

## API (borrador)

| Método | Ruta | Quién |
|---|---|---|
| POST | `/v1/invites/{code}/redeem` (crea cuenta familiar + perfil + sesión) | anónimo, con rate limit |
| POST | `/v1/devices/link-code` → código 6 dígitos · `POST /v1/devices/link` | padre · nuevo dispositivo |
| GET | `/v1/me`, `/v1/clubs`, `/v1/clubs/{id}/members` | miembro |
| POST | `/v1/clubs/{id}/invites` · `DELETE /v1/invites/{id}` | admin de club |
| POST | `/v1/challenges` · `POST /v1/challenges/{id}/accept|decline` | miembro (club compartido, no bloqueado) |
| GET | `/v1/games?status=active` · `/v1/games/{id}` | jugador de la partida |
| POST | `/v1/games/{id}/moves` (`{ply, uci}`) — idempotente por `ply` | jugador con turno |
| POST | `/v1/games/{id}/resign` · `/draw-offer` · `/reactions` | jugador |
| WS | `/v1/events` — retos recibidos, jugadas del rival, reacciones | sesión válida |
| POST | `/v1/blocks` · `/v1/reports` | miembro |

Toda respuesta que lista perfiles se filtra por **clubs compartidos** en la consulta SQL (no en memoria).

## Modos de juego

- **Por turnos** (por defecto): sin reloj o con "1 día por jugada". La app muestra "Te toca" en la lista de
  partidas. Encaja con niños que juegan a ratos.
- **En vivo**: ambos conectados al WebSocket; reloj opcional (10+5 por defecto). Si alguien se desconecta > 2 min,
  la partida pasa a modo por turnos en lugar de perderse.
- Sincronización: el cliente envía `{ply, uci}`; el servidor valida con `libs/chess`, persiste y emite el evento. El
  cliente reconcilia por `ply` (reintentos idempotentes, reconexión con "dame las jugadas desde el ply N").

## Tareas

### 5.0 Control parental y "solo offline" (ADR-0008) — **antes de cualquier código online** ✅
- [x] `libs/parental`: `ParentalPin` (hash PBKDF2 + sal, bloqueo progresivo), `ParentalGate`
      (`suspend fun requestUnlock(reason): Boolean`), `OnlineAccessGate` (`StateFlow<Boolean>`, por defecto `false`).
- [x] Persistencia local del ajuste y del hash (misma solución que `settings`, fase 1).
- [x] Diálogo de PIN (vive en `libs/parental`, dibujado por toda la app como `AppGate`), crear/cambiar/olvidar PIN
      y el interruptor "Solo offline" en `features/settings`.
- [x] `TopLevelDestination.requiresOnline` en `libs/navigation`; el nav host filtra por `OnlineAccessGate`.
- [x] `libs/api-client`: plugin de Ktor que falla con `OnlineDisabledException` si el gate está cerrado; cierre del
      WebSocket al cerrarse el gate (`ApiClient.whileOnline`).
- [x] Enlaces externos (créditos, privacidad) pasan por `ParentalGate` (`rememberExternalLinkOpener`).
- [x] Tests: hash/verificación, bloqueo progresivo con reloj falso, api-client no hace peticiones con el gate
      cerrado (`MockEngine` sin llamadas), restablecer PIN borra sesión y cierra el gate.

### 5.1 Servidor base ✅
- [x] Módulo `:server` (Ktor CIO, ContentNegotiation, StatusPages, CallLogging, RateLimit, WebSockets, CORS).
- [x] SQLite (WAL) + migraciones; **SQLDelight** (→ `PHASE_LOG/2026-12-11_server-base.md`).
- [x] Auth por bearer token de dispositivo (hash SHA-256 en BD); autorización por rol (`withRole`) y por club
      (`inClub`: fuera del club → 404).
- [x] Tests con `testApplication` de Ktor + SQLite en memoria.
- [x] `Dockerfile` (multi-stage, JRE 21), `docker-compose.yml` local con Caddy; CI construye la imagen y
      comprueba el healthcheck.

### 5.2 Cuentas, clubs e invitaciones ✅ (servidor; las pantallas son 5.4)
- [x] Canje de invitación con consentimiento parental (versión de términos aceptada guardada en `consent`).
      El texto de los términos sigue pendiente (`docs/SAFETY_PRIVACY.md`); `Terms.CURRENT_VERSION = 1`.
- [x] Perfiles de niño (apodo con filtro de palabras, avatar de catálogo). **Una cuenta familiar tiene N hijos**
      (hermanos en clases distintas): la pertenencia a clubs es **por perfil**, no por familia.
- [x] Al canjear una invitación, el adulto elige qué hijo(s) entran en ese club (o crea el perfil en ese momento).
- [x] Hermanos de la misma cuenta se pueden retar entre sí aunque no compartan club (la familia actúa como club
      implícito): regla en la consulta `mayPlay`; los retos que la usan llegan en 5.3.
- [x] Vincular dispositivo por código de 6 dígitos (10 min, un solo uso); el adulto ve y revoca los dispositivos.
- [x] CLI/admin mínimo: crear club y generar invitaciones (`server club create …`, `server invite create …`) y
      endpoint para los admins del club (`POST /v1/clubs/{id}/invites`). Sin panel web en el MVP.

### 5.3 Retos y partidas ✅ (servidor; la app es 5.4)
- [x] Retos, aceptación, creación de partida, jugadas validadas, fin de partida, abandono, tablas. Por turnos con
      "N días por jugada" opcional (se pierde por tiempo); en vivo **sin reloj** de momento.
- [x] WebSocket de eventos (`/v1/events`, con ticket de un solo uso porque el navegador no envía `Authorization`).
      La reconexión con backoff es del cliente: pasa a 5.4 con `libs/api-client`.
- [x] Reacciones predefinidas (lista cerrada, limitadas por tiempo y por partida).
- [x] Bloquear (servidor): silencioso, cancela retos pendientes, `mayPlay` lo tiene en cuenta. Reportar queda en
      5.4 con su pantalla.
- [x] Reloj en vivo (10+5) y paso a "por turnos" (3 días por jugada) si alguien se desconecta > 2 min.

### 5.4 Cliente
- [x] `libs/api-contract`, `libs/api-client` (`AccountApi`, `GamesApi`…, `OnlineSessions`, `OnlineEvents` con reconexión y
      backoff); `APP_API_BASE_URL` en `gradle.properties` (servidor local por defecto; el resto, con `-P`).
- [x] `features/account`: canjear invitación (escaneo QR en móvil = fase posterior; tecleo de código en MVP),
      dispositivos, cerrar sesión.
- [x] **Gestión de perfiles online** (detrás de `ParentalGate`, en Ajustes › Cuenta online): añadir hijo,
      renombrar, cambiar avatar, ver y cambiar sus clubs, borrar perfil con sus partidas del servidor (derecho de supresión). Vincular cada perfil
      local (fase 2.6) con su perfil online; un dispositivo puede tener varios perfiles vinculados y la app usa el
      del perfil activo ("¿Quién juega?").
- [x] `features/online`: lista de compañeros del club, retar, "Te toca", partida online (reutiliza
      `libs/chessboard`; la partida online tiene su propio ViewModel, porque el servidor es quien arbitra).
- [x] Bloquear/reportar (desde la lista y desde la partida; motivos cerrados; `server report list`).
- [x] Almacenamiento seguro del token por plataforma (interfaz `SecureStore` contribuida por cada shell).

### 5.5 Despliegue
- [ ] Desplegar en el host elegido (ADR-0007), TLS, Litestream → R2, healthcheck, alertas mínimas (UptimeRobot o
      similar gratuito). **Preparado** en `server/deploy/` (cloudflared, Litestream con restauración automática,
      journald 14 días); falta ejecutarlo con las cuentas de Oracle y Cloudflare del propietario.
- [x] `docs/runbooks/backend.md`: desplegar, restaurar backup, rotar secretos, crear club, borrado por email.
- [x] `/security-review` antes de invitar a la primera familia ajena: hecho el 2026-12-12 sobre todo el online
      (5.3–5.5), sin vulnerabilidades de confianza alta; arreglado que un admin de club pudiera sacar a adultos.
      Repetirlo si el código online cambia antes de invitar a otra familia.

## Criterios de aceptación
- Instalación nueva: ninguna pestaña online visible y cero peticiones de red al backend hasta introducir el PIN.
- Dos dispositivos (p. ej. Android + Web) juegan una partida en vivo y otra por turnos de principio a fin.
- Un perfil sin club compartido **no** aparece en ninguna respuesta (test de autorización).
- Una jugada ilegal enviada a mano con `curl` se rechaza (422).
- Restaurar el backup de R2 en una máquina limpia recupera todas las partidas.
