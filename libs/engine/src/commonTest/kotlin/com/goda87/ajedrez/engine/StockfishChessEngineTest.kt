package com.goda87.ajedrez.engine

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.engine.uci.UciInfo
import com.goda87.ajedrez.engine.uci.UciSearchResult
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class StockfishChessEngineTest {
    private fun TestScope.engine(backend: FakeUciBackend) =
        StockfishChessEngine(backend, StandardTestDispatcher(testScheduler))

    private fun info(multiPv: Int, cp: Int?, pv: String, depth: Int = 10, bound: Boolean = false) =
        UciInfo(depth, multiPv, cp, null, bound, pv.split(' '))

    @Test
    fun bestMoveSendsTheWholeGameAndParsesTheAnswer() = runTest {
        val backend = FakeUciBackend { UciSearchResult("g1f3", emptyList()) }
        val game = Game.new().playSan("e4").playSan("e5")

        val move = engine(backend).bestMove(game, SearchLimits(depth = 5))

        assertEquals(Move.parseUci("g1f3"), move)
        assertEquals(listOf("e2e4", "e7e5"), backend.positions.single().moves)
        assertEquals(Position.START_FEN, backend.positions.single().fen)
        assertEquals(5, backend.gos.single().depth)
    }

    @Test
    fun eloIsClampedAndOptionsAreOnlySentWhenTheyChange() = runTest {
        val backend = FakeUciBackend { UciSearchResult("e2e4", emptyList()) }
        val engine = engine(backend)

        engine.bestMove(Game.new(), SearchLimits(depth = 1), elo = 800)
        engine.bestMove(Game.new(), SearchLimits(depth = 1), elo = 800)

        assertEquals(
            listOf("UCI_LimitStrength" to "true", "UCI_Elo" to "1320", "MultiPV" to "1"),
            backend.options,
        )
    }

    @Test
    fun anIllegalAnswerIsAnError() = runTest {
        val backend = FakeUciBackend { UciSearchResult("e2e5", emptyList()) }
        assertFailsWith<IllegalStateException> { engine(backend).bestMove(Game.new(), SearchLimits(depth = 1)) }
    }

    @Test
    fun analyseKeepsTheDeepestExactLinePerSlot() = runTest {
        val backend = FakeUciBackend {
            UciSearchResult(
                "e2e4",
                listOf(
                    info(1, 20, "d2d4", depth = 5),
                    info(2, 10, "e2e4", depth = 5),
                    info(1, 35, "e2e4 e7e5", depth = 6),
                    info(1, 90, "g1f3", depth = 7, bound = true),
                    info(2, 30, "d2d4 d7d5", depth = 6),
                ),
            )
        }

        val lines = engine(backend).analyse(Position.START, SearchLimits(depth = 6), lines = 2)

        assertEquals(listOf("e2e4", "d2d4"), lines.map { it.firstMove.uci })
        assertEquals(EngineScore.Centipawns(35), lines[0].score)
        assertEquals(2, lines[1].moves.size)
        assertTrue("MultiPV" to "2" in backend.options)
    }

    @Test
    fun analyseStopsThePvAtTheFirstIllegalMove() = runTest {
        val backend =
            FakeUciBackend {
                UciSearchResult("e2e4", listOf(info(1, 0, "e2e4 e2e4").copy(centipawns = null, mate = 3)))
            }

        val line = engine(backend).analyse(Position.START, SearchLimits(depth = 1)).single()

        assertEquals(listOf("e2e4"), line.moves.map { it.uci })
        assertEquals(EngineScore.Mate(3), line.score)
    }

    @Test
    fun analyseOfAFinishedPositionIsEmpty() = runTest {
        val mated = Position.fromFen("7k/6Q1/6K1/8/8/8/8/8 b - - 0 1")
        val backend = FakeUciBackend { error("must not search") }
        assertEquals(emptyList(), engine(backend).analyse(mated, SearchLimits(depth = 1)))
    }

    @Test
    fun cancellingStopsTheEngineAndLeavesItUsable() = runTest {
        val backend = FakeUciBackend { UciSearchResult("e2e4", emptyList()) }.apply { hang = true }
        val engine = engine(backend)

        val search = async { engine.bestMove(Game.new(), SearchLimits()) }
        backend.searchStarted.await()
        search.cancel()
        assertFailsWith<CancellationException> { search.await() }
        assertEquals(1, backend.stops)

        backend.hang = false
        assertEquals("e2e4", engine.bestMove(Game.new(), SearchLimits(depth = 1)).uci)
        assertEquals(12, backend.gos.first().depth, "empty limits fall back to the default depth")
    }

    @Test
    fun cancellingBeforeTheSearchIsSentDoesNotSendIt() = runTest {
        val backend = FakeUciBackend { UciSearchResult("e2e4", emptyList()) }
        val ready = CompletableDeferred<Unit>()
        backend.optionsReady = ready
        val engine = engine(backend)

        val search = async { engine.bestMove(Game.new(), SearchLimits(depth = 1)) }
        backend.optionStarted.await()
        search.cancel()
        ready.complete(Unit)
        assertFailsWith<CancellationException> { search.await() }
        assertTrue(backend.gos.isEmpty(), "a stop before go would be ignored and the engine would think for nothing")
    }

    @Test
    fun aFailedSearchSendsTheOptionsAgain() = runTest {
        var fail = true
        val backend = FakeUciBackend { if (fail) error("worker crashed") else UciSearchResult("e2e4", emptyList()) }
        val engine = engine(backend)

        assertFailsWith<IllegalStateException> { engine.bestMove(Game.new(), SearchLimits(depth = 1), elo = 1500) }
        fail = false
        engine.bestMove(Game.new(), SearchLimits(depth = 1), elo = 1500)

        assertEquals(2, backend.options.count { it == "UCI_Elo" to "1500" }, "a restarted engine is at full strength")
    }

    @Test
    fun aSearchThatFailsWhileTheCallerGivesUpSendsTheOptionsAgain() = runTest {
        var fail = true
        val backend = FakeUciBackend { if (fail) error("worker crashed") else UciSearchResult("e2e4", emptyList()) }
            .apply { hang = true }
        val engine = engine(backend)

        val search = async { engine.bestMove(Game.new(), SearchLimits(depth = 1), elo = 1500) }
        backend.searchStarted.await()
        // Cancelled, and the stop makes the crashed worker fail: the caller only joins and never sees the error.
        search.cancel()
        assertFailsWith<CancellationException> { search.await() }
        fail = false
        backend.hang = false
        engine.bestMove(Game.new(), SearchLimits(depth = 1), elo = 1500)

        assertEquals(2, backend.options.count { it == "UCI_Elo" to "1500" }, "a restarted engine is at full strength")
    }
}
