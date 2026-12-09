package com.goda87.ajedrez.play.domain

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Side
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.StateFlow

@Inject
public class ObserveLocalGameUseCase(private val repository: LocalGameRepository) {
    public operator fun invoke(): StateFlow<LocalGame> = repository.current
}

/** Plays [move] if the game is not over and the move is legal; returns whether it was played. */
@Inject
public class PlayMoveUseCase(private val repository: LocalGameRepository) {
    public suspend operator fun invoke(move: Move): Boolean {
        val current = repository.current.value
        if (current.game.isOver || !current.game.position.isLegal(move)) return false
        repository.save(current.copy(game = current.game.play(move)))
        return true
    }
}

/** Takes back the last move (or reopens a resigned/agreed game). */
@Inject
public class UndoMoveUseCase(private val repository: LocalGameRepository) {
    public suspend operator fun invoke() {
        val current = repository.current.value
        repository.save(current.copy(game = current.game.undo()))
    }
}

/** Ways a player can end a game before mate. */
public enum class GameEnding {
    /** The side to move resigns. */
    RESIGNATION,

    /** Both players agree to a draw. */
    DRAW_BY_AGREEMENT,
}

@Inject
public class EndGameUseCase(private val repository: LocalGameRepository) {
    public suspend operator fun invoke(ending: GameEnding) {
        val current = repository.current.value
        if (current.game.isOver) return
        val ended = when (ending) {
            GameEnding.RESIGNATION -> current.game.resign(current.game.position.sideToMove)
            GameEnding.DRAW_BY_AGREEMENT -> current.game.agreeDraw()
        }
        repository.save(current.copy(game = ended))
    }
}

/** Archives the current game if anything was played, then starts a new one with the same display options. */
@Inject
public class StartNewGameUseCase(private val repository: LocalGameRepository) {
    public suspend operator fun invoke() {
        val current = repository.current.value
        if (current.game.moves.isNotEmpty()) repository.archive(current.game)
        repository.save(LocalGame(game = Game.new(), rotateBoard = current.rotateBoard))
    }
}

@Inject
public class SetRotateBoardUseCase(private val repository: LocalGameRepository) {
    public suspend operator fun invoke(rotate: Boolean) {
        repository.save(repository.current.value.copy(rotateBoard = rotate))
    }
}

/** Side shown at the bottom of the board. */
public val LocalGame.orientation: Side
    get() = if (rotateBoard) game.position.sideToMove else Side.WHITE
