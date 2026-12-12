package com.goda87.ajedrez.server

import kotlinx.serialization.Serializable

// Accounts, clubs and devices (plan 5.2). They move to libs/api-contract with the client (plan 5.4).

/**
 * Redeeming an invitation. The adult accepts [termsVersion] ([Terms.CURRENT_VERSION]) on behalf of the family and
 * chooses which children join the club: new ones, and — when the device is already signed in as the family's
 * adult — some it already has ([existingChildIds]).
 */
@Serializable
data class RedeemInviteRequest(
    val termsVersion: Int,
    val parentalConsent: Boolean,
    val platform: String,
    val newChildren: List<NewChild> = emptyList(),
    val existingChildIds: List<String> = emptyList(),
)

@Serializable
data class NewChild(val nickname: String, val avatarId: String)

/** A session handed to this device: the [token] exists only in this response and on the device. */
@Serializable
data class SessionGrant(
    val profileId: String,
    val nickname: String,
    val avatarId: String,
    val role: Role,
    val token: String,
)

@Serializable
data class ClubRef(val id: String, val name: String)

@Serializable
data class RedeemInviteResponse(val club: ClubRef, val sessions: List<SessionGrant>)

@Serializable
data class CreateInviteRequest(val maxUses: Int = Invites.DEFAULT_USES, val validForDays: Int = Invites.DEFAULT_DAYS)

/** The [code] is shown once, when the invitation is made: only its hash is kept. */
@Serializable
data class CreatedInvite(val id: String, val code: String, val expiresAt: Long, val maxUses: Int)

@Serializable
data class InviteSummary(
    val id: String,
    val createdAt: Long,
    val expiresAt: Long,
    val maxUses: Int,
    val uses: Int,
    val revoked: Boolean,
)

/** A club and which of the caller's family are in it. */
@Serializable
data class ClubSummary(val id: String, val name: String, val profileIds: List<String>)

/** Someone the caller may see: a clubmate or a sibling. Nickname and avatar, nothing else. */
@Serializable
data class ProfileCard(val profileId: String, val nickname: String, val avatarId: String)

@Serializable
data class FamilyMember(val profileId: String, val nickname: String, val avatarId: String, val role: Role)

@Serializable
data class LinkCodeRequest(val profileIds: List<String>)

@Serializable
data class LinkCodeResponse(val code: String, val expiresAt: Long)

@Serializable
data class LinkDeviceRequest(val code: String, val platform: String)

@Serializable
data class LinkDeviceResponse(val sessions: List<SessionGrant>)

@Serializable
data class LinkedDevice(
    val id: String,
    val profileId: String,
    val nickname: String,
    val platform: String,
    val createdAt: Long,
    val lastSeenAt: Long,
    val current: Boolean,
)
