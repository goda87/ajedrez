# Seguridad infantil y privacidad

> Los usuarios son **menores**. Estas reglas son requisitos de producto, no sugerencias. Cualquier cambio que las
> relaje necesita un ADR nuevo y la aprobación explícita del propietario.

## Principios

1. **Círculo cerrado.** Nadie entra sin invitación de un adulto. Nadie ve a nadie con quien no comparta un club.
2. **Mínimos datos.** Apodo + avatar. Nada de nombre real, fecha de nacimiento, foto, ubicación ni contactos.
3. **El adulto decide.** Un padre/madre canjea la invitación y presta el consentimiento (en España, menores de 14
   años necesitan consentimiento parental — LOPDGDD art. 7).
4. **Sin comunicación libre.** Solo reacciones predefinidas. Nada de texto libre, imágenes, voz ni enlaces.
5. **Sin terceros.** Ni publicidad, ni SDKs de analítica/crash de terceros, ni compras.
6. **Datos en la UE**, cifrados en tránsito (TLS) y borrables bajo petición.
7. **Offline por defecto.** El online está desactivado hasta que un adulto lo activa con su PIN/contraseña
   parental; restablecer el PIN vuelve a offline y desvincula el dispositivo (ADR-0008).

## Modelo de acceso

```
Admin (propietario) ──crea──▶ Club "4ºB" ──genera──▶ Invitación (código/QR, caduca, N usos)
                                                       │
Padre/madre ──canjea invitación + acepta términos──────┘
     │
     └─▶ Cuenta familiar ──crea──▶ Perfil(es) de niño (apodo + avatar)
                              └──▶ Vincula dispositivos (código de 6 dígitos, 10 min)
```

### Vías de entrada

| Vía | Cómo | Estado |
|---|---|---|
| **Invitación** (principal) | Código tipo `TORRE-7KQ2` o QR. Caducidad (p. ej. 14 días), nº máximo de usos, revocable. Se reparte por el grupo de WhatsApp de padres o impreso | MVP |
| **Email del colegio** (opcional por club) | El club tiene una lista de dominios permitidos (`@colegio.es`). Se envía un **código OTP** a ese email; si se verifica, entra en ese club | Fase posterior |
| **Amigo cercano** | Un adulto miembro (o el admin) genera una invitación de 1 uso a un club "Amigos de X" | MVP (es una invitación normal) |

**Por qué no "Iniciar sesión con Google" con la cuenta del colegio:** en Google Workspace for Education, las
cuentas marcadas como menores de 18 tienen bloqueadas por defecto las apps de terceros no configuradas por el
administrador del centro (`Access blocked: Your institution's admin needs to review…`). Depender de que el colegio
apruebe la app es frágil. El OTP por email evita OAuth, pero **muchos colegios también restringen el correo
externo entrante** a las cuentas de alumnos → **probar con una cuenta real antes de implementarlo**.

### Sesiones

- El servidor emite un **token de dispositivo** (aleatorio, 256 bits, guardado hasheado) ligado a un perfil.
- El token se guarda en almacenamiento seguro de la plataforma (Keystore/Keychain; `localStorage` en web,
  asumiendo el riesgo).
- El adulto ve los dispositivos vinculados y puede revocarlos.

## Reglas de autorización (servidor)

- Toda consulta de usuarios/partidas se filtra por **clubs compartidos**. No existe endpoint de búsqueda global.
- Un reto solo puede enviarse a alguien con quien se comparte club y que no te ha bloqueado.
- Las jugadas se **validan en servidor** con `libs/chess` (no se confía en el cliente).
- Rate limiting por token e IP en canje de invitaciones y OTP.
- Roles: `OWNER` (admin global), `CLUB_ADMIN`, `PARENT`, `CHILD`. Solo `OWNER`/`CLUB_ADMIN` generan invitaciones
  de club y expulsan.

## Moderación

- **Bloquear** (inmediato, unilateral) y **reportar** (notifica al admin) en cualquier perfil o partida.
- El admin puede expulsar de un club y revocar todas las sesiones de un perfil.
- Apodos: lista de palabras prohibidas + aprobación del adulto; el admin puede renombrar.
- Reacciones predefinidas, configurables solo por el admin.

## Datos que guardamos

| Dato | Para qué | Retención |
|---|---|---|
| Email del adulto (o hash, si no se usa OTP) | Recuperación de cuenta, avisos | Mientras exista la cuenta |
| Apodo, avatar (id de un catálogo cerrado) | Mostrar en el club | Mientras exista el perfil |
| Partidas (PGN, fechas, jugadores) | Historial, revisión | Mientras exista el perfil; borrables |
| Tokens de dispositivo (hash) | Sesión | Hasta revocación / 180 días sin uso |
| Logs de servidor | Depuración | 14 días, sin IPs completas |
| Copias de seguridad (R2, UE) | Restaurar si se pierde el servidor | 7 días como mucho: lo borrado sale de ellas en ese plazo |

Las partidas offline y contra bots **no salen del dispositivo**.

## Pendiente antes de abrir a otras familias

- [ ] Texto de **política de privacidad** y **términos** en lenguaje sencillo (página estática en la web).
- [x] Pantalla de consentimiento parental al canjear la invitación (Ajustes › Cuenta online).
- [x] Procedimiento de borrado de cuenta: desde la app y por email al admin (`docs/runbooks/backend.md`, sección 6).
- [ ] Confirmar región UE del hosting y del backup.
- [x] Revisión de seguridad del servidor (`/security-review`) antes del primer despliegue público (2026-12-12).
