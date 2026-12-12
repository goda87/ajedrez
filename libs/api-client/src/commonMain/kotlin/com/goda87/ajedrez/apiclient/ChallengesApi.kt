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
 * Challenges between siblings and clubmates, and blocks (plan 5.3).
 *
 * Each call takes the token of the profile it acts as: a device can hold several (siblings sharing a tablet,
 * and their adult). Failures are [ApiException] with the server's code, or [OnlineDisabledException] while the
 * device is offline-only.
 */
@Inject
@SingleIn(AppScope::class)
public class ChallengesApi(private val client: ApiClient) {
    public suspend fun challenge(token: String, request: ChallengeRequest): ChallengeView =
        client.postAs(token, "v1/challenges", request)

    public suspend fun challenges(token: String): List<ChallengeView> = client.getAs(token, "v1/challenges")

    /** Accepting starts the game, returned whole. */
    public suspend fun acceptChallenge(token: String, challengeId: String): GameView =
        client.postEmptyAs(token, "v1/challenges/${challengeId.encodeURLPathPart()}/accept")

    public suspend fun declineChallenge(token: String, challengeId: String): Unit =
        client.postEmptyAs(token, "v1/challenges/${challengeId.encodeURLPathPart()}/decline")

    public suspend fun cancelChallenge(token: String, challengeId: String): Unit =
        client.deleteAs(token, "v1/challenges/${challengeId.encodeURLPathPart()}")

    public suspend fun block(token: String, profileId: String): Unit = client.postAs(
        token,
        "v1/blocks",
        BlockRequest(profileId),
    )

    public suspend fun blocks(token: String): List<ProfileCard> = client.getAs(token, "v1/blocks")

    public suspend fun unblock(token: String, profileId: String): Unit =
        client.deleteAs(token, "v1/blocks/${profileId.encodeURLPathPart()}")
}
