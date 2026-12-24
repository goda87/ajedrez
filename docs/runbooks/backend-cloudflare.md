# Runbook del backend en Cloudflare (Workers + Durable Objects)

Cómo desplegar, administrar, copiar y restaurar el backend en Cloudflare (plan
[`05b`](../plans/05b-backend-cloudflare.md), ADR-0009). Es **el mismo backend** que `server/` (Ktor): las reglas, el
esquema y el API viven en `server/core`; `server/workers` solo lo aloja dentro de un Durable Object. El runbook del
host Ktor sigue en [`backend.md`](backend.md).

```
App (Android/iOS/escritorio/web)
   │ HTTPS + WebSocket (https://ajedrez-api.<cuenta>.workers.dev)
   ▼
Worker (sin estado) ──▶ Durable Object "ServerObject" (uno, jurisdicción UE)
                          SQLite del objeto · WebSockets (Hibernation API) · alarma
                          │ alarma diaria
                          ▼
                        R2 "ajedrez-backups" (UE, regla de borrado a 7 días)
```

Coste: **0 €** en el plan Free con el uso de una clase (ver la tabla de presupuesto del plan 05b). Los límites
Free **cortan** (errores), no cobran.

## 1. Preparar (una vez)

1. Cuenta de Cloudflare (plan Free). No hace falta dominio: el Worker tiene `*.workers.dev` con HTTPS y WSS.
2. En `server/workers/`:
   ```bash
   npm ci
   npx wrangler login
   ```
3. **Bucket de copias en la UE** y su **borrado a 7 días** (`docs/SAFETY_PRIVACY.md`: lo borrado sale de las copias
   en ese plazo):
   ```bash
   npx wrangler r2 bucket create ajedrez-backups --jurisdiction eu
   npx wrangler r2 bucket lifecycle add ajedrez-backups borrar-7-dias --expire-days 7 --jurisdiction eu
   ```
4. **Token de administración** (32 caracteres o más, aleatorio). Se guarda en Cloudflare y en el gestor de
   contraseñas del propietario; **nunca** en el repositorio ni en un argumento de la línea de comandos:
   ```bash
   openssl rand -base64 36 | npx wrangler secret put ADMIN_TOKEN
   ```
5. Origen de la web: `ALLOWED_ORIGINS` en `wrangler.toml` (`[vars]`), p. ej. `https://ajedrez.pages.dev`.

### Comprobaciones antes de invitar a nadie

- [ ] El Durable Object está en la **UE**: `JURISDICTION = "eu"` en `wrangler.toml` (lo aplica `worker/index.js`).
      `wrangler dev` no emula jurisdicciones; compruébalo tras el primer despliegue en el panel (Durable Objects ›
      ajedrez-api › ServerObject: *Jurisdiction: eu*).
- [ ] El bucket R2 es de jurisdicción UE y tiene la regla de 7 días (`npx wrangler r2 bucket lifecycle list
      ajedrez-backups --jurisdiction eu`).
- [ ] **Recuperación a un momento dado (PITR) de los Durable Objects**: el SQLite del objeto se puede devolver a
      cualquier momento de los **últimos 30 días** (`getBookmarkForTime`). Es más que los 7 días de
      `SAFETY_PRIVACY.md`, y la documentación (consultada el 2026-12-13) no ofrece forma de acortarlo. Es una
      **decisión del propietario** (ver `docs/ROADMAP.md`): aceptarlo con un ADR y un cambio en
      `SAFETY_PRIVACY.md`, o no usar este host para datos reales.
- [ ] Workers Logs: retención corta (unos días en el plan Free). Solo están nuestras líneas (`estado método ruta
      ms`, sin tokens, códigos tecleados ni IPs): los *invocation logs* automáticos, que guardan la URL completa, van
      desactivados en `wrangler.toml` (`invocation_logs = false`). Compruébalo en el panel tras desplegar.

## 2. Desplegar

```bash
cd server/workers
npm run deploy -- --env=""    # compila el Kotlin/JS (Gradle) y despliega el Worker y el Durable Object
```

