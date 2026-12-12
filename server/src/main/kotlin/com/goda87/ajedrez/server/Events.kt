package com.goda87.ajedrez.server

import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/**
 * Live events per profile, in memory: one server process (ADR-0007). Nothing is replayed: an app that (re)connects
 * gets [ServerEvent.Ready] and reloads the REST state, so an event lost while it was away costs nothing.
 */
class EventHub {
    private val streams = ConcurrentHashMap<String, MutableSharedFlow<ServerEvent>>()

    fun events(profileId: String): SharedFlow<ServerEvent> = streams.computeIfAbsent(profileId) {
        // A slow device drops its oldest events rather than holding up the player who moved.
        MutableSharedFlow(extraBufferCapacity = BUFFER, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    }

    fun publish(profileId: String, event: ServerEvent) {
        streams[profileId]?.tryEmit(event)
    }

    fun publish(events: List<Pair<String, ServerEvent>>) = events.forEach { (profile, event) ->
        publish(profile, event)
    }

    private companion object {
        const val BUFFER = 64
    }
}

/**
 * Browsers cannot send `Authorization` when opening a WebSocket, so the app trades its token for a ticket over
 * REST and opens `WS /v1/events?ticket=…`. A ticket lasts [LIFETIME], works once and lives only in memory; the
 * query string never reaches the logs (they keep the path only).
 */
class EventTickets(private val clock: Clock) {
    private val random = SecureRandom()
    private val tickets = ConcurrentHashMap<String, Pair<DevicePrincipal, Long>>()

    fun issue(principal: DevicePrincipal): EventTicket {
        val now = clock.now().toEpochMilliseconds()
        tickets.entries.removeIf { it.value.second <= now }
        val ticket = ByteArray(TICKET_BYTES).also(random::nextBytes)
            .let(Base64.getUrlEncoder().withoutPadding()::encodeToString)
        val expiresAt = (clock.now() + LIFETIME).toEpochMilliseconds()
        tickets[DeviceTokens.hash(ticket)] = principal to expiresAt
        return EventTicket(ticket, expiresAt)
    }

    fun redeem(ticket: String): DevicePrincipal? {
        val (principal, expiresAt) = tickets.remove(DeviceTokens.hash(ticket)) ?: return null
        return principal.takeIf { expiresAt > clock.now().toEpochMilliseconds() }
    }

    companion object {
        val LIFETIME = 30.seconds
        private const val TICKET_BYTES = 32
    }
}
