package com.goda87.ajedrez.apiclient

import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.ServerEvent
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.network.AppJson
import com.goda87.ajedrez.network.NetworkConfig
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.http.encodeURLParameter
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.min
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.serialization.SerializationException

/** What the event stream tells the app. */
public sealed interface OnlineSignal {
    /** An event from the server. [ServerEvent.Ready] comes on every (re)connection: reload the REST state then. */
    public data class Event(val event: ServerEvent) : OnlineSignal

    /** The session is gone (revoked, signed out, profile deleted). The stream ends after this. */
    public data object SessionEnded : OnlineSignal
}

/**
 * The live events of one profile (`WS /v1/events`). It reconnects by itself, waiting longer after each failure
 * ([Backoff]), until the collector stops, the session ends ([OnlineSignal.SessionEnded]) or the adult closes the
 * online gate (the flow then completes).
 */
@Inject
@SingleIn(AppScope::class)
public class OnlineEvents(
    private val api: GamesApi,
    private val client: ApiClient,
    private val config: NetworkConfig,
    private val logger: Logger,
) {
    /**
     * The whole loop — ticket requests, sockets and the waits between them — runs inside [ApiClient.whileOnline]:
     * closing the online gate stops it at once, even mid-wait, and the flow completes.
     */
    public fun events(token: String): Flow<OnlineSignal> = channelFlow {
        try {
            client.whileOnline {
                reconnecting(Backoff(), logger) { onEvent -> connect(token, onEvent) }.collect { send(it) }
            }
        } catch (_: OnlineDisabledException) {
            // The adult closed the gate: the stream simply ends.
        }
    }

    private suspend fun connect(token: String, onEvent: suspend (ServerEvent) -> Unit) {
        val ticket = api.eventTicket(token)
        client.http.webSocket(eventsUrl(config.baseUrl, ticket.ticket)) {
            for (frame in incoming) {
                decodeEvent(frame)?.let { onEvent(it) }
            }
            // The server closes with 1008 when the session is revoked: that is the end, not a dropped line.
            if (closeReason.await()?.code == CloseReason.Codes.VIOLATED_POLICY.code) {
                throw ApiException(UNAUTHORIZED, ErrorCodes.UNAUTHORIZED)
            }
        }
    }
}

/** An event, or `null` for anything else — including an event a newer server knows and this app does not. */
private fun decodeEvent(frame: Frame): ServerEvent? = (frame as? Frame.Text)?.let {
    try {
        AppJson.decodeFromString(ServerEvent.serializer(), it.readText())
    } catch (_: SerializationException) {
        null
    }
}

/** `https://host/` → `wss://host/v1/events?ticket=…` (and `http` → `ws` for a local server). */
internal fun eventsUrl(baseUrl: String, ticket: String): String {
    val base = baseUrl.replaceFirst(Regex("^http"), "ws").let { if (it.endsWith("/")) it else "$it/" }
    return "${base}v1/events?ticket=${ticket.encodeURLParameter()}"
}

/**
 * How long to wait before reconnecting: doubling from [base] up to [cap], spread by ±20 % so devices do not
 * stampede.
 */
internal class Backoff(
    private val base: Duration = 1.seconds,
    private val cap: Duration = 30.seconds,
    private val jitter: () -> Double = { Random.nextDouble(JITTER_MIN, JITTER_MAX) },
) {
    fun delayFor(attempt: Int): Duration = min(
        cap.inWholeMilliseconds,
        base.inWholeMilliseconds shl min(attempt, MAX_SHIFT),
    )
        .let { (it * jitter()).toLong() }
        .let { Duration.parse("${it}ms") }

    private companion object {
        const val JITTER_MIN = 0.8
        const val JITTER_MAX = 1.2
        const val MAX_SHIFT = 16
    }
}

/**
 * Runs [connect] again and again. A connection that got as far as [ServerEvent.Ready] resets the backoff; a 401
 * ends the stream with [OnlineSignal.SessionEnded]; closing the online gate ends it quietly.
 */
internal fun reconnecting(
    backoff: Backoff,
    logger: Logger,
    connect: suspend (onEvent: suspend (ServerEvent) -> Unit) -> Unit,
): Flow<OnlineSignal> = channelFlow {
    var attempt = 0
    while (true) {
        try {
            connect { event ->
                if (event == ServerEvent.Ready) attempt = 0
                send(OnlineSignal.Event(event))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: OnlineDisabledException) {
            return@channelFlow
        } catch (refused: ApiException) {
            if (refused.isUnauthorized) {
                send(OnlineSignal.SessionEnded)
                return@channelFlow
            }
            logger.warn(TAG, "Event stream refused: ${refused.code}")
        } catch (
            @Suppress("TooGenericExceptionCaught") failure: Exception,
        ) {
            // Network errors differ per engine; any of them means "try again later".
            logger.warn(TAG, "Event stream dropped", failure)
        }
        delay(backoff.delayFor(attempt++))
    }
}

private const val TAG = "OnlineEvents"
private const val UNAUTHORIZED = 401
