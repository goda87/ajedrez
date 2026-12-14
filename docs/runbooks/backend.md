# Runbook del backend

Cómo poner en marcha, actualizar, restaurar y operar el servidor online (`server/`, ADR-0007). Todo lo que hace
falta está en `server/deploy/`; los secretos viven solo en `server/deploy/.env` en la VM (ignorado por git: el
repositorio es público).

```
App (Android/iOS/escritorio/web)
   │ HTTPS + WebSocket
   ▼
Cloudflare (DNS, TLS) ──Tunnel──▶ cloudflared ─▶ server:8080 (Ktor + SQLite en el volumen /data)
                                                   │
                                        litestream ┴─▶ Cloudflare R2 (copia continua, 7 días)
```

La VM no abre ningún puerto: `cloudflared` sale hacia Cloudflare y Cloudflare le reenvía las peticiones.

## 1. Preparar todo (una vez)

### Oracle Cloud
1. Cuenta en una **región de la UE** (Madrid o Frankfurt). Pasarla a *Pay As You Go* para que no recuperen la VM
   por inactividad, y crear una **alerta de presupuesto a 1 €** (Billing › Budgets).
2. VM **Ampere A1** (Always Free: hasta 4 OCPU y 24 GB), Ubuntu 24.04 (aarch64). Con 1 OCPU y 6 GB sobra.
3. En la VM:
   ```bash
   sudo apt update && sudo apt install -y docker.io docker-compose-v2 git
   sudo usermod -aG docker $USER   # y volver a entrar
   ```
4. **Logs 14 días** (docs/SAFETY_PRIVACY.md): los contenedores escriben en journald.
   ```bash
   sudo mkdir -p /etc/systemd/journald.conf.d
   printf '[Journal]\nMaxRetentionSec=14day\nMaxFileSec=1day\n' | sudo tee /etc/systemd/journald.conf.d/ajedrez.conf
   sudo systemctl restart systemd-journald
   ```
   `MaxFileSec=1day` rota el fichero cada día: sin él, journald solo borra ficheros ya rotados y los logs
   durarían hasta un mes y medio. El servidor no escribe IPs en sus logs y `cloudflared` corre con
   `--loglevel warn`.

### Cloudflare
1. Un **dominio** en Cloudflare (ADR-0007). Si no hay dominio, el plan B es Caddy + Let's Encrypt sobre un
   subdominio gratuito (`server/docker-compose.yml` es la base).
2. **R2**: crear un bucket con jurisdicción **UE** y un token de API con *Object Read & Write* solo en ese bucket.
   Apuntar el *endpoint* (`https://<id de cuenta>.eu.r2.cloudflarestorage.com`), el *Access Key ID* y el *Secret*.
3. **Tunnel**: Zero Trust › Networks › Tunnels › *Create a tunnel* (tipo cloudflared). Copiar el **token** del
   comando de instalación (no instalarlo: lo corre el contenedor). En *Public Hostname*: `api.<dominio>` →
   `HTTP` → `server:8080`.
4. **Pages** (la app web, más adelante): compilar con `-PAPP_API_BASE_URL=https://api.<dominio>/` y añadir el
   origen de Pages a `AJEDREZ_ALLOWED_ORIGINS`.

### Arrancar
```bash
git clone https://github.com/goda87/ajedrez.git && cd ajedrez
cp server/deploy/.env.example server/deploy/.env && nano server/deploy/.env     # rellenar
chmod 600 server/deploy/.env
docker compose -f server/deploy/docker-compose.prod.yml --env-file server/deploy/.env up -d --build
curl -fsS https://api.<dominio>/health        # {"status":"ok"}
```

### Avisos
- **UptimeRobot** (gratis): un monitor HTTP(S) de `https://api.<dominio>/health` cada 5 minutos, con aviso por
  email. `/health` solo responde `ok` si la base de datos contesta.
- La alerta de presupuesto de Oracle (arriba).

### Compilar la app contra este servidor
`APP_API_BASE_URL` no se escribe en el repositorio: se pasa al compilar (`-PAPP_API_BASE_URL=https://api.<dominio>/`)
o en `~/.gradle/gradle.properties` de la máquina que compila.

## 2. Desplegar una versión nueva

```bash
cd ajedrez && git pull
docker compose -f server/deploy/docker-compose.prod.yml --env-file server/deploy/.env up -d --build
docker compose -f server/deploy/docker-compose.prod.yml ps        # server "healthy"
```

