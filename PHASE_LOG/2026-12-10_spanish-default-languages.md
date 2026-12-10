# Spanish by default, plus English and Catalan, following the device's language

**Date:** 2026-12-10

## Decisions

- The owner's decision: the app is in **Spanish by default** and also speaks **English** and **Catalan**. There is
  **no language selector**: the device's language decides.
- Compose resources:
  - `values/` holds Spanish, so any other device language falls back to it.
  - `values-en/` holds English (it used to be the default) and `values-ca/` holds Catalan.
  - The old `values-es/` is gone.
- Platforms:
  - **iOS** declares `CFBundleDevelopmentRegion = es` and `CFBundleLocalizations = es, en, ca`. iOS only hands an
    app the languages it lists, and the development region for any other.
  - The **web** page says `lang="es"`.
  - **Android and desktop** need nothing: Compose resources read the system locale.
- **Notation follows the language.** `localizedSan` (libs/chessboard) swaps the SAN piece letters for those in
  `board_san_pieces`, in the order K Q R B N:
  - Spanish and Catalan: `RDTAC`, so "Cf3", "Dxf7#", "e8=D";
  - English: `KQRBN`.
  - Only what is shown changes. `Game`, the archive, PGN and the engine keep the standard English letters.
- Bot names stay the same in every language; their phrases are translated.

## Constraints

- Every string goes in `values/`, `values-en/` and `values-ca/` with the same keys. `run_pr_checks.sh` fails
  otherwise.
- SAN shown to people goes through `localizedSan`; SAN stored or exported never does.
- Tests that compare displayed text build the expected text from resources (`getString`, `LocalizedSan.of(san)`),
  never from literals. The CI runs with an English locale, a developer machine may be in Spanish.
