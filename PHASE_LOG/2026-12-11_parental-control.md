---
date: 2026-12-11
title: Parental PIN, "solo offline" and the only way to the backend
---

# Parental PIN, "solo offline" and the only way to the backend

**What changed:** plan 5.0 (ADR-0008) landed before any online code.

- **`libs/parental`:**
  - `ParentalPin` keeps a PBKDF2-HMAC-SHA256 hash with a random salt. `Pbkdf2.kt` is plain Kotlin, the same on every target.
  - After 5 wrong tries the gate locks: 30 s, then 2 min, 10 min and 1 h.
  - Checks are serialised so that quick taps are all counted.
  - `OnlineAccess` / `OnlineAccessGate` is "Solo offline" and is closed on a new install.
  - `ParentalGate` (`ParentalGateController`) is drawn app-wide by `ParentalGateHost`, an `AppGate` with order -100.
- **`libs/api-client`:**
  - `ApiClient.http` refuses every request while the gate is closed.
  - `ApiClient.whileOnline { }` cancels what runs inside it when the gate closes.
- **Settings:** a "Control parental" section with the "Solo offline" switch and create/change PIN.
- **Credits:** the source-code link opens through the gate.

**Why:** ADR-0008. The family decides whether the app talks to anyone, and closing the gate must work even if a screen forgets to hide a button.

**Constraints introduced:**
- **Network calls:**
  - Every network call to the backend goes through `ApiClient`.
  - No feature builds its own `HttpClient`, and none uses `libs/network` directly for the backend.
- **Long-lived connections:**
  - The events WebSocket, and any other long-lived connection, must run inside `ApiClient.whileOnline`.
  - The request plugin only stops new requests, so a connection opened outside `whileOnline` would survive the gate closing.
- **External links:** a screen opens a link outside the app only through `rememberExternalLinkOpener(gate)`, or `ParentalGate.openExternalLink`. `LocalUriHandler` is not used directly.
- **Adult-only actions:** every action meant only for adults calls `ParentalGate.requestUnlock(reason)` and acts only on `true`. A new reason is a new `UnlockReason` value, with its title and explanation in es/en/ca.
- **Resetting a forgotten PIN:**
  - Reset clears the PIN, closes the gate and calls every `ParentalResetListener`.
  - An online feature that keeps a session contributes a listener that signs the device out.
- **Device-wide data:** the PIN, the lock-out and "Solo offline" are device-wide. They live under `parental.*` keys, are never per profile and never go through `scopedKey`.
- **Online tabs:** a `TopLevelDestination` with `requiresOnline = true` is hidden while the gate is closed. It must never be the start destination.
- **Dialog location:** the PIN dialog lives in `libs/parental`, not in `designsystem` as the plan first said, because it needs the controller.

**Verified:**
- `libs/parental` tests cover hash and verification, the lock-out with a fake clock, quick taps, create/change/forget, and the gate closed on a new install.
- `ApiClientTest` covers no request while closed, connections cancelled when the gate closes, and nothing started while offline.
- `SettingsViewModelTest` covers a child who cancels and changes nothing.
- A credits UI test checks that the source-code link calls the opener.
