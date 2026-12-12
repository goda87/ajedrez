package com.goda87.ajedrez.apiclient

import app.cash.turbine.test
import com.goda87.ajedrez.api.GameMode
import com.goda87.ajedrez.api.ServerEvent
import com.goda87.ajedrez.logging.NoOpLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest

class OnlineEventsTest {
    private val noJitter = Backoff(jitter = { 1.0 })

    @Test
    fun theWaitDoublesUpToThirtySeconds() {
        assertEquals(
            listOf(1, 2, 4, 8, 16, 30, 30).map { it.seconds },
            (0..6).map(noJitter::delayFor),
        )
        assertEquals(30.seconds, noJitter.delayFor(1_000), "no overflow")
        assertEquals(800.milliseconds, Backoff(jitter = { 0.8 }).delayFor(0))
    }

    @Test
    fun failuresAreRetriedWithGrowingWaitsAndReadyResetsThem() = runTest {
        val attempts = mutableListOf<Long>()
        var calls = 0
        reconnecting(noJitter, NoOpLogger) { onEvent ->
            attempts += currentTime
            calls++
            when (calls) {
                1, 2 -> {
                    error("network down")
                }

                3 -> {
                    onEvent(ServerEvent.Ready)
                }

                4 -> {
                    error("dropped again")
                }

                else -> {
                    onEvent(ServerEvent.Ready)
                    awaitCancellation()
                }
            }
        }.test {
            assertEquals(OnlineSignal.Event(ServerEvent.Ready), awaitItem())
            assertEquals(OnlineSignal.Event(ServerEvent.Ready), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        // Waits: 1 s, 2 s, then (after ready ended normally) 1 s again, then 2 s after the next failure.
        assertEquals(listOf(0L, 1_000, 3_000, 4_000, 6_000), attempts)
    }

    @Test
    fun aRevokedSessionEndsTheStream() = runTest {
        reconnecting(noJitter, NoOpLogger) { onEvent ->
            onEvent(ServerEvent.GameModeChanged("g", GameMode.TURN))
            throw ApiException(401, "unauthorized")
        }.test {
            assertEquals(OnlineSignal.Event(ServerEvent.GameModeChanged("g", GameMode.TURN)), awaitItem())
            assertEquals(OnlineSignal.SessionEnded, awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun closingTheOnlineGateEndsTheStreamQuietly() = runTest {
        reconnecting(noJitter, NoOpLogger) { throw OnlineDisabledException() }.test { awaitComplete() }
    }

    @Test
    fun theEventsUrlUsesWebSocketSchemes() {
        assertEquals("wss://api.test/v1/events?ticket=a%2Bb", eventsUrl("https://api.test/", "a+b"))
        assertEquals("ws://localhost:8080/v1/events?ticket=t", eventsUrl("http://localhost:8080", "t"))
    }
}
