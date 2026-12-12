package com.goda87.ajedrez.account.presentation

import com.goda87.ajedrez.account.domain.AccountException
import com.goda87.ajedrez.account.domain.AccountProblem
import com.goda87.ajedrez.account.domain.AccountStatus
import com.goda87.ajedrez.account.domain.DeviceLinkCode
import com.goda87.ajedrez.account.domain.FamilyManagement
import com.goda87.ajedrez.account.domain.LocalChild
import com.goda87.ajedrez.account.domain.OnlineAccountRepository
import com.goda87.ajedrez.account.domain.OnlineChild
import com.goda87.ajedrez.account.domain.OnlineClub
import com.goda87.ajedrez.account.domain.OnlineFamily
import com.goda87.ajedrez.parental.ParentalGate
import com.goda87.ajedrez.parental.UnlockReason
import kotlinx.coroutines.flow.MutableStateFlow

class FakeOnlineAccountRepository : OnlineAccountRepository, FamilyManagement {
    var adultHere = false
    val children = MutableStateFlow<List<OnlineChild>>(emptyList())
    override val status = MutableStateFlow<AccountStatus>(AccountStatus.NotJoined)
    var clubs = listOf<OnlineClub>()

    /** The next call fails with this. */
    var failWith: AccountProblem? = null
    val calls = mutableListOf<String>()

    /** What the next [linkDevice] brings. */
    var linkedChildren = listOf<OnlineChild>()

    private fun publish() {
        status.value = if (children.value.isEmpty() && !adultHere) {
            AccountStatus.NotJoined
        } else {
            AccountStatus.Joined(adultHere, children.value)
        }
    }

    private fun call(name: String) {
        calls += name
        failWith?.let {
            failWith = null
            throw AccountException(it)
        }
    }

    fun join(adult: Boolean, vararg online: OnlineChild) {
        adultHere = adult
        children.value = online.toList()
        publish()
    }

    override suspend fun redeem(code: String, newChildren: List<LocalChild>, existingChildIds: List<String>) {
        call("redeem $code ${newChildren.map { it.localProfileId }} $existingChildIds")
        adultHere = true
        children.value +=
            newChildren.map { OnlineChild("o-${it.localProfileId}", it.nickname, it.avatarId, it.localProfileId) }
        publish()
    }

    override suspend fun linkDevice(code: String): List<OnlineChild> {
        call("link $code")
        children.value += linkedChildren
        publish()
        return linkedChildren
    }

    override suspend fun family(): OnlineFamily {
        call("family")
        return OnlineFamily(children.value, clubs, emptyList())
    }

    override suspend fun createLinkCode(childIds: List<String>): DeviceLinkCode {
        call("code $childIds")
        return DeviceLinkCode("123456", 0)
    }

    override suspend fun revokeDevice(deviceId: String) = call("revoke $deviceId")

    override suspend fun addChild(child: LocalChild) {
        call("add ${child.localProfileId}")
        children.value += OnlineChild("o-${child.localProfileId}", child.nickname, child.avatarId, child.localProfileId)
        publish()
    }

    override suspend fun rename(childId: String, nickname: String) = call("rename $childId $nickname")

    override suspend fun changeAvatar(childId: String, avatarId: String) = call("avatar $childId $avatarId")

    override suspend fun setInClub(childId: String, clubId: String, member: Boolean) =
        call("club $childId $clubId $member")

    override suspend fun eraseChild(childId: String) {
        call("erase $childId")
        children.value = children.value.filter { it.id != childId }
        publish()
    }

    override suspend fun eraseFamily() {
        call("eraseFamily")
        adultHere = false
        children.value = emptyList()
        publish()
    }

    override suspend fun link(localProfileId: String, childId: String?) {
        call("link-local $localProfileId $childId")
        children.value = children.value.map {
            when {
                it.id == childId -> it.copy(localProfileId = localProfileId)
                it.localProfileId == localProfileId -> it.copy(localProfileId = null)
                else -> it
            }
        }
        publish()
    }

    override suspend fun signOutHere() {
        call("signOut")
        adultHere = false
        children.value = emptyList()
        publish()
    }
}

class FakeParentalGate(var grant: Boolean = true) : ParentalGate {
    val reasons = mutableListOf<UnlockReason>()

    override suspend fun requestUnlock(reason: UnlockReason): Boolean {
        reasons += reason
        return grant
    }

    override suspend fun changePin(): Boolean = grant
}
