# Fase 6 — Distribución a la clase

**Objetivo:** que cualquier familia invitada pueda instalar o abrir la app en 2 minutos, sin coste para nadie.

## Canales

| Canal | Coste | Cómo | Prioridad |
|---|---|---|---|
| **Web (wasm)** en Cloudflare Pages | 0 € | `./gradlew :apps:web-app:wasmJsBrowserDistribution` → subir a Pages (GitHub Action). Stockfish web es la build *lite single-threaded*: no necesita SharedArrayBuffer ni cabeceras COOP/COEP. PWA instalable (manifest + icono) | **1** — funciona en cualquier tablet/PC/móvil moderno |
| **Android** APK firmado | 0 € | Release firmado con keystore (fuera del repo) descargable desde la web; o Play Console "prueba cerrada" (25 $ una vez) para actualizaciones automáticas | 2 |
| **Desktop** | 0 € | `packageDistributionForCurrentOS` para el PC de casa | 3 |
| **iOS** app nativa KMP | 99 $/año (cuenta compartida con otras apps del propietario) | TestFlight para las familias (hasta 10.000 testers externos, builds caducan a los 90 días) y, cuando esté estable, App Store | **1** junto con la web |

Notas:
- Safari en iOS soporta WasmGC desde iOS 18.2; la web sigue siendo útil para quien no quiera instalar nada.
- App Store: si se publica en la categoría **Niños**, Apple exige *parental gate* antes de enlaces externos y
  ajustes sensibles — lo cubre el control parental (ADR-0008). Revisar también las guías de privacidad infantil
  (sin analítica de terceros: ya es requisito nuestro).
- GPL-3 (Stockfish): publicar el código fuente (repo público o enlace en "Créditos") al distribuir binarios
  (ADR-0006). La compatibilidad GPL con App Store es discutida; si se publica en iOS, revisar antes.

## Tareas
- [ ] iOS: `TEAM_ID` en `Config.xcconfig` (fuera del repo si se considera sensible), iconos, `PrivacyInfo.xcprivacy`,
      build en Xcode Cloud o Mac local, subida a TestFlight.
- [ ] GitHub Actions: `run_pr_checks.sh` en PRs; despliegue web a Cloudflare Pages en `main`; build de APK release
      como artefacto en tags `v*`.
- [ ] Versionado: `APP_VERSION_NAME`/`APP_VERSION_CODE` en `gradle.properties`, tag `vX.Y.Z`.
- [ ] Página de bienvenida para familias: qué es, cómo entrar con la invitación, privacidad, contacto.
- [ ] Guía de una página (PDF/imagen) para el grupo de padres con el QR.
- [ ] Prueba con 2–3 familias antes de abrir a toda la clase.

## Criterios de aceptación
- Una familia nueva entra solo con el enlace + código de invitación, sin ayuda.
