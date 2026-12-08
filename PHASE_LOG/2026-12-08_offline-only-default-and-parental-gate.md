---
date: 2026-12-08
title: Offline-only by default, parental PIN gates online, public GPL repo, Oracle + Cloudflare hosting
---

# Offline-only by default, parental PIN gates online, public GPL repo, Oracle + Cloudflare hosting

**What changed:** Owner decisions recorded: ADR-0006 accepted (GPL-3.0-or-later, public repo, `LICENSE` added),
ADR-0007 accepted (Ktor + SQLite on Oracle Cloud Always Free; Cloudflare Pages, R2 and DNS/Tunnel), native iOS app
in scope, and new ADR-0008 (offline-only mode on by default, parental PIN/password).

**Why:** The owner wants worried parents to be able to keep the app fully offline, controlled by an adult; the
code can be public; hosting must cost ~0 €.

**Constraints introduced:**
- Online is off on a fresh install; only a parental PIN turns it on. Resetting a forgotten PIN returns to offline
  and drops the device session (ADR-0008).
- All backend traffic goes through `libs/api-client`, which enforces `OnlineAccessGate`; online tabs declare
  `requiresOnline`.
- Public repository: no secrets or real children's data in git, ever.
