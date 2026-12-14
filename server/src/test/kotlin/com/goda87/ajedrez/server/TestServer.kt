package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ClubRole
import com.goda87.ajedrez.api.Role
import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.contentType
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

    // The live clock's background sweep is off: tests run it themselves (`games.sweepLive()`) on their own clock.
    val dependencies = Databases.inMemory().first
        .let { ServerDependencies(it, clock, config.copy(liveClockTick = null)) }
    private val db = dependencies.database

    /** A profile in a new account, or in the account of [familyOf] (a sibling, or their adult). */
    fun profile(role: Role = Role.CHILD, nickname: String = "Peón", familyOf: String? = null): String {
        val now = clock.now().toEpochMilliseconds()
        val account = familyOf?.let { db.profileQueries.activeProfile(it).executeAsOne().account_id }
            ?: UUID.randomUUID().toString().also { db.profileQueries.insertAccount(it, null, now) }
        val profile = UUID.randomUUID().toString()
        db.profileQueries.insertProfile(profile, account, nickname, "knight-red", role.name, now)
        return profile
    }

    fun delete(profile: String) {
        db.profileQueries.deleteProfile(clock.now().toEpochMilliseconds(), profile)
    }

    /** A usable invitation code to [club]. */
    fun invite(club: String, uses: Int = 30, days: Int = 14): String =
        dependencies.invites.create(club, createdBy = null, maxUses = uses, validForDays = days).code

    fun members(club: String): Set<String> = db.clubQueries.membersVisibleTo(club, true, "", null)
        .executeAsList()
        .map { it.id }
        .toSet()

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
                if (throughRouter) {
                    routerModule(dependencies)
                } else {
                    module(dependencies)
                    routing(extraRoutes)
                }
            }
            val client = createClient { install(ContentNegotiation) { json(ApiJson) } }
            block(client)
        }
}

suspend fun HttpClient.getAs(path: String, token: String? = null): HttpResponse =
    get(path) { token?.let(::bearerAuth) }

suspend inline fun <reified T> HttpClient.postAs(path: String, body: T, token: String? = null): HttpResponse =
    post(path) {
        token?.let(::bearerAuth)
        contentType(ContentType.Application.Json)
        setBody(body)
    }

suspend fun HttpClient.deleteAs(path: String, token: String? = null): HttpResponse =
    delete(path) { token?.let(::bearerAuth) }
