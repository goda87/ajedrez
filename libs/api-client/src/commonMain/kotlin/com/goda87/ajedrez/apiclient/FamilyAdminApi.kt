package com.goda87.ajedrez.apiclient

import com.goda87.ajedrez.api.BlockRequest
import com.goda87.ajedrez.api.ChallengeRequest
import com.goda87.ajedrez.api.ChallengeView
import com.goda87.ajedrez.api.ClubSummary
import com.goda87.ajedrez.api.CreateInviteRequest
import com.goda87.ajedrez.api.CreatedInvite
import com.goda87.ajedrez.api.EventTicket
import com.goda87.ajedrez.api.FamilyMember
import com.goda87.ajedrez.api.GameStatus
import com.goda87.ajedrez.api.GameView
import com.goda87.ajedrez.api.InviteSummary
import com.goda87.ajedrez.api.LinkCodeRequest
import com.goda87.ajedrez.api.LinkCodeResponse
import com.goda87.ajedrez.api.LinkDeviceRequest
import com.goda87.ajedrez.api.LinkDeviceResponse
import com.goda87.ajedrez.api.LinkedDevice
import com.goda87.ajedrez.api.MeResponse
import com.goda87.ajedrez.api.MoveRequest
import com.goda87.ajedrez.api.ProfileCard
import com.goda87.ajedrez.api.ReactionRequest
import com.goda87.ajedrez.api.RedeemInviteRequest
import com.goda87.ajedrez.api.RedeemInviteResponse
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.encodeURLPathPart

/**
 * The adults' side: invitations of the clubs they run, and the family's linked devices (plan 5.2).
 *
 * Each call takes the token of the profile it acts as: a device can hold several (siblings sharing a tablet,
 * and their adult). Failures are [ApiException] with the server's code, or [OnlineDisabledException] while the
 * device is offline-only.
 */
@Inject
@SingleIn(AppScope::class)
public class FamilyAdminApi(private val client: ApiClient) {
    public suspend fun createInvite(token: String, clubId: String, request: CreateInviteRequest): CreatedInvite =
        client.postAs(token, "v1/clubs/${clubId.encodeURLPathPart()}/invites", request)

    public suspend fun invites(token: String, clubId: String): List<InviteSummary> =
        client.getAs(token, "v1/clubs/${clubId.encodeURLPathPart()}/invites")

    public suspend fun revokeInvite(token: String, inviteId: String): Unit =
        client.deleteAs(token, "v1/invites/${inviteId.encodeURLPathPart()}")

    public suspend fun linkCode(token: String, profileIds: List<String>): LinkCodeResponse =
        client.postAs(token, "v1/devices/link-code", LinkCodeRequest(profileIds))

    public suspend fun linkDevice(request: LinkDeviceRequest): LinkDeviceResponse =
        backendCall { client.http.post("v1/devices/link") { setBody(request) }.body() }

    public suspend fun devices(token: String): List<LinkedDevice> = client.getAs(token, "v1/devices")

    public suspend fun revokeDevice(token: String, sessionId: String): Unit =
        client.deleteAs(token, "v1/devices/${sessionId.encodeURLPathPart()}")
}
