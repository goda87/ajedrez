# Roadmap

Fases incrementales: **cada fase deja una app usable**. El online llega tarde a propósito: padre e hijo pueden
disfrutar la app desde la fase 1 sin servidor ni coste.

| Fase | Entregable | Plan | Estado |
|---|---|---|---|
| 0 | Proyecto creado desde `template_cmp`, documentación, ADRs | — | ✅ 2026-12-08 |
| 1 | **Núcleo de ajedrez + tablero + partida local** (padre vs hijo en un dispositivo) | [`plans/01-nucleo-y-partida-local.md`](plans/01-nucleo-y-partida-local.md) | ✅ 2026-12-08 (falta icono) |
| 2 | **Bots por niveles** (Stockfish + bots propios para principiantes) | [`plans/02-bots.md`](plans/02-bots.md) | ✅ 2026-12-10 (faltan nombres y dibujos definitivos) |
| 3 | **Entrenador**: pistas, avisos, revisión de partida con explicaciones | [`plans/03-entrenador.md`](plans/03-entrenador.md) | ✅ 2026-12-10 (falta ajustar umbrales con partidas reales) |
| 4 | **Puzzles y lecciones** | [`plans/04-puzzles-y-lecciones.md`](plans/04-puzzles-y-lecciones.md) | ✅ 2026-12-10 |
| 5 | **Backend + online cerrado** (clubs, invitaciones, partidas por turnos y en vivo) | [`plans/05-online.md`](plans/05-online.md) | ⏳ |
| 5b | **Backend alternativo en Cloudflare Workers + Durable Objects** (0 €, UE, mismo API; Ktor se conserva) | [`plans/05b-backend-cloudflare.md`](plans/05b-backend-cloudflare.md) | ✅ 2026-12-13 en local (falta desplegar con la cuenta del propietario) |
| 6 | **Distribución** a la clase (web, Android, iOS opcional) | [`plans/06-distribucion.md`](plans/06-distribucion.md) | ⏳ |
| 7 | Opcionales: Maia (bots humanos), explicaciones con LLM, notificaciones push, email del colegio | [`plans/07-opcionales.md`](plans/07-opcionales.md) | 💤 |

## Dependencias entre fases

```
1 Núcleo ──▶ 2 Bots ──▶ 3 Entrenador ──▶ 4 Puzzles
   │                                       
   └──────────────▶ 5 Online ──▶ 6 Distribución ──▶ 7 Opcionales
```

La fase 5 solo depende de la 1 (reglas + tablero). Si el interés por jugar con los compañeros aparece pronto, puede
adelantarse a la 3–4.

## Decisiones del propietario

| Decisión | Resultado | Registro |
|---|---|---|
| Backend y hosting | Ktor + SQLite en **Oracle Cloud Always Free** + **Cloudflare** (Pages, R2, DNS/Tunnel) | ADR-0007 ✅ |
| Licencia | **GPL-3.0-or-later**, repo público <https://github.com/goda87/ajedrez> | ADR-0006 ✅ |
| iOS | **App nativa KMP** (TestFlight/App Store; la cuota de Apple se comparte con otras apps) | `plans/06-distribucion.md` ✅ |
| Modo "solo offline" con control parental | Sí; online **desactivado por defecto** y protegido con PIN parental | ADR-0008 ✅ |

### Aún pendientes

| Decisión | Dónde | Bloquea |
|---|---|---|
| ¿Comprar dominio en Cloudflare (~10 €/año) para usar Tunnel, o DuckDNS + Caddy? | ADR-0007 | Fase 5.5 |
| Oracle sin capacidad (A1 y E2.1.Micro, 2026-12-13): ¿Workers + DO (ADR-0009) como host por defecto? El PITR de 30 días de los DO no se puede acortar: ¿se acepta frente a las copias ≤ 7 días de `SAFETY_PRIVACY.md`? | `plans/05b-backend-cloudflare.md`, ADR-0009 | Fase 5.5 |
| ¿Permitir entrada por email del colegio? (requiere probar si llega correo externo) | `SAFETY_PRIVACY.md` | Fase 7 |
| Nombre definitivo, icono y personajes de los bots | `PRODUCT.md` | Fase 2 (estético) |
