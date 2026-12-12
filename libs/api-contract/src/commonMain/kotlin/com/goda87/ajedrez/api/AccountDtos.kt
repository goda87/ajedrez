package com.goda87.ajedrez.api

import kotlinx.serialization.Serializable

// Accounts, clubs and devices (plan 5.2).

/**
 * Redeeming an invitation. The adult accepts [termsVersion] (the server's current terms version) on behalf of the
 * family and chooses which children join the club: new ones, and — when the device is already signed in as the
 * family's adult — some it already has ([existingChildIds]).
 */
@Serializable
public data class RedeemInviteRequest(
    val termsVersion: Int,
    val parentalConsent: Boolean,
    val platform: String,
    val newChildren: List<NewChild> = emptyList(),
    val existingChildIds: List<String> = emptyList(),
)

@Serializable
public data class NewChild(val nickname: String, val avatarId: String)

/** A session handed to this device: the [token] exists only in this response and on the device. */
@Serializable
public data class SessionGrant(
    val profileId: String,
    val nickname: String,
    val avatarId: String,
    val role: Role,
    val token: String,
)

@Serializable
public data class ClubRef(val id: String, val name: String)

@Serializable
public data class RedeemInviteResponse(val club: ClubRef, val sessions: List<SessionGrant>)

@Serializable
public data class CreateInviteRequest(
    val maxUses: Int = InviteDefaults.USES,
    val validForDays: Int = InviteDefaults.DAYS,
)

public object InviteDefaults {
    public const val USES: Int = 30
    public const val DAYS: Int = 14
}

/** The [code] is shown once, when the invitation is made: only its hash is kept. */
@Serializable
public data class CreatedInvite(val id: String, val code: String, val expiresAt: Long, val maxUses: Int)

@Serializable
public data class InviteSummary(
    val id: String,
    val createdAt: Long,
    val expiresAt: Long,
    val maxUses: Int,
    val uses: Int,
    val revoked: Boolean,
)

/** A club and which of the caller's family are in it. */
@Serializable
public data class ClubSummary(val id: String, val name: String, val profileIds: List<String>)

/** Someone the caller may see: a clubmate or a sibling. Nickname and avatar, nothing else. */
@Serializable
public data class ProfileCard(val profileId: String, val nickname: String, val avatarId: String)

@Serializable
public data class FamilyMember(val profileId: String, val nickname: String, val avatarId: String, val role: Role)

@Serializable
public data class LinkCodeRequest(val profileIds: List<String>)

@Serializable
public data class LinkCodeResponse(val code: String, val expiresAt: Long)

@Serializable
public data class LinkDeviceRequest(val code: String, val platform: String)

@Serializable
public data class LinkDeviceResponse(val sessions: List<SessionGrant>)

@Serializable
public data class LinkedDevice(
    val id: String,
    val profileId: String,
    val nickname: String,
    val platform: String,
    val createdAt: Long,
    val lastSeenAt: Long,
    val current: Boolean,
)

/** The signed-in profile, as the app shows it (`GET /v1/me`). */
@Serializable
public data class MeResponse(val profileId: String, val nickname: String, val avatarId: String, val role: Role)

/** A new child added by the family's adult; the answer is the child's session on this [platform]'s device. */
@Serializable
public data class AddChildRequest(val nickname: String, val avatarId: String, val platform: String)

/** The terms and privacy policy an adult accepts to redeem an invitation; the server refuses any other version. */
public object Terms {
    /** Bump when the text changes: consents keep the version that was accepted. */
    public const val CURRENT_VERSION: Int = 1
}

/** Renaming a child or changing their avatar; a field left out stays as it is. */
@Serializable
public data class ProfileUpdate(val nickname: String? = null, val avatarId: String? = null)

/** Putting one of the family's children in a club the family is already in. */
@Serializable
public data class ClubMemberRequest(val profileId: String)

/** Flagging a profile one can see, optionally about one game, for one of [ReportReasons]. */
@Serializable
public data class ReportRequest(val profileId: String, val reason: String, val gameId: String? = null)

/** A closed list (docs/SAFETY_PRIVACY.md: no free text). The app shows its own words for each. */
public object ReportReasons {
    public const val NICKNAME: String = "nickname"
    public const val BEHAVIOUR: String = "behaviour"
    public const val CHEATING: String = "cheating"
    public const val OTHER: String = "other"
    public val ALL: Set<String> = setOf(NICKNAME, BEHAVIOUR, CHEATING, OTHER)
}
