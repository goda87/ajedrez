package com.goda87.ajedrez.play.domain

import com.goda87.ajedrez.chess.Game
import kotlinx.coroutines.flow.StateFlow

/** A pass-and-play game on this device, plus how it is shown. */
public data class LocalGame(
    val game: Game = Game.new(),
    /** Turn the board towards whoever has to move. */
    val rotateBoard: Boolean = true,
)

/** The game in progress (resumed after a restart) and the archive of earlier ones. */
public interface LocalGameRepository {
    /** The current game; a fresh one if nothing was saved. */
    public val current: StateFlow<LocalGame>

    public suspend fun save(game: LocalGame)

    /** Finished or abandoned games, most recent first. */
    public suspend fun archived(): List<Game>

    public suspend fun archive(game: Game)
}
