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
 * Who the profile is, their family and clubs; redeeming an invitation; signing out (plan 5.2).
 *
 * Each call takes the token of the profile it acts as: a device can hold several (siblings sharing a tablet,
 * and their adult). Failures are [ApiException] with the server's code, or [OnlineDisabledException] while the
 * device is offline-only.
 */
@Inject
@SingleIn(AppScope::class)
public class AccountApi(private val client: ApiClient) {
    /** [token]: the family adult's, to bring more children in; none for a new family. */
    public suspend fun redeemInvite(
        code: String,
        request: RedeemInviteRequest,
        token: String? = null,
    ): RedeemInviteResponse =
        backendCall {
            client.http.post("v1/invites/${code.encodeURLPathPart()}/redeem") {
                token?.let(::bearerAuth)
                setBody(request)
            }.body()
        }

    public suspend fun me(token: String): MeResponse = client.getAs(token, "v1/me")

    public suspend fun family(token: String): List<FamilyMember> = client.getAs(token, "v1/family")

    public suspend fun clubs(token: String): List<ClubSummary> = client.getAs(token, "v1/clubs")

    public suspend fun members(token: String, clubId: String): List<ProfileCard> =
        client.getAs(token, "v1/clubs/${clubId.encodeURLPathPart()}/members")

    /** Signs this device's session out on the server. */
    public suspend fun signOut(token: String): Unit = client.deleteAs(token, "v1/me/session")
}
