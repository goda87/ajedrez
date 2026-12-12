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
 * Online games, refereed by the server, and the ticket for the event stream (plan 5.3).
 *
 * Each call takes the token of the profile it acts as: a device can hold several (siblings sharing a tablet,
 * and their adult). Failures are [ApiException] with the server's code, or [OnlineDisabledException] while the
 * device is offline-only.
 */
@Inject
@SingleIn(AppScope::class)
public class GamesApi(private val client: ApiClient) {
    /** Lists carry no moves; [game] has them all. */
    public suspend fun games(token: String, status: GameStatus = GameStatus.ACTIVE): List<GameView> =
        backendCall {
            client.http.get("v1/games") {
                bearerAuth(token)
                parameter("status", status.name.lowercase())
            }.body()
        }

    public suspend fun game(token: String, gameId: String): GameView = client.getAs(
        token,
        "v1/games/${gameId.encodeURLPathPart()}",
    )

    /** Idempotent per [ply]: sending it again after a lost response is safe. */
    public suspend fun move(token: String, gameId: String, ply: Int, uci: String): GameView =
        client.postAs(token, "v1/games/${gameId.encodeURLPathPart()}/moves", MoveRequest(ply, uci))

    public suspend fun resign(token: String, gameId: String): GameView =
        client.postEmptyAs(token, "v1/games/${gameId.encodeURLPathPart()}/resign")

    /** Offers a draw, or agrees to the opponent's offer. */
    public suspend fun offerDraw(token: String, gameId: String): GameView =
        client.postEmptyAs(token, "v1/games/${gameId.encodeURLPathPart()}/draw-offer")

    public suspend fun declineDraw(token: String, gameId: String): GameView =
        client.postEmptyAs(token, "v1/games/${gameId.encodeURLPathPart()}/draw-decline")

    public suspend fun react(token: String, gameId: String, reactionId: String): Unit =
        client.postAs(token, "v1/games/${gameId.encodeURLPathPart()}/reactions", ReactionRequest(reactionId))

    /** For [OnlineEvents]: browsers cannot send the token when opening a WebSocket. */
    public suspend fun eventTicket(token: String): EventTicket = client.postEmptyAs(token, "v1/events/ticket")
}
