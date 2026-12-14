package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.EventTicket
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * [TicketBox] for a host that runs one request at a time (a Durable Object); Ktor's `EventTickets` is the
 * thread-safe one. Tickets live in memory for [LIFETIME]: a Durable Object that hibernated in between loses them,
 * and the app simply asks again.
 */
public class SingleThreadTickets(private val clock: Clock) : TicketBox {
    private val tickets = mutableMapOf<String, Pair<DevicePrincipal, Long>>()

    override fun issue(principal: DevicePrincipal): EventTicket {
        val now = clock.now().toEpochMilliseconds()
        tickets.entries.removeAll { it.value.second <= now }
        val ticket = SecureRandom.token(TICKET_BYTES)
        val expiresAt = now + LIFETIME.inWholeMilliseconds
        tickets[DeviceTokens.hash(ticket)] = principal to expiresAt
        return EventTicket(ticket, expiresAt)
    }

    override fun redeem(ticket: String): DevicePrincipal? {
        val (principal, expiresAt) = tickets.remove(DeviceTokens.hash(ticket)) ?: return null
        return principal.takeIf { expiresAt > clock.now().toEpochMilliseconds() }
    }

    public companion object {
        public val LIFETIME: Duration = 30.seconds
        private const val TICKET_BYTES = 32
    }
}
