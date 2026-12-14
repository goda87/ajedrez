package com.goda87.ajedrez.server

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlin.test.Test
import kotlinx.coroutines.runBlocking

/**
 * Plan 05b, W5: the app's own client (libs/api-client, WebSocket included) plays [EndToEndTest]'s two games
 * against a running server — `wrangler dev` in CI (`./gradlew :server:contractTest`), or a deployed Worker. The
 * club and invitations are made through the admin route. Skipped unless `AJEDREZ_CONTRACT_URL` is set.
 */
class RemoteContractTest {
    @Test
    fun theAppsClientPlaysTwoGamesAgainstARunningServer() {
        val url = System.getenv("AJEDREZ_CONTRACT_URL")?.takeIf(String::isNotBlank) ?: return
        val adminToken = requireNotNull(System.getenv("AJEDREZ_CONTRACT_ADMIN_TOKEN")) {
            "AJEDREZ_CONTRACT_ADMIN_TOKEN is needed to make the club"
        }
        val baseUrl = url.trimEnd('/') + "/"
        runBlocking {
            val engine = CIO.create()
            val admin = Admin(HttpClient(engine), baseUrl, adminToken)
            val club = admin.run("club", "create", "Contract test").single().substringAfterLast(": ")
            val codes = List(2) { admin.run("invite", "create", club, "--uses", "1", "--days", "1").first() }
                .map { it.substringAfterLast(": ") }
            twoDevicesPlayToTheEnd(engine, baseUrl, codes)
        }
    }

    private class Admin(private val http: HttpClient, private val baseUrl: String, private val token: String) {
        suspend fun run(vararg args: String): List<String> {
            val response = http.post("${baseUrl}v1/admin/command") {
                bearerAuth(token)
                contentType(ContentType.Application.Json)
                setBody(ApiJson.encodeToString(AdminCommand.serializer(), AdminCommand(args.toList())))
            }
            val result = ApiJson.decodeFromString(AdminResult.serializer(), response.bodyAsText())
            check(result.exitCode == 0) { "admin ${args.toList()}: ${result.output}" }
            return result.output
        }
    }
}