O desde GitHub: Actions › *Deploy the Cloudflare Worker* (manual). Necesita los secretos del repositorio
`CLOUDFLARE_API_TOKEN` (permisos Workers + R2) y `CLOUDFLARE_ACCOUNT_ID`.

Después, las apps apuntan a él al compilarlas: `-PAPP_API_BASE_URL=https://ajedrez-api.<cuenta>.workers.dev/`.

Un despliegue reinicia el objeto: las conexiones WebSocket se cortan y las apps se reconectan solas. Una partida en
vivo pasa a "por turnos" solo si alguien sigue sin volver después de 2 minutos.

## 3. Administrar

Los mismos comandos que `server …` del host Ktor, por HTTP:

```bash
export AJEDREZ_API=https://ajedrez-api.<cuenta>.workers.dev
read -rs AJEDREZ_ADMIN_TOKEN && export AJEDREZ_ADMIN_TOKEN    # pegarlo; no queda en el historial
scripts/worker-admin.sh club create "4ºB"
scripts/worker-admin.sh invite create <clubId> --uses 30 --days 14
scripts/worker-admin.sh report list
scripts/worker-admin.sh profile find <apodo>
scripts/worker-admin.sh family erase <profileId|accountId>    # derecho de supresión (backend.md, sección 6)
```

El código de invitación solo se muestra al crearlo. No lo pegues en el repositorio (es público).

## 4. Copias y restauración

- La alarma del objeto deja **una copia al día** en R2 (`backups/AAAA-MM-DD.sql`, SQL de texto) y la regla del
  bucket la borra a los 7 días. El día solo cuenta como copiado cuando R2 confirma la subida: si falla, se reintenta
  a los 5 minutos.
- Copia inmediata: `scripts/worker-admin.sh backup`.
- **Restaurar en Cloudflare** solo sirve sobre un objeto **nuevo y vacío**: el código lo rechaza si hay datos, para
  no mezclar dos historias (responde 409 con el motivo), y también si la copia es de otra versión del esquema. Para
  tener uno vacío, cambia el nombre del objeto en `worker/index.js`
  (`idFromName("main")` → `"main-2"`), despliega y luego:
  ```bash
  scripts/worker-admin.sh restore backups/2026-12-13.sql
  ```
- **Volver al host Ktor** (`server/deploy/`, otro hosting):
  ```bash
  npx wrangler r2 object get ajedrez-backups/backups/2026-12-13.sql --remote --jurisdiction eu --file dump.sql
  sqlite3 ajedrez.db < dump.sql          # deja PRAGMA user_version: el servidor no la migra otra vez
  ```
  y se sigue `backend.md` con ese fichero como `/data/ajedrez.db`. Las apps cambian `APP_API_BASE_URL`; las
  sesiones de los dispositivos siguen valiendo (están en la base de datos).

## 5. Si se tocan los límites del plan Free

Los límites (peticiones, filas escritas, duración del objeto) se reinician cada día. Si se superan, el API responde
con errores hasta el día siguiente. Opciones: plan Workers Paid (5 $/mes), o volver al host Ktor (sección 4).

## 6. Desarrollo local

```bash
cd server/workers
npm run dev                       # http://localhost:8787, sin jurisdicción, R2 local
# El primer `npm run dev` crea un ADMIN_TOKEN aleatorio en server/workers/.dev.vars (ignorado por git) y lo muestra.
export AJEDREZ_ADMIN_TOKEN="$(sed -n 's/^ADMIN_TOKEN=//p' .dev.vars)"
cd ../.. && AJEDREZ_CONTRACT_URL=http://localhost:8787 AJEDREZ_CONTRACT_ADMIN_TOKEN="$AJEDREZ_ADMIN_TOKEN" \
  ./gradlew :server:contractTest
```

`contractTest` juega con el cliente real de la app (`libs/api-client`, WebSocket incluido) las dos partidas de
`EndToEndTest` contra el Worker. CI lo hace en cada PR.