Las migraciones (`server/core/src/commonMain/sqldelight/migrations/N.sqm`) se aplican solas al arrancar. **Antes** de una
versión con migración nueva, comprobar que Litestream está al día (`journalctl -t ajedrez-litestream -n 20`).

Volver atrás: `git checkout <commit anterior>` y el mismo `up -d --build`. Una migración ya aplicada no se
deshace: si la versión nueva migró, restaurar la copia de antes de desplegar (sección 3, con `-timestamp`).

## 3. Restaurar la copia de seguridad

**VM nueva o volumen perdido**: preparar la VM como en la sección 1 y arrancar. Con el volumen vacío, el servicio
`restore` descarga la base de datos de R2 antes de que arranque el servidor.

**Volver a un momento concreto** (por ejemplo, antes de un despliegue que salió mal):
```bash
C="docker compose -f server/deploy/docker-compose.prod.yml --env-file server/deploy/.env"
$C stop server litestream
$C run --rm restore restore -config /etc/litestream.yml -o /data/restored.db \
    -timestamp 2026-12-20T10:00:00Z /data/ajedrez.db
$C run --rm --entrypoint sh restore -c 'mv /data/ajedrez.db /data/ajedrez.db.bad && rm -rf /data/ajedrez.db-wal /data/ajedrez.db-shm /data/.ajedrez.db-litestream && mv /data/restored.db /data/ajedrez.db'
$C up -d
$C ps                                                   # server "healthy"
$C run --rm --entrypoint rm restore -f /data/ajedrez.db.bad   # once it is: the old copy may hold erased data
```
Borrar `.ajedrez.db-litestream` hace que Litestream empiece una generación nueva en vez de seguir la descartada.
Probar una restauración en una VM aparte al menos una vez antes de invitar a otras familias.

## 4. Rotar secretos

| Secreto | Cómo |
|---|---|
| Token del Tunnel | Cloudflare › el tunnel › *Refresh token*; cambiarlo en `.env` y `up -d` |
| Claves de R2 | Crear un token nuevo, cambiarlo en `.env`, `up -d`, y borrar el viejo en Cloudflare |
| Sesiones de un dispositivo perdido | La persona adulta lo quita en Ajustes › Cuenta online › Dispositivos |
| Una invitación filtrada | `server invite revoke <inviteId>` (sección 5) |

Los tokens de dispositivo solo existen como hash en la base de datos; no hay ningún secreto del servidor que
firme sesiones.

## 5. Administración diaria

La misma imagen, con argumentos, trabaja sobre la base de datos:
```bash
S="docker compose -f server/deploy/docker-compose.prod.yml --env-file server/deploy/.env exec server /app/bin/server"
$S club create "4ºB"                         # imprime el id del club
$S invite create <clubId> --uses 30 --days 14  # el código solo se ve ahora; repartirlo por el grupo de familias
$S invite list <clubId>
$S invite revoke <inviteId>
$S club list
$S report list                               # reportes abiertos, los más antiguos primero
$S report resolve <reportId>
```
Ante un reporte: el admin del club puede renombrar al niño o sacarlo del club desde la app; borrar es cosa de su
familia o, si lo pide, de la sección 6.

## 6. Borrado a petición (por email)

```bash
$S profile find <apodo>              # id, familia y clubs de cada perfil con ese apodo
$S family erase <profileId|accountId> # borra toda su familia: perfiles, sesiones, partidas, retos, reportes
```
Si la familia ya no tiene niños (los borró en la app), `profile find` no la encuentra: `family list-childless`
muestra esas familias y `family erase <accountId>` también acepta su id.

Lo borrado sale de las copias de R2 en 7 días como mucho (retención de 6 días más la instantánea diaria).
Contestar a la familia cuando esté hecho.

## 7. Logs

```bash
journalctl -t ajedrez-server --since "1 hour ago"
journalctl -t ajedrez-litestream -n 50
journalctl -t ajedrez-cloudflared -n 50
```

## 8. Plan B: Fly.io

Si Oracle no da capacidad o cierra la cuenta (ADR-0007): la misma imagen en Fly.io (~4 $/mes) con un volumen en
`/data`, las mismas variables, y la base de datos restaurada desde R2 con `litestream restore` antes del primer
arranque. El Tunnel puede seguir igual (cloudflared como segundo proceso) o usar el TLS de Fly.
