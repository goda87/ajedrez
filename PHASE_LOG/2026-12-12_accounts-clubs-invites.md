---
date: 2026-12-12
title: Accounts, clubs and invitations — family accounts, consent, link codes and the circle rule
---

# Accounts, clubs and invitations — family accounts, consent, link codes and the circle rule

**What changed:** plan 5.2 added, on the server only (the screens are plan 5.4):
- Migration `2.sqm`: `invite`, `consent`, `link_code`, `link_code_profile`.
- `Invites`: create, list, revoke, and redeem with parental consent.
- `DeviceLinks`: 6-digit codes that sign another device in as some of the family's profiles.
- `Policies.kt`: nickname filter, avatar catalogue, terms version, platforms.
- Routes for invitations, clubs, family and devices (`AccountRoutes.kt`).
- `AdminCli`: the same binary with arguments creates clubs and invitations.

**Constraints introduced:**
- **A family is an account; clubs are per profile.** Redeeming an invitation without a token creates the account,
  its adult (`PARENT`, empty nickname, never listed to anyone) and the chosen children, and hands this device a
  session for each. The family's adult, signed in, redeems further invitations to bring children it already has
  and new ones; a child's session cannot redeem. A token that does not check out on redeem is refused (401), never
  treated as anonymous: that would start a second family.
- **One use is one family**, however many children it brings. The use is taken with a conditional `UPDATE`
  checked by its row count, inside the redeem transaction, so two families cannot both take the last one.
- **Consent is a row per redeem** (`consent`: account, terms version, invitation, time). Redeeming requires
  `parentalConsent = true` and `termsVersion == Terms.CURRENT_VERSION`; bump the version when the text changes.
- **Codes are stored hashed** (invitations and link codes, SHA-256 of the normalized code), shown once.
  Invitation codes are a chess word plus 5 characters from a 32-symbol alphabet without 0/O/1/I (~2.7·10⁸
  combinations), typed in any case, with or without the hyphen, and with the accents a keyboard adds (`peón`).
  Link codes are 6 digits, last 10 minutes, are deleted when used, and are kept unique among live ones; a family
  has one live code at a time (asking for a new one ends the last), so codes cannot pile up. Both go through `codeEntry` (10 tries a minute per
  address).
- **All invalid invitations look alike** (`invite_invalid`, 404): unknown, expired, revoked and used up.
- **The circle:**
  - Club members are listed only to the club (a child: themselves in it; an adult: one of their children in it, or
    themselves as the adult who runs it), and the condition is in the `membersVisibleTo` query, not only in the
    route. Only children are listed.
  - A child sees their own clubs and their siblings, not their siblings' clubs, nor the adult.
  - Who may play whom is the `mayPlay` query: two different live children who are siblings or share a club. Plan
    5.3 must ask it for every challenge, and add blocks to it.
- **Club roles:** an adult who runs a club is a member row of their own (usually `CLUB_ADMIN`). Any other adult
  reaches their children's clubs as `MEMBER`, never as admin.
- **Nicknames:** 1–16 characters (as local profiles), letters, digits, space and `_.-`; at most 3 digits in all
  (years and phone numbers, however spaced); not matching `resources/blocked-nicknames.txt` after folding case, accents and digits used as
  letters. Plain words there match whole words (and the nickname with separators removed); `~` words match
  anywhere. Siblings need different nicknames. At most 8 children per account.
- **Avatars** are `<piece>-<color>` from the same sets as the local profiles. These DTOs and catalogues move to
  `libs/api-contract` with the client (5.4).
- **Read-then-write transactions use `writeTransaction`** (`Databases.kt`), never `transactionWithResult`.
  SQLDelight opens transactions with a plain deferred `BEGIN`, and the `transaction_mode` connection property does
  not change that. A deferred transaction that reads and then writes cannot wait for a concurrent writer: SQLite
  aborts it with `SQLITE_BUSY` at once, ignoring the busy timeout. `writeTransaction` first runs a write that
  changes nothing (`Lock.sq`), which takes the write lock before any read, and waiting for it honours the busy
  timeout. `ConcurrencyTest` races 8 threads on a file database and fails without it. Plan 5.3 (moves) must use it.
- **Lists of people filter in SQL** for every role: a child's clubs (`clubsOfProfile`) and family
  (`childrenOfAccount`) have their own queries.
- **Errors** are thrown as `ApiProblem(status, code)` and answered by StatusPages; validation problems are 422 with
  a specific code.

**Pending:**
- The terms and privacy text (`docs/SAFETY_PRIVACY.md`, "Pendiente antes de abrir a otras familias").
- Renaming a child by the club admin, and erasing a profile with its data, come with the profile screens (5.4).
- Blocks, in `mayPlay`, with challenges (5.3).

**Verified:** `./gradlew :server:test`, 53 tests:
- redeem, consent, invalid invitations, the last use, existing children, nickname and avatar checks;
- members, clubs, family and `mayPlay`;
- link codes, devices and sign-out;
- the admin CLI;
- upgrading a database created by phase 5.1;
- racing redeems and link codes on a file database.

The CLI also ran against a file database (`server/build/install/server/bin/server club create …`).
