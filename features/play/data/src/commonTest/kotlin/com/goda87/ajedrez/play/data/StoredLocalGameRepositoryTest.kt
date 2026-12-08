package com.goda87.ajedrez.play.data

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.GameResult
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.play.domain.LocalGame
import com.goda87.ajedrez.storage.InMemoryKeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

class StoredLocalGameRepositoryTest {
    private val store = InMemoryKeyValueStore()

    private fun TestScope.repository() =
        StoredLocalGameRepository(store, StandardTestDispatcher(testScheduler), NoOpLogger)

    private fun game(vararg san: String): Game = san.fold(Game.new()) { g, m -> g.playSan(m) }

    @Test
    fun currentGameSurvivesARestart() = runTest {
        val saved = LocalGame(game("e4", "e5", "Nf3"), rotateBoard = false)
        repository().save(saved)
        assertEquals(saved, repository().current.value)
    }

    @Test
    fun manualResultsAndCustomStartsAreRestored() = runTest {
        val start = Position.fromFen("4k3/8/8/8/8/8/4P3/4K3 w - - 0 1")
        val resigned = LocalGame(Game.new(start).playSan("e4").resign(Side.BLACK))
        repository().save(resigned)
        val restored = repository().current.value
        assertEquals(GameResult.Resignation(Side.WHITE), restored.game.result)
        assertEquals(start, restored.game.initialPosition)
    }

    @Test
    fun corruptDataFallsBackToANewGame() = runTest {
        store.putString("play.current", "{not json")
        assertEquals(LocalGame(), repository().current.value)
        store.putString("play.current", """{"game":{"initialFen":"${Position.START_FEN}","moves":["e2e5"]}}""")
        assertEquals(LocalGame(), repository().current.value)
    }

    @Test
    fun archiveKeepsMostRecentFirst() = runTest {
        val repo = repository()
        repo.archive(game("d4"))
        repo.archive(game("e4"))
        assertEquals(listOf(listOf("e4"), listOf("d4")), repo.archived().map { it.sanMoves })
    }
}
