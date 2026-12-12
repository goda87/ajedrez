---
date: 2026-12-12
title: API contract and client — shared DTOs, tokens in SecureStore, reconnecting event stream
---

# API contract and client — shared DTOs, tokens in SecureStore, reconnecting event stream

**What changed:** the first part of plan 5.4. `libs/api-contract` holds the DTOs, `ServerEvent`, `Role`/`ClubRole`
and `ErrorCodes` that used to live in `server/`; the server and the app both depend on it. `libs/api-client` gains
one API class per area (`AccountApi`, `FamilyAdminApi`, `ChallengesApi`, `GamesApi`), `OnlineSessions` and
`OnlineEvents`. `libs/storage` gains `SecureStore`, which every shell provides.

**Constraints introduced:**
- **One contract.** A DTO the app and the server exchange lives in `libs/api-contract`, never in either side.
  The module depends on kotlinx-serialization only. Paths stay in the API classes and the server's routes.
- **Tokens only in `SecureStore`.** It is a different type from `KeyValueStore` on purpose. Android encrypts with a
  Keystore key (a value that no longer decrypts reads as absent: link the device again); iOS uses the Keychain
  (`AfterFirstUnlockThisDeviceOnly`); desktop, a `rw-------` file; web, `localStorage` under its own prefix, as
  browsers offer nothing better — tokens are per device and revocable.
- **A device holds several sessions**: the family adult's and one per child, each linked to at most one local
  profile (`OnlineSessions.link`). Every API call takes the token of the profile it acts as.
- **Errors are codes.** A refusal is `ApiException(status, code)`; screens map codes to their own strings and never
  show what the server sent. `isUnauthorized` means the session is gone.
- **The event stream reconnects by itself**: 1 s doubling to 30 s, ±20 % jitter, reset once a connection reaches
  `ready`. A 401 ends it with `OnlineSignal.SessionEnded`; closing the online gate ends it quietly. Unknown event
  types are skipped, so an older app keeps working against a newer server.
- **iOS wipes the Keychain store on a fresh install** (`KeychainStore.forThisInstall`): Keychain items outlive the
  app and the PIN does not, so reinstalling must not keep the family's sessions behind a new PIN.
- **Secure stores never half-write**: the Keychain updates in place and fails loudly; the desktop file is
  owner-only from its creation and replaced atomically; a broken Android Keystore key is replaced.
- **A PIN reset forgets the sessions from `libs/api-client` itself** (`ForgetSessionsOnParentalReset`), whatever
  screens exist.
- **The event stream lives inside the online gate**, waits included: closing the gate ends it at once. A 1008 close
  (session revoked) ends it like a 401.
- **HTTP logging never prints bodies** (they carry tokens), hides `Authorization` in any case, and masks
  `ticket=` in URLs; error messages keep the path only.
- **`APP_API_BASE_URL` defaults to a local server.** Real environments pass it with `-P` or
  `~/.gradle/gradle.properties`, never in the repo. Debug Android builds may use plain HTTP to localhost only.
