# Fase 5b — Backend alternativo en Cloudflare Workers + Durable Objects

**Objetivo:** que el online funcione **gratis y en la UE** sin mantener ningún servidor, con **el mismo API** que el
backend Ktor: las apps no cambian, solo `APP_API_BASE_URL`.

**El backend Ktor (`:server`) no se borra.** Sigue compilando, con sus tests en verde, y su despliegue Docker
(`server/deploy/`) sigue siendo válido: es la opción para cuando haya otro hosting (Oracle, un VPS, el PC de casa).
Las dos implementaciones comparten la lógica para que no diverjan.

Contexto: ADR-0007 ya preveía esta salida ("si el coste debe ser 0 € y Oracle no da capacidad"). Oracle no da
capacidad ni en A1 ni en E2.1.Micro (2026-12-13). Requisitos: `docs/SAFETY_PRIVACY.md` (obligatorio).

## Arquitectura

```
 Apps KMP ── HTTPS / WSS (mismo contrato: libs/api-contract) ──┐
                                                               ▼
┌──────────────────────── Cloudflare (plan Free) ───────────────────────────┐
│ Worker  (sin estado: CORS, /health, reenvía todo)                         │
│    │  env.SERVER.jurisdiction("eu").idFromName("main")                    │
│    ▼                                                                      │
│ Durable Object "ServerObject" — UNA instancia, en la UE                   │
│    :server:core (Kotlin/JS): servicios, reglas (libs/chess), SQLDelight   │
│    SQLite del DO (ctx.storage.sql) ◀── driver síncrono propio             │
│    WebSockets /v1/events (Hibernation API, tag = perfil)                  │
│    alarm(): relojes en vivo, días por jugada, caducidades, backup diario  │
└──────────────────────────────┬────────────────────────────────────────────┘
                               ▼
                     R2 (UE): export diario, ≤ 7 días
```

### Decisiones de diseño (fijadas en el ADR-0009)

- **Un único Durable Object para todo el backend.** Reproduce el modelo actual (un proceso, un SQLite) y da
  transacciones de verdad y orden total de escrituras sin repensar la concurrencia. Un DO aguanta cientos de
  peticiones/s; el caso de uso es ≤ 30 usuarios. El Worker es una capa fina que reenvía.
- **Kotlin/JS, no TypeScript ni Kotlin/Wasm.** Kotlin/JS reutiliza `libs/chess` (kchesslib publica target `js`),
  `libs/api-contract` y los servicios del servidor. Así se mantiene ADR-0005: el servidor valida con las mismas
  reglas. Kotlin/Wasm en Workers añade riesgo (carga del módulo, tamaño) sin ganancia. La única pieza en TypeScript
  es el *glue* que exige el runtime (`export default { fetch }` y `class ServerObject extends DurableObject`), que
  delega en funciones Kotlin `@JsExport`. Son unas 60 líneas.
- **Extraer `:server:core` (KMP jvm + js)** del módulo actual en vez de copiar código:
  - los servicios (`Invites`, `Challenges`, `Games`, `Profiles`, `DeviceLinks`, `DeviceTokens`, `Policies`,
    `AdminCli`);
  - el esquema SQLDelight (`*.sq` + migraciones 1–5);
  - **`ApiRouter`**: todo el API REST como función síncrona.

  Ktor conserva sus rutas, y su batería de tests se ejecuta también a través de `ApiRouter` (`routerTest`).
- **SQLite del DO con SQLDelight síncrono.** La API `ctx.storage.sql.exec` es síncrona y los servicios ya lo son.
  Cada petición se ejecuta dentro de `ctx.storage.transactionSync { }` (rollback si hay excepción); el driver
  convierte las transacciones de SQLDelight en anidadas, sin `BEGIN`. `writeTransaction`/`Lock.sq` dejan de ser
  necesarios en el DO (un solo hilo), pero no molestan.
- **Sin dominio propio al principio:** `*.workers.dev` da HTTPS y WSS gratis. Resuelve la decisión pendiente de
  ADR-0007 ("¿comprar dominio?"), que queda opcional.

## Presupuesto del plan Free (a verificar en W0)

| Límite (por día salvo indicación) | Plan Free | Uso estimado, 30 niños |
|---|---|---|
| Peticiones a Workers / DO | 100.000 | ~6.000 (200 por niño activo); mensajes WS entrantes cuentan 1/20 |
| Duración DO | 13.000 GB·s (~1 DO despierto 24 h) | Muy por debajo con Hibernation: solo cuenta mientras procesa |
| Filas escritas / leídas en SQLite | 100.000 / 5.000.000 | Una jugada ≈ 3–5 filas escritas |
| Almacenamiento SQLite | 5 GB por cuenta | Pocos MB |
| Tamaño del Worker comprimido | ~3 MB (verificar) | Bundle Kotlin/JS: **medir en W0** |

