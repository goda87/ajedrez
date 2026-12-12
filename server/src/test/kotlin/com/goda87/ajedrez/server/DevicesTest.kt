package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ApiError
import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.LinkCodeRequest
import com.goda87.ajedrez.api.LinkCodeResponse
import com.goda87.ajedrez.api.LinkDeviceRequest
import com.goda87.ajedrez.api.LinkDeviceResponse
import com.goda87.ajedrez.api.LinkedDevice
import com.goda87.ajedrez.api.MeResponse
import com.goda87.ajedrez.api.Role
import io.ktor.client.call.body
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DevicesTest {
    @Test
    fun aLinkCodeSignsTheChosenProfilesInOnce() {
        val server = TestServer()
        val alba = server.profile(nickname = "Alba")
        val bruno = server.profile(nickname = "Bruno", familyOf = alba)
        val adult = server.token(server.profile(Role.PARENT, familyOf = alba))
        server.run { client ->
            val created = client.postAs("/v1/devices/link-code", LinkCodeRequest(listOf(alba, bruno)), adult)
            assertEquals(HttpStatusCode.Created, created.status)
            val code = created.body<LinkCodeResponse>().code
            assertTrue(code.matches(Regex("\\d{6}")))

            val linked = client.postAs("/v1/devices/link", LinkDeviceRequest(code, "web"))
            assertEquals(HttpStatusCode.Created, linked.status)
            val sessions = linked.body<LinkDeviceResponse>().sessions
            assertEquals(listOf("Alba", "Bruno"), sessions.map { it.nickname })
            assertEquals(alba, client.getAs("/v1/me", sessions.first().token).body<MeResponse>().profileId)

            val again = client.postAs("/v1/devices/link", LinkDeviceRequest(code, "web"))
            assertEquals(ApiError(ErrorCodes.LINK_CODE_INVALID), again.body(), "a code works once")
        }
    }

    @Test
    fun aNewLinkCodeEndsTheLastOne() {
        val server = TestServer()
        val alba = server.profile()
        val adult = server.token(server.profile(Role.PARENT, familyOf = alba))
        server.run { client ->
            val first = client.postAs("/v1/devices/link-code", LinkCodeRequest(listOf(alba)), adult)
                .body<LinkCodeResponse>().code
            val second = client.postAs("/v1/devices/link-code", LinkCodeRequest(listOf(alba)), adult)
                .body<LinkCodeResponse>().code
            if (first != second) {
                val old = client.postAs("/v1/devices/link", LinkDeviceRequest(first, "web"))
                assertEquals(ApiError(ErrorCodes.LINK_CODE_INVALID), old.body(), "one live code per family")
            }
            assertEquals(
                HttpStatusCode.Created,
                client.postAs("/v1/devices/link", LinkDeviceRequest(second, "web")).status,
            )
        }
    }

    @Test
    fun aLinkCodeLastsTenMinutes() {
        val server = TestServer()
        val alba = server.profile()
        val adult = server.token(server.profile(Role.PARENT, familyOf = alba))
        server.run { client ->
            val code = client.postAs("/v1/devices/link-code", LinkCodeRequest(listOf(alba)), adult)
                .body<LinkCodeResponse>().code
            server.clock.instant += DeviceLinks.LIFETIME
            val late = client.postAs("/v1/devices/link", LinkDeviceRequest(code, "ios"))
            assertEquals(HttpStatusCode.NotFound, late.status)
            val garbage = client.postAs("/v1/devices/link", LinkDeviceRequest("12ab", "ios"))
            assertEquals(ApiError(ErrorCodes.LINK_CODE_INVALID), garbage.body())
        }
    }

    @Test
    fun onlyAnAdultLinksAndOnlyTheirOwnFamily() {
        val server = TestServer()
        val alba = server.profile()
        val stranger = server.profile()
        val adult = server.token(server.profile(Role.PARENT, familyOf = alba))
        server.run { client ->
            val asChild = client.postAs("/v1/devices/link-code", LinkCodeRequest(listOf(alba)), server.token(alba))
            assertEquals(HttpStatusCode.Forbidden, asChild.status)
            val otherFamily = client.postAs("/v1/devices/link-code", LinkCodeRequest(listOf(alba, stranger)), adult)
            assertEquals(ApiError(ErrorCodes.UNKNOWN_PROFILE), otherFamily.body())
        }
    }

    @Test
    fun theAdultSeesAndRevokesTheFamilysDevices() {
        val server = TestServer()
        val alba = server.profile(nickname = "Alba")
        val adultProfile = server.profile(Role.PARENT, familyOf = alba)
        val adult = server.token(adultProfile)
        val albasTablet = server.token(alba)
        val stranger = server.profile(Role.PARENT)
        val strangersPhone = server.token(stranger)
        server.run { client ->
            val devices = client.getAs("/v1/devices", adult).body<List<LinkedDevice>>()
            assertEquals(setOf(alba, adultProfile), devices.map { it.profileId }.toSet())
            assertEquals(adultProfile, devices.single { it.current }.profileId)

            val tablet = devices.single { it.profileId == alba }
            assertEquals(HttpStatusCode.NoContent, client.deleteAs("/v1/devices/${tablet.id}", adult).status)
            assertEquals(HttpStatusCode.Unauthorized, client.getAs("/v1/me", albasTablet).status)

            val strangersSession = client.getAs("/v1/devices", strangersPhone).body<List<LinkedDevice>>().single()
            assertEquals(HttpStatusCode.NotFound, client.deleteAs("/v1/devices/${strangersSession.id}", adult).status)
            assertEquals(HttpStatusCode.OK, client.getAs("/v1/me", strangersPhone).status)
            assertEquals(HttpStatusCode.Forbidden, client.getAs("/v1/devices", server.token(alba)).status)
        }
    }

    @Test
    fun signingOutEndsOnlyThisDevicesSession() {
        val server = TestServer()
        val alba = server.profile()
        val phone = server.token(alba)
        val tablet = server.token(alba)
        server.run { client ->
            assertEquals(HttpStatusCode.NoContent, client.deleteAs("/v1/me/session", phone).status)
            assertEquals(HttpStatusCode.Unauthorized, client.getAs("/v1/me", phone).status)
            assertEquals(HttpStatusCode.OK, client.getAs("/v1/me", tablet).status)
        }
    }
}
