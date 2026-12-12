package com.goda87.ajedrez.network

import kotlin.test.Test
import kotlin.test.assertEquals

class RedactTicketsTest {
    @Test
    fun ticketsNeverReachTheLogs() {
        assertEquals(
            "REQUEST: wss://api.test/v1/events?ticket=*** METHOD: GET",
            redactTickets("REQUEST: wss://api.test/v1/events?ticket=abc-DEF_123 METHOD: GET"),
        )
        assertEquals("GET /v1/games?status=active", redactTickets("GET /v1/games?status=active"))
    }
}