Los límites Free **cortan** al superarse (error), no cobran. Sumar una alerta de uso en el panel.

## Tareas

Estado al 2026-12-13: **implementado y probado en local** (workerd con `wrangler dev`). Falta lo que necesita la
cuenta de Cloudflare del propietario (W0 en la cuenta real, W6 desplegar).

### W0 Spike: decide si se sigue (go / no-go) ✅ en local
- [x] Target `js { nodejs() }` en `libs/chess` y `libs/api-contract`. `:libs:chess:jsNodeTest` pasa entero (perft,
      FEN, SAN). Ha destapado un fallo: la regex de etiquetas PGN tenía un `]` sin escapar, que el flag `u` de JS
      rechaza.
- [x] Prototipo y versión final en `server/workers/`: glue JS + Kotlin/JS (`useEsModules()`), `wrangler dev`.
- [x] Bundle: **1,9 MB, 287 KB con gzip** (límite Free ≈ 3 MB comprimido). Una jugada validada y guardada tarda
      13–18 ms en workerd.
- [x] SQLite del DO, comprobado en workerd:
  - Las claves foráneas están activas por defecto.
  - `BEGIN`, `SAVEPOINT` y `PRAGMA user_version` están **prohibidos**: la versión del esquema va en la tabla
    `ajedrez_schema`.
  - `transactionSync` anida y hace rollback.
  - `rowsWritten` cuenta las filas de índices: se usa `changes()`.
  - `pragma_table_info` y `sqlite_master` se pueden leer, y las migraciones 1–5 corren sin cambios.
- [ ] En la cuenta real: `jurisdiction("eu")` en el plan Free (workerd no emula jurisdicciones), bucket R2 UE y
      retención de Workers Logs. Lista en `docs/runbooks/backend-cloudflare.md`, sección 1.
- [ ] **PITR de 30 días** de los DO frente a "copias ≤ 7 días": la documentación no permite acortarlo. Decisión
      del propietario (abajo).

### W1 Núcleo compartido `:server:core` ✅
- [x] Módulo KMP `server/core` (jvm + js), sin Ktor ni Compose, con explicit API. Los `*.sq` y las migraciones se
      mueven allí, con `verifyMigrations`.
- [x] Sin JVM en `commonMain`:
  - `UUID` → `kotlin.uuid.Uuid`.
  - `SecureRandom`, SHA-256 y NFD → `Platform.kt` (`expect`/`actual`: JVM, o `node:crypto` y `getRandomValues`).
  - Base64 → `kotlin.io.encoding`.
- [x] `ApiProblem(status: Int, code)`. Ktor lo traduce con `HttpStatusCode.fromValue`.
- [x] Interfaces `EventSink` y `Presence` en core. `EventHub` e `InMemoryPresence` se quedan en `:server`.
- [x] `Games.nextLiveDue()`, para que el DO programe su alarma.
- [x] `blocked-nicknames.txt` → constante Kotlin generada en build.
- [x] **`ApiRouter`**: todo el API REST independiente del host. Sus tests (`ApiRouterTest`) corren en **JVM y Node**;
      en Node lo hacen sobre `SyncSqlDriver` + `node:sqlite`, el mismo driver que usa el DO.
- [x] `:server` usa el core sin cambiar su comportamiento: sus **95 tests** siguen en verde, y `routerTest` pasa
      **89** de ellos a través de `ApiRouter`. Los 6 restantes montan rutas exclusivas de Ktor, y `ApiRouterTest` los
      cubre.

### W2 Adaptador Workers `:server:workers` ✅
- [x] `DurableObjectBackend` + `SyncSqlDriver` sobre `ctx.storage.sql.exec`. Las migraciones corren en
      `blockConcurrencyWhile`.
- [x] El router es `ApiRouter`: mismas rutas, DTOs, `ErrorCodes` y estados.
- [x] Auth, roles y club (fuera del club → 404), CORS, `/health` y cuerpo de 64 KiB como máximo (413).
- [x] Rate limit por `CF-Connecting-IP` en memoria, que nunca se guarda ni se registra.
- [x] Logs con `redactPath`.
- [x] Cada petición corre en `transactionSync`: un error inesperado la deshace, un `ApiProblem` confirma lo anterior.
      Los eventos esperan al commit.

