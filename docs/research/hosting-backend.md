# Investigación — Backend y hosting barato

> Fecha: 2026-12-08. Los precios de cloud han cambiado mucho en 2026 (subidas de Hetzner en abril y junio, recorte
> del free tier de Oracle, subida de RAM en Fly.io). **Re-verificar precios antes de contratar.**

## Qué necesita el backend

Con ≤ 30 usuarios el problema no es escalar sino **coste, seguridad y cero mantenimiento**:

1. **Identidad sin cuentas de Google/Apple de los niños**: invitaciones canjeadas por un adulto, sesiones por
   dispositivo, OTP por email opcional (ver `docs/SAFETY_PRIVACY.md`).
2. **Pertenencia a clubs** y autorización: solo ves y retas a quien comparte club.
3. **Partidas online**: por turnos (persistentes) y en vivo (WebSocket), con **validación de jugadas en servidor**.
4. **Funcionar en los 4 targets**, incluido **wasmJs** (la web es el canal de distribución más barato).
5. Persistencia pequeña (MB, no GB), copias de seguridad, **datos en la UE** (menores → RGPD).

## Opciones evaluadas

| # | Opción | Coste/mes | Pros | Contras |
|---|---|---|---|---|
| **A** | **Ktor + SQLite en contenedor** (Kotlin, comparte `libs/chess` con la app) | 0 € – 8 € según host | Mismo lenguaje; validación en servidor con el mismo código de reglas; cliente Ktor funciona en **todos** los targets (wasm incluido); portable entre hosts | Hay que operar un servidor (mínimo con Docker + Caddy) |
| B | Cloudflare Workers + Durable Objects (SQLite) + D1 | **0 €** | Free plan incluye DO con SQLite y WebSocket Hibernation; no se "duerme"; 100 k peticiones/día | Backend en TypeScript (o Kotlin/JS forzado): no comparte el código de reglas fácilmente; límites de CPU por invocación |
| C | Firebase Spark (Auth + Firestore) | **0 €** | Sin servidor; tiempo real; 50 k lecturas / 20 k escrituras al día | SDK KMP (GitLive) con soporte **wasm y desktop dudoso**; sin validación en servidor (Cloud Functions exige plan Blaze); auth pensada para cuentas reales |
| ✗ | Supabase Free | 0 € | Postgres + Realtime + Auth | **Pausa el proyecto tras 7 días de poca actividad** — en vacaciones escolares se pausa seguro |
| ✗ | Render Free | 0 € | Fácil | **Se duerme a los 15 min** (arranque ~1 min) y pierde el disco local |

### Hosts para la opción A

| Host | Coste aprox. | Notas |
|---|---|---|
| **Oracle Cloud Always Free** (Ampere A1, región Frankfurt/Madrid) | **0 €** | En 2026 el free tier de ARM se recortó a ~2 OCPU / 12 GB (sobra). Riesgos: falta de capacidad al crear la VM y **recuperación de VMs inactivas** (p95 de CPU < 20 % durante 7 días). Mitigación: pasar la cuenta a *Pay As You Go* (sigue sin coste dentro de los límites Always Free; ⚠️ verificar la política vigente) |
| **Fly.io** | ~3–5 $/mes | Sin free tier. `shared-cpu-1x` 256 MB ≈ 2,2 $/mes (la JVM necesita 512 MB → ~4 $), + volumen 1 GB ≈ 0,15 $. Región `mad`/`cdg`. Despliegue con `fly deploy`, TLS incluido |
| Hetzner CX23 / CAX11 | ~6–8 €/mes (IVA + IPv4) | Subidas de precio en abril y junio de 2026 y disponibilidad limitada de los planes baratos. Muy fiable una vez creada |
| Google Cloud Run (free tier) | 0 € con poco uso | Escala a cero (arranque en frío de la JVM), disco efímero → necesita BD externa. Más piezas |

## Recomendación

**Opción A: servidor Ktor + SQLite** (módulo `:server` en este mismo build), empaquetado como imagen Docker y
desplegado en:

1. **Oracle Cloud Always Free (0 €)** si se consigue capacidad ARM en una región UE ← **elegido**, **o**
2. **Fly.io (~4 $/mes)** como plan B si Oracle falla.

