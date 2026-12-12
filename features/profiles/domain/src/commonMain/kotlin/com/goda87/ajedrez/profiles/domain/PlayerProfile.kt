package com.goda87.ajedrez.profiles.domain

/** Stable, opaque id of a profile. Per-profile data is stored under it (see [scopedKey]). */
public data class ProfileId(val value: String)

/**
 * Someone who plays on this device. Only a nickname and a picture from a closed catalog: no real name, age or
 * photo (`docs/SAFETY_PRIVACY.md`).
 */
public data class PlayerProfile(
    val id: ProfileId,
    val nickname: String,
    val avatar: ProfileAvatar,
    val color: ProfileColor,
    val kind: ProfileKind,
) {
    val draft: ProfileDraft get() = ProfileDraft(nickname, avatar, color, kind)

    /** The picture as the server and the avatar catalogue name it: `knight-red`. */
    val avatarId: String get() = "${avatar.name.lowercase()}-${color.name.lowercase()}"
}

/** A profile being created or edited. */
public data class ProfileDraft(
    val nickname: String = "",
    val avatar: ProfileAvatar = ProfileAvatar.KNIGHT,
    val color: ProfileColor = ProfileColor.BLUE,
    val kind: ProfileKind = ProfileKind.CHILD,
)

/** Adults get the same app; the kind will decide defaults such as coach help (phase 3). */
public enum class ProfileKind { CHILD, ADULT }

/** The piece drawn on the avatar. Persisted by name: never rename an entry. */
public enum class ProfileAvatar { KNIGHT, ROOK, BISHOP, QUEEN, KING, PAWN }

/** The avatar's background. Persisted by name: never rename an entry. */
public enum class ProfileColor { RED, ORANGE, YELLOW, GREEN, BLUE, PURPLE }

/** Key under which a feature keeps [key] for this profile; `null` is data saved before profiles existed. */
public fun ProfileId?.scopedKey(key: String): String = if (this == null) key else "profile.$value.$key"
