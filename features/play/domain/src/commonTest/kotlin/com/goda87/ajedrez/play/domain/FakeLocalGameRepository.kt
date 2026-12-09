package com.goda87.ajedrez.play.domain

import com.goda87.ajedrez.chess.Game
import kotlinx.coroutines.flow.MutableStateFlow

class FakeLocalGameRepository(initial: LocalGame = LocalGame()) : LocalGameRepository {
    override val current = MutableStateFlow(initial)
    val archive = mutableListOf<ArchivedGame>()

    override suspend fun save(game: LocalGame) {
        current.value = game
    }

    override suspend fun archived(): List<ArchivedGame> = archive.toList()

    override suspend fun archive(game: ArchivedGame) {
        archive.add(0, game)
    }
}
