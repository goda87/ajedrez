package com.goda87.ajedrez.account.domain

import kotlinx.coroutines.flow.Flow

/** What this device holds of the family's online account (plan 5.4). */
public sealed interface AccountStatus {
    /** No session: the device has not redeemed an invitation nor been linked. */
    public data object NotJoined : AccountStatus

    /**
     * Some sessions. [adultHere]: the family's adult is signed in on this device, so profiles and devices can be
     * managed from it; a device linked only for children can just play and sign out.
     */
    public data class Joined(val adultHere: Boolean, val children: List<OnlineChild>) : AccountStatus
}

/** A child of the family as the server knows them. [localProfileId]: the player on this device they are linked to. */
public data class OnlineChild(
    val id: String,
    val nickname: String,
    val avatarId: String,
    val localProfileId: String? = null,
    /** Whether this device holds the child's session (only those can play here). */
    val sessionHere: Boolean = true,
)

/** One of the family's clubs, with which of the family's children are in it. */
public data class OnlineClub(val id: String, val name: String, val childIds: List<String>)

/** A device signed in to the family's account. */
public data class FamilyDevice(
    val id: String,
    val nickname: String,
    val platform: String,
    val lastSeenAt: Long,
    val current: Boolean,
)

/** Everything the family's adult manages from this device. */
public data class OnlineFamily(
    val children: List<OnlineChild>,
    val clubs: List<OnlineClub>,
    val devices: List<FamilyDevice>,
)

/** A 6-digit code another device types to be linked, valid until [expiresAt]. */
public data class DeviceLinkCode(val code: String, val expiresAt: Long)

/** A player of this device who becomes an online child, keeping their nickname and picture. */
public data class LocalChild(val localProfileId: String, val nickname: String, val avatarId: String)

/** Why an account action failed, for the screen to say it in its own words. */
public enum class AccountProblem {
    INVITE_INVALID,
    LINK_CODE_INVALID,
    NICKNAME_LENGTH,
    NICKNAME_CHARACTERS,
    NICKNAME_DIGITS,
    NICKNAME_BLOCKED,
    NICKNAME_TAKEN,
    TOO_MANY_CHILDREN,
    TOO_MANY_REQUESTS,

    /** The adult closed "Solo offline" meanwhile. */
    OFFLINE,

    /** The adult's session is gone (revoked from another device): this device has to join again. */
    SESSION_ENDED,

    /** No connection, the server is down, or anything else. */
    UNAVAILABLE,
}

public class AccountException(public val problem: AccountProblem, cause: Throwable? = null) :
    Exception(problem.name, cause)

/** The family's online account as this device holds it. Every action fails with [AccountException]. */
public interface OnlineAccountRepository {
    public val status: Flow<AccountStatus>

    /** A new family, or — with the adult here — more children for another club. New children are linked at once. */
    public suspend fun redeem(code: String, newChildren: List<LocalChild>, existingChildIds: List<String>)

    /** Links this device with a code from the family's adult. Returns the children it now holds sessions for. */
    public suspend fun linkDevice(code: String): List<OnlineChild>

    /** Links a player of this device to an online child, or unlinks them ([childId] `null`). */
    public suspend fun link(localProfileId: String, childId: String?)

    /** Signs every session of this device out, on the server too when it can. */
    public suspend fun signOutHere()
}

/**
 * What the family's adult manages from a device where they are signed in ([AccountStatus.Joined.adultHere]);
 * screens put it behind the parental gate. Every action fails with [AccountException].
 */
public interface FamilyManagement {
    public suspend fun family(): OnlineFamily

    public suspend fun createLinkCode(childIds: List<String>): DeviceLinkCode

    public suspend fun revokeDevice(deviceId: String)

    /** A player of this device becomes an online child, linked to them, with a session here. */
    public suspend fun addChild(child: LocalChild)

    public suspend fun rename(childId: String, nickname: String)

    public suspend fun changeAvatar(childId: String, avatarId: String)

    public suspend fun setInClub(childId: String, clubId: String, member: Boolean)

    /** Erases the child and everything the server holds about them. */
    public suspend fun eraseChild(childId: String)

    /** Erases the whole family's online account, then forgets it here. */
    public suspend fun eraseFamily()
}
