package com.goda87.ajedrez.account.data

import com.goda87.ajedrez.account.domain.AccountException
import com.goda87.ajedrez.account.domain.AccountProblem
import com.goda87.ajedrez.account.domain.AccountStatus
import com.goda87.ajedrez.account.domain.LocalChild
import com.goda87.ajedrez.api.Role
import com.goda87.ajedrez.api.SessionGrant
import com.goda87.ajedrez.apiclient.AccountApi
import com.goda87.ajedrez.apiclient.ApiClient
import com.goda87.ajedrez.apiclient.FamilyAdminApi
import com.goda87.ajedrez.apiclient.OnlineSessions
import com.goda87.ajedrez.apiclient.ProfilesApi
import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.network.NetworkConfig
import com.goda87.ajedrez.network.createHttpClient
import com.goda87.ajedrez.parental.OnlineAccess
import com.goda87.ajedrez.storage.InMemoryKeyValueStore
import com.goda87.ajedrez.storage.InMemorySecureStore
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

class ServerOnlineAccountRepositoryTest {
    /** Path → (status, JSON body). Anything else is a 500. */
    private val routes = mutableMapOf<String, Pair<HttpStatusCode, String>>()
    private val engine = MockEngine { request ->
        val key = "${request.method.value} ${request.url.encodedPath}"
        val (status, body) = routes[key] ?: (HttpStatusCode.InternalServerError to """{"error":"internal"}""")
        respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
    }

    private fun TestScope.repository(): Pair<ServerOnlineAccountRepository, OnlineSessions> {
        val online = OnlineAccess(InMemoryKeyValueStore()).apply { setOpen(true) }
        val client = ApiClient(createHttpClient(engine, NetworkConfig("https://api.test/"), NoOpLogger), online)
        val sessions = OnlineSessions(InMemorySecureStore(), StandardTestDispatcher(testScheduler))
        val repository = ServerOnlineAccountRepository(
            AccountApi(client),
            FamilyAdminApi(client),
            ProfilesApi(client),
            sessions,
            NoOpLogger,
        )
        return repository to sessions
    }

    private fun grant(id: String, role: Role = Role.CHILD) =
        """{"profileId":"$id","nickname":"n-$id","avatarId":"knight-red","role":"${role.name}","token":"t-$id"}"""

    @Test
    fun aNewFamilyKeepsItsSessionsAndLinksTheNewChildrenToTheirPlayers() = runTest {
        routes["POST /v1/invites/PEON-1234/redeem"] = HttpStatusCode.Created to
            """{"club":{"id":"c","name":"4ºB"},"sessions":[${grant(
                "adult",
                Role.PARENT,
            )},${grant("a")},${grant("b")}]}"""
        val (repository, sessions) = repository()
        repository.redeem(
            " PEON-1234 ",
            listOf(LocalChild("local-a", "Alba", "knight-red"), LocalChild("local-b", "Bruno", "rook-blue")),
            existingChildIds = emptyList(),
        )
        val status = assertIs<AccountStatus.Joined>(repository.status.first())
        assertEquals(true, status.adultHere)
        assertEquals(listOf("a" to "local-a", "b" to "local-b"), status.children.map { it.id to it.localProfileId })
        assertEquals("t-a", sessions.current().forLocalProfile("local-a")?.token)
    }

    @Test
    fun theServersCodesBecomeProblemsTheScreenCanName() = runTest {
        routes["POST /v1/invites/X/redeem"] = HttpStatusCode.NotFound to """{"error":"invite_invalid"}"""
        val (repository, _) = repository()
        val refused = assertFailsWith<AccountException> { repository.redeem("X", emptyList(), emptyList()) }
        assertEquals(AccountProblem.INVITE_INVALID, refused.problem)
        assertEquals(
            AccountProblem.UNAVAILABLE,
            assertFailsWith<AccountException> {
                repository.linkDevice("1")
            }.problem,
        )
    }

    @Test
    fun aRevokedAdultSessionIsForgottenHere() = runTest {
        routes["GET /v1/family"] = HttpStatusCode.Unauthorized to """{"error":"unauthorized"}"""
        val (repository, sessions) = repository()
        sessions.add(
            listOf(
                SessionGrant("adult", "", "", Role.PARENT, "t-adult"),
                SessionGrant("a", "Alba", "x", Role.CHILD, "t-a"),
            ),
        )
        assertEquals(AccountProblem.SESSION_ENDED, assertFailsWith<AccountException> { repository.family() }.problem)
        val status = assertIs<AccountStatus.Joined>(repository.status.first())
        assertEquals(false, status.adultHere, "the children can still play here")
    }

    @Test
    fun signingOutForgetsEverySessionEvenIfTheServerCannotBeReached() = runTest {
        val (repository, sessions) = repository()
        sessions.add(listOf(SessionGrant("a", "Alba", "x", Role.CHILD, "t-a")))
        repository.signOutHere()
        assertEquals(AccountStatus.NotJoined, repository.status.first())
        assertEquals(1, engine.requestHistory.count { it.method == HttpMethod.Delete }, "it tried")
    }

    @Test
    fun aChildAddedFromThisDeviceGetsASessionHereAndIsLinked() = runTest {
        routes["POST /v1/family/children"] = HttpStatusCode.Created to grant("d")
        val (repository, sessions) = repository()
        sessions.add(listOf(SessionGrant("adult", "", "", Role.PARENT, "t-adult")))
        repository.addChild(LocalChild("local-d", "Dani", "pawn-blue"))
        assertEquals("t-d", sessions.current().forLocalProfile("local-d")?.token)
    }

    @Test
    fun erasingAChildForgetsTheirSessionHere() = runTest {
        routes["DELETE /v1/profiles/a"] = HttpStatusCode.NoContent to ""
        val (repository, sessions) = repository()
        sessions.add(
            listOf(
                SessionGrant("adult", "", "", Role.PARENT, "t-adult"),
                SessionGrant("a", "Alba", "x", Role.CHILD, "t-a"),
            ),
        )
        sessions.link("local-a", "a")
        repository.eraseChild("a")
        assertEquals(emptyList(), sessions.current().children)
        assertEquals(emptyMap(), sessions.current().links)
    }
}
