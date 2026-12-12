package com.goda87.ajedrez.api

/** A profile's role on the whole server (docs/SAFETY_PRIVACY.md). Stored by name. */
public enum class Role {
    /** The administrator: creates clubs and invitations, can act in any club. */
    OWNER,
    PARENT,
    CHILD,
}

/** A profile's role inside one club. */
public enum class ClubRole {
    /** Generates the club's invitations and removes members. */
    CLUB_ADMIN,
    MEMBER,
}