La imagen es la misma en ambos: cambiar de host es cambiar el destino del despliegue. **SQLite se replica
continuamente con [Litestream](https://litestream.io/) a Cloudflare R2** (10 GB gratis) → backups gratis y
migración trivial.

Por qué no B o C, aunque cuesten 0 €:
- **C (Firebase)** obliga a renunciar a la web o al desktop online, y la seguridad dependería de reglas de
  Firestore en lugar de código probado. Además su modelo de identidad empuja a cuentas Google para niños.
- **B (Cloudflare)** es técnicamente excelente y gratis, pero obliga a un segundo lenguaje y a duplicar las reglas
  del ajedrez para validar jugadas. Es la **alternativa preferida si el coste tiene que ser 0 € sí o sí y Oracle no
  da capacidad**.

**Decisión (2026-12-08): Oracle Cloud Always Free + Cloudflare (Pages, R2, DNS/Tunnel)** — ver
`docs/adr/ADR-0007-backend-ktor-sqlite.md`.

**Actualización (2026-12-13):** Oracle no da capacidad en la cuenta del propietario, ni en A1 ni en E2.1.Micro
(fallo "Out of host capacity"). En julio de 2026 Oracle además redujo a la mitad el límite gratuito de A1. El
único otro servidor gratuito permanente, el e2-micro de Google Cloud, solo existe en regiones de EE. UU. Por eso el
backend tiene ahora **dos hosts sobre el mismo núcleo** (ADR-0009, plan
[`05b`](../plans/05b-backend-cloudflare.md)):
- **Cloudflare Workers + Durable Objects**: 0 €, en la UE. El paquete ocupa 287 KB con gzip, frente a un límite de
  unos 3 MB.
- **El servidor Ktor de siempre**: para Oracle, un VPS o un PC propio.

Queda pendiente una decisión del propietario: el PITR de 30 días de los Durable Objects.

## Servicios auxiliares (todos con plan gratuito suficiente)

| Necesidad | Servicio | Coste |
|---|---|---|
| Web estática (app wasm) | **Cloudflare Pages** (permite cabeceras COOP/COEP vía `_headers`, necesarias para Stockfish wasm) | 0 € |
| Backups de SQLite | Cloudflare R2 + Litestream | 0 € (≤ 10 GB) |
| Email OTP (opcional) | Resend o Brevo (plan gratuito) | 0 € — ⚠️ verificar cupos actuales |
| Notificaciones push (opcional, fase 7) | Firebase Cloud Messaging (también entrega en iOS vía APNs) | 0 € |
| Dominio | Opcional: subdominio del host (`*.fly.dev`) o dominio propio en Cloudflare Registrar (~10 €/año) | 0–10 €/año |
| TLS | Caddy (Let's Encrypt automático) o el del host | 0 € |

## Costes de distribución (no son hosting, pero cuentan)

| Canal | Coste | Comentario |
|---|---|---|
| Web (Cloudflare Pages) | 0 € | **Canal principal para los compañeros**: un enlace y listo |
| Android APK directo / Play "prueba cerrada" | 0 € / 25 $ una vez | |
| iOS TestFlight / App Store | **99 $/año** (Apple Developer Program) | Solo si hace falta app nativa en iPhone/iPad; la web funciona en Safari |

**Total estimado:** 0 €/mes de hosting (Oracle + Cloudflare), + dominio opcional (~10 €/año), + cuota de Apple
Developer compartida con otras apps del propietario.

## Fuentes

- Supabase pausa por inactividad: <https://supabase.com/docs/guides/platform/free-project-pausing>
- Cloudflare Durable Objects (precios/límites, free plan con SQLite):
  <https://developers.cloudflare.com/durable-objects/platform/pricing>,
  <https://developers.cloudflare.com/durable-objects/platform/limits>
- Firebase planes: <https://firebase.google.com/docs/projects/billing/firebase-pricing-plans>,
  <https://firebase.google.com/pricing>
- GitLive firebase-kotlin-sdk: <https://github.com/GitLiveApp/firebase-kotlin-sdk>,
  <https://dev.to/dchaley/kotlin-in-the-browser-attempting-firebase-multiplatform-f6k>
- Hetzner 2026: <https://docs.hetzner.com/general/infrastructure-and-availability/price-adjustment/>,
  <https://northflank.com/blog/hetzner-cloud-server-price-increases>,
  <https://www.tomshardware.com/tech-industry/hetzner-to-raise-prices-by-up-to-37-percent-from-april-1>
- Oracle Always Free: <https://docs.oracle.com/en-us/iaas/Content/FreeTier/resourceref.htm>,
  <https://www.infoq.com/news/2026/07/oracle-cloud-free-tier-limits/>
- Fly.io: <https://fly.io/docs/pricing/>, <https://fly.io/pricing-update/>
- Render free: <https://render.com/docs/free>
- PocketBase (alternativa descartada, realtime vía SSE): <https://pocketbase.io/docs/api-realtime/>
