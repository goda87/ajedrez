# Fase 7 — Opcionales

Ideas con valor pero no imprescindibles. Cada una se convierte en un plan propio cuando se decida abordarla.

## Bots "humanos" con Maia
- Ejecutar Maia (ONNX) con ONNX Runtime (Android/iOS/JVM) y ONNX Runtime Web (wasm).
- Implementar codificación tablero→tensor y política→jugada según el modelo elegido (Maia-1 1100–1900, Maia-2/3
  condicionado por Elo).
- Riesgos: tamaño del modelo, rendimiento en wasm, licencia de pesos (ver `research/motores-ajedrez.md`).

## Explicaciones del entrenador con LLM
- Endpoint en `:server` que recibe **solo** `{fen, jugada, mejor jugada, motivos detectados, nivel}` y devuelve una
  explicación de 1–3 frases para un niño. Sin datos personales; sin texto del usuario.
- Modelo pequeño y barato (p. ej. Claude Haiku) con caché por `(fen, jugada)`, límite de gasto mensual y
  desactivado por defecto. Las plantillas de la fase 3 siguen siendo el fallback.
- Requiere clave de API en el servidor (nunca en la app).

## Notificaciones push ("¡Te toca!")
- Firebase Cloud Messaging (gratuito; en iOS necesita cuenta de Apple Developer y APNs). Web Push para la PWA.
- El servidor envía solo "Tienes una jugada pendiente" — sin nombres.

## Entrada por email del colegio
- Lista de dominios por club + OTP por email (Resend/Brevo). Antes: verificar que el correo del colegio **recibe**
  emails externos (ver `SAFETY_PRIVACY.md`).

## Otros
- Escaneo de QR para invitaciones en móvil.
- Torneos internos de club (todos contra todos, por turnos).
- Modo "jugar contra papá a distancia" con pistas solo para el niño.
- Temas de tablero/piezas desbloqueables con estrellas.
