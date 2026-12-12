package com.goda87.ajedrez.apiclient

import com.goda87.ajedrez.api.Role
import com.goda87.ajedrez.api.SessionGrant
import com.goda87.ajedrez.storage.InMemorySecureStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

class OnlineSessionsTest {
    private val store = InMemorySecureStore()

    private fun grant(id: String, role: Role = Role.CHILD, token: String = "t-$id") =
        SessionGrant(id, "nick-$id", "knight-red", role, token)

    @Test
    fun sessionsAndLinksSurviveARestart() = runTest {
        val io = StandardTestDispatcher(testScheduler)
        OnlineSessions(store, io).apply {
            add(listOf(grant("adult", Role.PARENT), grant("alba"), grant("bruno")))
            link(localProfileId = "local-1", onlineProfileId = "alba")
        }
        val again = OnlineSessions(store, io).current()
        assertEquals("adult", again.adult?.profileId)
        assertEquals(listOf("alba", "bruno"), again.children.map { it.profileId })
        assertEquals("t-alba", again.forLocalProfile("local-1")?.token)
        assertEquals("local-1", again.localProfileOf("alba"))
    }

    @Test
    fun aNewSessionForTheSameProfileReplacesTheOldOne() = runTest {
        val sessions = OnlineSessions(store, StandardTestDispatcher(testScheduler))
        sessions.add(listOf(grant("alba", token = "old")))
        val state = sessions.add(listOf(grant("alba", token = "new")))
        assertEquals(listOf("new"), state.grants.map { it.token })
    }

    @Test
    fun linkingIsOneToOneOnBothSides() = runTest {
        val sessions = OnlineSessions(store, StandardTestDispatcher(testScheduler))
        sessions.add(listOf(grant("alba"), grant("bruno")))
        sessions.link("local-1", "alba")
        sessions.link("local-2", "alba")
        val state = sessions.link("local-2", "bruno")
        assertEquals(mapOf("local-2" to "bruno"), state.links)
    }

    @Test
    fun forgettingAProfileDropsItsLinkAndTheLastOneEmptiesTheStore() = runTest {
        val sessions = OnlineSessions(store, StandardTestDispatcher(testScheduler))
        sessions.add(listOf(grant("alba")))
        sessions.link("local-1", "alba")
        val state = sessions.forget("alba")
        assertNull(state.forLocalProfile("local-1"))
        assertEquals(emptyMap(), state.links)
        assertNull(store.getString("online.sessions"), "no token left behind")
    }

    @Test
    fun anUnreadableStoreStartsEmpty() = runTest {
        store.putString("online.sessions", "{not json")
        assertEquals(OnlineSessionsState(), OnlineSessions(store, StandardTestDispatcher(testScheduler)).current())
    }
}
