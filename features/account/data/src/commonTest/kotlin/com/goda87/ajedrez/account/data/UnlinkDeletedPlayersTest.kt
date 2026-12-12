package com.goda87.ajedrez.account.data

import com.goda87.ajedrez.api.Role
import com.goda87.ajedrez.api.SessionGrant
import com.goda87.ajedrez.apiclient.OnlineSessions
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.storage.InMemorySecureStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

class UnlinkDeletedPlayersTest {
    @Test
    fun deletingAPlayerLeavesTheOnlineChildUnlinkedButSignedIn() = runTest {
        val sessions = OnlineSessions(InMemorySecureStore(), StandardTestDispatcher(testScheduler))
        sessions.add(listOf(SessionGrant("a", "Alba", "knight-red", Role.CHILD, "t-a")))
        sessions.link("local-1", "a")
        UnlinkDeletedPlayers(sessions).deleteDataOf(ProfileId("local-1"))
        assertEquals(emptyMap(), sessions.current().links)
        assertEquals(listOf("a"), sessions.current().children.map { it.profileId })
    }
}
