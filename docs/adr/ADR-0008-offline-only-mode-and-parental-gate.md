# ADR-0008 — Modo "solo offline" por defecto y control parental con PIN/contraseña

- **Status:** Accepted
- **Date:** 2026-12-08

## Context

Algunas familias no querrán que su hijo tenga ninguna conexión con otros niños, por cerrado que sea el club. La app
debe poder usarse al 100 % sin red (partida local, bots, entrenador, puzzles) y la decisión de activar el online
tiene que ser del adulto, no del niño. Además, la App Store (categoría Niños) exige un *parental gate* antes de
enlaces externos y ajustes sensibles.

## Decision

- **Ajuste "Solo offline", activado por defecto** en una instalación nueva. Con él activo:
  - Las pestañas y pantallas online **no se muestran** (los `TopLevelDestination` llevan `requiresOnline`; la
    navegación los filtra).
  - **`libs/api-client` rechaza toda petición y cierra el WebSocket** a través de un `OnlineAccessGate` inyectado.
    La protección no depende de esconder botones: ningún código puede llegar al backend.
  - Los motores, puzzles y lecciones nunca usan red (ya era así).
- **Control parental** (`libs/parental`, Kotlin puro + almacenamiento local):
  - Al intentar desactivar "Solo offline" por primera vez, el adulto crea un **PIN (≥ 4 dígitos) o contraseña**.
  - Se guarda solo un hash **PBKDF2-HMAC-SHA256** con sal aleatoria (librería KMP con soporte wasm, p. ej.
    `dev.whyoleg.cryptography`, que usa WebCrypto en web). Iteraciones ajustadas para ~200 ms en el dispositivo
    más lento (wasm).
  - Bloqueo progresivo tras 5 intentos fallidos (30 s, 2 min, 10 min, 1 h…).
  - Piden el PIN: desactivar/activar "Solo offline", gestión de cuenta/club/dispositivos, cambiar el PIN,
    borrar datos, y **abrir enlaces externos** (código fuente, privacidad).
  - **"He olvidado el PIN"** → restablecer borra el PIN **y la sesión online** del dispositivo y vuelve a "Solo
    offline". Como restablecer solo hace la app más restrictiva, el niño no gana nada: volver a jugar online exige
    que el adulto vincule el dispositivo de nuevo desde su cuenta (código de vinculación o invitación).
- El servidor no conoce el PIN. (Opcional, fase posterior: el adulto también puede desactivar el online de un perfil
  desde su cuenta, aplicado en servidor.)

## Consequences

- La app es plenamente útil sin backend; el online es una capa opcional que se puede desactivar sin efectos
  laterales.
- `libs/navigation` gana un flag en `TopLevelDestination` y `libs/api-client` depende del gate: ningún feature
  online puede saltárselo usando su propio `HttpClient`.
- Un PIN local no resiste a un atacante con acceso root/devtools; es un control familiar, no criptografía fuerte
  (aceptado). La seguridad real del online sigue estando en el servidor (`docs/SAFETY_PRIVACY.md`).
- Prohibido: añadir llamadas de red fuera de `libs/api-client`, o activar el online por defecto.
