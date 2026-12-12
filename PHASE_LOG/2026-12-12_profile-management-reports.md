---
date: 2026-12-12
title: Online profile management and reports — hard erasure, club admins rename, closed reasons
---

# Online profile management and reports — hard erasure, club admins rename, closed reasons

**What changed:** the server side of plan 5.4's profile management and reports. `Profiles` (`ProfileRoutes.kt`)
adds a child, renames, changes an avatar, puts a child in or out of a club, erases a child or the whole family,
and stores reports (migration `5.sqm`, table `report`). The admin CLI lists and resolves reports. The app reaches
them through `ProfilesApi` and `ChallengesApi.report`.

**Constraints introduced:**
- **Erasing is a real `DELETE`**, not the soft `deleted_at`: everything about the profile hangs from it with
  `ON DELETE CASCADE` (sessions, memberships, challenges, games with their moves and reactions, blocks, reports).
  The opponent loses that game from their history too; the right to erasure wins. Erasing the family deletes the
  account row the same way. Only the child's own adult (or the administrator) erases.
- **Club admins rename, they do not erase.** An admin may rename a child of their club (a nickname that slipped
  past the filter) and take a *child* out of the club (never another adult); changing the avatar or erasing stays
  with the family. Whether the caller is the admin is asked inside the transaction.
- **An admin's removal sticks** (`club_removal`): the family cannot put the child back through a sibling's
  membership; a new invitation from the club can. Leaving a club cancels pending challenges with anyone the child
  no longer shares a club or family with.
- **A child joins only clubs the family is already in** (through an invitation first). Taking a child out needs no
  clean-up: pending challenges are listed only while the two share a club or family.
- **Reports name a profile the reporter can see** (a child: their circle; an adult: their children and their
  clubs' children) or has played, even after either left the club, with a reason from `ReportReasons` (no free
  text), at most 10 a day per profile. Only a game between the two is attached; any other id is dropped. Nobody but the administrator reads reports.
- **CORS allows `PATCH`** (renaming from the web app).