### W3 Eventos y partidas en vivo ✅
- [x] `WS /v1/events` con ticket de un solo uso, `ctx.acceptWebSocket(ws, [profileId])` (Hibernation API) y el
      evento `Ready` inicial.
- [x] Una alarma a `min(próximo vencimiento en vivo, comprobación de sesiones cada minuto si hay sockets, copia
      diaria)`.
- [x] Presencia (`SocketPresence`): los sockets abiertos más la hora de salida en SQLite, que sobrevive a la
      hibernación.

### W4 Administración, copias y privacidad ✅ (falta la cuenta real)
- [x] `POST /v1/admin/command` (`AdminCli`) con `ADMIN_TOKEN` (32+ caracteres, comparación en tiempo constante) y
      rate limit de códigos. `scripts/worker-admin.sh`, con la misma sintaxis que `server …`.
- [x] Copia diaria a R2 desde la alarma (`backups/AAAA-MM-DD.sql`), `POST /v1/admin/backup` y
      `POST /v1/admin/restore` (solo en un objeto vacío).
- [x] La copia es SQL que **`sqlite3` carga y el host Ktor abre sin migrar**: probado con una copia real de workerd.
- [x] El borrado (perfil, familia, por email) es el mismo código que en Ktor.
- [ ] Regla de ciclo de vida de 7 días en el bucket y región UE confirmada: los hace el propietario (runbook,
      sección 1).

### W5 Pruebas de paridad ✅
- [x] `EndToEndTest` se convierte en un escenario reutilizable. `:server:contractTest` lo juega contra
      `AJEDREZ_CONTRACT_URL` con el cliente real de la app (WebSocket incluido): pasa contra `wrangler dev`.
- [x] Criterios de la fase 5 contra el router:
  - Jugada ilegal → 422.
  - Fuera del club → 404.
  - Partida en vivo y por turnos entre dos clientes (contrato).
  - Restaurar desde la copia (`SqlDumpTest`, `WorkerServerTest`).
- [x] CI: job `worker` (tamaño del bundle, `wrangler dev` + `contractTest`). `run_pr_checks.sh` incluye
      `:server:core:check`, `:server:workers:check` y `:libs:chess:jsNodeTest`.

### W6 Despliegue y documentación
- [x] `server/workers/wrangler.toml` sin secretos y GitHub Action **manual** *Deploy the Cloudflare Worker*.
- [x] `docs/runbooks/backend-cloudflare.md`, ADR-0009, `PHASE_LOG`, `SYSTEM_MAP.md`, `ROADMAP.md`,
      `server/README.md` y `AGENTS.md`.
- [ ] Primer despliegue con la cuenta del propietario y `APP_API_BASE_URL` de las builds de la fase 6.
- [ ] `/security-review` del adaptador antes de invitar a la primera familia ajena.

## Decisiones del propietario

| Decisión | Cuándo |
|---|---|
| El PITR de 30 días de los DO no se puede acortar: ¿se acepta (ADR + cambio en `SAFETY_PRIVACY.md`) o es no-go para datos reales? | Antes de invitar a familias |
| ¿`workers.dev` o dominio propio (~10 €/año)? | W6 (no bloquea) |
| ¿Cuál es el host por defecto si W0 sale bien: Workers, o Ktor cuando haya Oracle/VPS? | ADR-0009 |

## Riesgos

| Riesgo | Mitigación |
|---|---|
| El bundle Kotlin/JS (stdlib + coroutines + serialization + kchesslib + SQLDelight) no cabe en el límite Free | Medirlo en W0; DCE de Kotlin/JS IR y minificado con esbuild de `wrangler` |
| Restricciones del SQLite del DO (PRAGMAs, `BEGIN` prohibido) | Comprobarlo en W0; el driver propio las absorbe |
| Dependencia de Cloudflare | Core compartido + Ktor vivo + export SQLite en R2: migrar de vuelta es desplegar `server/deploy/` |
| Un solo DO como cuello de botella | Irrelevante a ≤ 30 usuarios. Si creciera: un DO por club o por partida (otro ADR) |
| Cambios del plan Free de Cloudflare | Los límites cortan, no cobran; el runbook explica la vuelta a Ktor |

## Criterios de aceptación
- Las apps funcionan contra Workers cambiando solo `APP_API_BASE_URL`; la suite de contrato pasa contra ambos
  backends.
- `./gradlew :server:test` y la imagen Docker siguen funcionando.
- Datos en la UE (DO y R2 con jurisdicción `eu`), copias ≤ 7 días y logs sin IPs completas.
- Coste: 0 € con el uso de la clase.
