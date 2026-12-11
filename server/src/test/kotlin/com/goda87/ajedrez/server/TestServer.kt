package com.goda87.ajedrez.server

import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.routing.Route
import io.ktor.server.routing.routing
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.util.UUID
import kotlin.time.Clock
import kotlin.time.Instant

class MutableClock(var instant: Instant = Instant.fromEpochSeconds(1_800_000_000)) : Clock {
    override fun now(): Instant = instant
}

/** A server on an in-memory database, plus helpers to put people and clubs in it. */
class TestServer(config: ServerConfig = ServerConfig()) {
    val clock = MutableClock()
    val dependencies = Databases.inMemory().first.let { ServerDependencies(it, clock, config) }
    private val db = dependencies.database

    fun profile(role: Role = Role.CHILD, nickname: String = "Peón"): String {
        val account = UUID.randomUUID().toString()
        val profile = UUID.randomUUID().toString()
        val now = clock.now().toEpochMilliseconds()
        db.profileQueries.insertAccount(account, null, now)
        db.profileQueries.insertProfile(profile, account, nickname, "knight", role.name, now)
        return profile
    }

    fun club(createdBy: String): String = UUID.randomUUID().toString().also {
        db.clubQueries.insertClub(it, "4ºB", createdBy, clock.now().toEpochMilliseconds())
    }

    fun join(club: String, profile: String, role: ClubRole = ClubRole.MEMBER) {
        db.clubQueries.insertMember(club, profile, role.name, clock.now().toEpochMilliseconds())
    }

    fun token(profile: String): String = dependencies.tokens.issue(profile, "test")

    /** Runs [block] against the real module; [extraRoutes] adds routes only tests need. */
    fun run(extraRoutes: Route.() -> Unit = {}, block: suspend ApplicationTestBuilder.(HttpClient) -> Unit) =
        testApplication {
            application {
                module(dependencies)
                routing(extraRoutes)
            }
            val client = createClient { install(ContentNegotiation) { json(ApiJson) } }
            block(client)
        }
}

suspend fun HttpClient.getAs(path: String, token: String? = null): HttpResponse =
    get(path) { token?.let(::bearerAuth) }
