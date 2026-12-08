# ADR-0007 — Backend propio Ktor + SQLite en Oracle Cloud Always Free, con Cloudflare

- **Status:** Accepted (2026-12-08; alternativas evaluadas en `docs/research/hosting-backend.md`)
- **Date:** 2026-12-08

## Context

El juego online necesita identidad sin cuentas de Google de los niños, clubs cerrados, invitaciones, partidas por
turnos y en vivo, y validación de jugadas en servidor. Tiene que funcionar en los 4 targets (**wasm incluido**:
la web es el canal de distribución gratuito). Usuarios: ≤ 30. Prioridad: coste mínimo y cero mantenimiento.
Supabase Free (pausa a los 7 días) y Render Free (se duerme a los 15 min) quedan descartados; Firebase tiene soporte
KMP dudoso en wasm/desktop y no permite validación en servidor sin plan de pago.

## Decision

- Módulo `:server` en este build: **Ktor (JVM) + SQLite (WAL)**, que reutiliza `libs/chess` y
  `libs/api-contract`.
- Autenticación propia por **tokens de dispositivo** emitidos al canjear invitaciones (ver
  `docs/SAFETY_PRIVACY.md`). REST para acciones, **WebSocket** para eventos/partidas en vivo.
- Imagen Docker desplegada en una VM **Oracle Cloud Always Free** (Ampere A1, región UE: Madrid o Frankfurt). La
  cuenta se pasa a *Pay As You Go* (sin coste dentro de los límites Always Free) para evitar la recuperación de
  VMs inactivas; alerta de presupuesto a 1 €.
- **Cloudflare** para todo lo demás, en plan gratuito:
  - **Pages**: la app web (wasm) con cabeceras COOP/COEP.
  - **R2**: backup continuo de SQLite con **Litestream**.
  - **DNS + Tunnel** (`cloudflared` en la VM): expone el API (HTTPS y WebSocket) sin abrir puertos en Oracle y con
    TLS gestionado. Requiere un dominio en Cloudflare (~10 €/año); sin dominio, fallback a Caddy + Let's Encrypt
    sobre un subdominio gratuito (DuckDNS).
- Plan B de hosting si Oracle falla (sin capacidad o cuenta cerrada): la misma imagen en Fly.io (~4 $/mes),
  restaurando desde R2.

## Consequences

- Un solo lenguaje y las mismas reglas en cliente y servidor; el cliente Ktor ya existe en la plantilla.
- Hay que operar un proceso (mitigado con Docker, healthcheck y runbook).
- Escala de sobra para el caso de uso; no es multi-región ni de alta disponibilidad (aceptado).
- Si el coste debe ser 0 € y Oracle no da capacidad: sustituir por Cloudflare Workers + Durable Objects con un
  ADR nuevo (implica backend en TypeScript/Kotlin-JS).
