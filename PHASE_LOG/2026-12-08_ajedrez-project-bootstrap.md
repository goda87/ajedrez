---
date: 2026-12-08
title: Ajedrez bootstrapped from template_cmp, product docs and plans added
---

# Ajedrez bootstrapped from template_cmp, product docs and plans added

**What changed:** Project created from `goda87/template_cmp` and renamed with `scripts/rename_project.sh
com.goda87.ajedrez "Ajedrez"`. Added product, research, safety/privacy, roadmap and per-phase plans under `docs/`,
plus ADR-0005 (chess rules module), ADR-0006 (engine abstraction + GPL), ADR-0007 (Ktor + SQLite backend) — all
three *Proposed*. No code changes beyond the rename; `features/home` is still the template sample.

**Why:** Plan an offline-first chess app (local play, bots, coach, puzzles) with a later closed online mode for a
school class, at near-zero cost.

**Constraints introduced:**
- Child safety rules in `docs/SAFETY_PRIVACY.md` are product requirements: no open discovery, no free-text chat,
  no third-party analytics/ads, minimal personal data. Relaxing any of them needs a new ADR.
- Chess rules live only in `libs/chess` (pure Kotlin, shared with the server); external chess library types must
  not leak outside it (ADR-0005).
- Engines are consumed only through `ChessEngine` (ADR-0006).
- Online features must work on wasmJs too: no client SDK that lacks a wasm target (ADR-0007).
