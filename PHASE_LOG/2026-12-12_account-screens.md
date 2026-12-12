---
date: 2026-12-12
title: Account screens — online children are the device's players, behind the parental gate
---

# Account screens — online children are the device's players, behind the parental gate

**What changed:** `features/account` (plan 5.4): "Cuenta online" in Ajustes, redeeming an invitation, linking a
device, and managing the family's online profiles, clubs and devices.

**Constraints introduced:**
- **The whole account sits behind `ParentalGate`** (`UnlockReason.ONLINE_ACCOUNT`), and its `SettingsLink` exists
  only while the device is not "solo offline" (`SettingsLink.requiresOnline`). One `AccountLock` covers the
  account, redeem and link screens and **locks again as soon as none of them is on screen** (another tab, the
  device handed to a child); each of them, restored after the app was killed, asks for the PIN itself.
- **Deleting a player on the device unlinks their online child** (`UnlinkDeletedPlayers`, a `ProfileDataOwner`);
  the online profile stays until the adult erases it.
- **Online children come from the device's players.** Redeeming or adding a child sends a local player's nickname
  and picture (`PlayerProfile.avatarId`, the catalogue id the server uses) and links the new online child to that
  player at once. A linked device matches the children it brings to players by nickname; the adult links the rest
  by hand. There is no separate "online profile" form.
- **Adding a child from a device gives that device the child's session** (`POST /v1/family/children` answers with
  a `SessionGrant`), so they can play there straight away; other devices get it through a link code.
- **A children-only device does not manage the account**: it shows its children and can sign out; everything else
  needs the adult's session.
- **"He olvidado el PIN" forgets the online sessions on the device** (`ForgetSessionsOnParentalReset`, in
  libs/api-client). The gate is
  closed by then, so nothing is revoked on the server; the adult revokes from another device.
- **Terms consent shows `Terms.CURRENT_VERSION`** from libs/api-contract; the text itself is still pending
  (`docs/SAFETY_PRIVACY.md`).
- `PieceAvatar` (libs/chessboard) draws any catalogue avatar id; local profiles use it too.
