package com.goda87.ajedrez.account.data

import com.goda87.ajedrez.account.domain.AccountException
import com.goda87.ajedrez.account.domain.AccountProblem
import com.goda87.ajedrez.account.domain.AccountStatus
import com.goda87.ajedrez.account.domain.DeviceLinkCode
import com.goda87.ajedrez.account.domain.FamilyDevice
import com.goda87.ajedrez.account.domain.FamilyManagement
import com.goda87.ajedrez.account.domain.LocalChild
import com.goda87.ajedrez.account.domain.OnlineAccountRepository
import com.goda87.ajedrez.account.domain.OnlineChild
import com.goda87.ajedrez.account.domain.OnlineClub
import com.goda87.ajedrez.account.domain.OnlineFamily
import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.LinkDeviceRequest
import com.goda87.ajedrez.api.NewChild
import com.goda87.ajedrez.api.ProfileUpdate
import com.goda87.ajedrez.api.RedeemInviteRequest
import com.goda87.ajedrez.api.Role
import com.goda87.ajedrez.api.SessionGrant
import com.goda87.ajedrez.api.Terms
import com.goda87.ajedrez.apiclient.AccountApi
import com.goda87.ajedrez.apiclient.ApiException
import com.goda87.ajedrez.apiclient.FamilyAdminApi
import com.goda87.ajedrez.apiclient.OnlineDisabledException
import com.goda87.ajedrez.apiclient.OnlineSessions
import com.goda87.ajedrez.apiclient.OnlineSessionsState
import com.goda87.ajedrez.apiclient.ProfilesApi
import com.goda87.ajedrez.apiclient.devicePlatform
import com.goda87.ajedrez.logging.Logger
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** [OnlineAccountRepository] and [FamilyManagement] on the backend, with this device's sessions in [OnlineSessions]. */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class, binding = binding<OnlineAccountRepository>())
@ContributesBinding(AppScope::class, binding = binding<FamilyManagement>())
public class ServerOnlineAccountRepository(
    private val accounts: AccountApi,
    private val admin: FamilyAdminApi,
    private val profiles: ProfilesApi,
    private val sessions: OnlineSessions,
    private val logger: Logger,
) : OnlineAccountRepository, FamilyManagement {
    override val status: Flow<AccountStatus> = sessions.state.map { state ->
        if (state.grants.isEmpty()) {
            AccountStatus.NotJoined
        } else {
            AccountStatus.Joined(adultHere = state.adult != null, children = state.children.map { it.child(state) })
        }
    }

    override suspend fun redeem(code: String, newChildren: List<LocalChild>, existingChildIds: List<String>) {
        val token = sessions.current().adult?.token
        val request = RedeemInviteRequest(
            termsVersion = Terms.CURRENT_VERSION,
            parentalConsent = true,
            platform = devicePlatform,
            newChildren = newChildren.map { NewChild(it.nickname, it.avatarId) },
            existingChildIds = existingChildIds,
        )
        val response = guarded(token) { accounts.redeemInvite(code.trim(), request, token) }
        sessions.add(response.sessions)
        // The server answers with the new children in the order they were sent.
        response.sessions.filter { it.role == Role.CHILD }.zip(newChildren).forEach { (grant, local) ->
            sessions.link(local.localProfileId, grant.profileId)
        }
    }

    override suspend fun linkDevice(code: String): List<OnlineChild> {
        val response = guarded(null) { admin.linkDevice(LinkDeviceRequest(code.trim(), devicePlatform)) }
        val state = sessions.add(response.sessions)
        return response.sessions.filter { it.role == Role.CHILD }.map { it.child(state) }
    }

    override suspend fun family(): OnlineFamily {
        val token = adultToken()
        return guarded(token) {
            val state = sessions.current()
            val held = state.grants.associateBy { it.profileId }
            val children = accounts.family(token).filter { it.role == Role.CHILD }.map {
                OnlineChild(
                    it.profileId,
                    it.nickname,
                    it.avatarId,
                    state.localProfileOf(it.profileId),
                    it.profileId in held,
                )
            }
            val clubs = accounts.clubs(token).map { OnlineClub(it.id, it.name, it.profileIds) }
            val devices = admin.devices(token).map {
                FamilyDevice(it.id, it.nickname, it.platform, it.lastSeenAt, it.current)
            }
            OnlineFamily(children, clubs, devices)
        }
    }

    override suspend fun createLinkCode(childIds: List<String>): DeviceLinkCode {
        val token = adultToken()
        return guarded(token) { admin.linkCode(token, childIds).let { DeviceLinkCode(it.code, it.expiresAt) } }
    }

    override suspend fun revokeDevice(deviceId: String) {
        val token = adultToken()
        guarded(token) { admin.revokeDevice(token, deviceId) }
    }

    override suspend fun addChild(child: LocalChild) {
        val token = adultToken()
        val grant = guarded(token) { profiles.addChild(token, child.nickname, child.avatarId) }
        sessions.add(listOf(grant))
        sessions.link(child.localProfileId, grant.profileId)
    }

    override suspend fun rename(childId: String, nickname: String): Unit = update(
        childId,
        ProfileUpdate(nickname = nickname),
    )

    override suspend fun changeAvatar(childId: String, avatarId: String): Unit =
        update(childId, ProfileUpdate(avatarId = avatarId))

    override suspend fun setInClub(childId: String, clubId: String, member: Boolean) {
        val token = adultToken()
        guarded(token) {
            if (member) profiles.joinClub(token, clubId, childId) else profiles.leaveClub(token, clubId, childId)
        }
    }

    override suspend fun eraseChild(childId: String) {
        val token = adultToken()
        guarded(token) { profiles.erase(token, childId) }
        sessions.forget(childId)
    }

    override suspend fun eraseFamily() {
        val token = adultToken()
        guarded(token) { profiles.eraseFamily(token) }
        sessions.clear()
    }

    override suspend fun link(localProfileId: String, childId: String?) {
        if (childId == null) sessions.unlink(localProfileId) else sessions.link(localProfileId, childId)
    }

    override suspend fun signOutHere() {
        sessions.current().grants.forEach { grant ->
            try {
                accounts.signOut(grant.token)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (
                @Suppress("TooGenericExceptionCaught") failure: Exception,
            ) {
                // Offline, or already revoked: forgetting the token here is what matters; the adult can still
                // revoke the session from another device.
                logger.warn(TAG, "Sign-out of one session failed", failure)
            }
        }
        sessions.clear()
    }

    private suspend fun update(childId: String, update: ProfileUpdate) {
        val token = adultToken()
        val card = guarded(token) { profiles.update(token, childId, update) }
        sessions.current().grants.firstOrNull { it.profileId == childId }?.let {
            sessions.add(listOf(it.copy(nickname = card.nickname, avatarId = card.avatarId)))
        }
    }

    private suspend fun adultToken(): String =
        sessions.current().adult?.token ?: throw AccountException(AccountProblem.SESSION_ENDED)

    /**
     * Runs one call as [token]'s profile and turns every failure into an [AccountException]. A 401 means that
     * session is gone: it is forgotten here, so the screens show the device as it really is.
     */
    private suspend fun <T> guarded(token: String?, block: suspend () -> T): T = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (offline: OnlineDisabledException) {
        throw AccountException(AccountProblem.OFFLINE, offline)
    } catch (refused: ApiException) {
        if (refused.isUnauthorized && token != null) {
            sessions.current().grants.firstOrNull { it.token == token }?.let { sessions.forget(it.profileId) }
            throw AccountException(AccountProblem.SESSION_ENDED, refused)
        }
        throw AccountException(problemOf(refused.code), refused)
    } catch (
        @Suppress("TooGenericExceptionCaught") failure: Exception,
    ) {
        // No connection or the server is down: engines throw different types for it.
        logger.warn(TAG, "Account call failed", failure)
        throw AccountException(AccountProblem.UNAVAILABLE, failure)
    }

    private fun SessionGrant.child(state: OnlineSessionsState) =
        OnlineChild(profileId, nickname, avatarId, state.localProfileOf(profileId), sessionHere = true)

    private companion object {
        const val TAG = "OnlineAccount"
    }
}

internal fun problemOf(code: String): AccountProblem = when (code) {
    ErrorCodes.INVITE_INVALID -> AccountProblem.INVITE_INVALID
    ErrorCodes.LINK_CODE_INVALID -> AccountProblem.LINK_CODE_INVALID
    ErrorCodes.NICKNAME_LENGTH -> AccountProblem.NICKNAME_LENGTH
    ErrorCodes.NICKNAME_CHARACTERS -> AccountProblem.NICKNAME_CHARACTERS
    ErrorCodes.NICKNAME_DIGITS -> AccountProblem.NICKNAME_DIGITS
    ErrorCodes.NICKNAME_BLOCKED -> AccountProblem.NICKNAME_BLOCKED
    ErrorCodes.NICKNAME_TAKEN -> AccountProblem.NICKNAME_TAKEN
    ErrorCodes.TOO_MANY_CHILDREN -> AccountProblem.TOO_MANY_CHILDREN
    ErrorCodes.TOO_MANY_REQUESTS -> AccountProblem.TOO_MANY_REQUESTS
    else -> AccountProblem.UNAVAILABLE
}
