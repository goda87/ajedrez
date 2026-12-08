package com.goda87.ajedrez.play.domain

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Side
import dev.zacsweers.metro.Inject
import kotlin.random.Random
import kotlinx.coroutines.flow.StateFlow

@Inject
public class ObserveLocalGameUseCase(private val repository: LocalGameRepository) {
    public operator fun invoke(): StateFlow<LocalGame> = repository.current
}

/** Plays a person's [move] if it is legal and it is a person's turn; returns whether it was played. */
@Inject
public class PlayMoveUseCase(private val repository: LocalGameRepository) {
    public suspend operator fun invoke(move: Move): Boolean {
        val current = repository.current.value
        if (current.game.position.sideToMove !in current.humanSides || !current.game.position.isLegal(move)) {
            return false
        }
        repository.save(current.copy(game = current.game.play(move)))
        return true
    }
}

/**
 * Lets the bot move if it is its turn. The move is only played if the game did not change while the bot was
 * thinking (an undo or a new game in the meantime). Returns whether a move was played.
 */
@Inject
public class PlayBotMoveUseCase(
    private val repository: LocalGameRepository,
    private val bots: BotPlayer,
) {
    public suspend operator fun invoke(): Boolean {
        val before = repository.current.value
        val opponent = before.opponent
        if (opponent !is Opponent.Bot || !before.isBotTurn) return false
        val move = bots.chooseMove(opponent.botId, before.game)
        val now = repository.current.value
        val stillValid = now.game === before.game && now.game.position.isLegal(move)
        if (stillValid) repository.save(now.copy(game = now.game.play(move)))
        return stillValid
    }
}

/**
 * Takes back the last move, or reopens a resigned/agreed game. Against a bot it takes back the bot's reply too,
 * so it is the person's turn again.
 */
@Inject
public class UndoMoveUseCase(private val repository: LocalGameRepository) {
    public suspend operator fun invoke() {
        val current = repository.current.value
        var game = current.game
        val wasOver = game.isOver
        game = game.undo()
        val opponent = current.opponent
        if (!wasOver && opponent is Opponent.Bot) {
            // Back to a position where the person moves, unless that would go past the start.
            while (game.moves.isNotEmpty() && game.position.sideToMove == opponent.botSide) game = game.undo()
        }
        repository.save(current.copy(game = game))
    }
}

/** Ways a player can end a game before mate. */
public enum class GameEnding {
    /** The person resigns: the side to move in pass and play, the person's side against a bot. */
    RESIGNATION,

    /** Both players agree to a draw (pass and play only). */
    DRAW_BY_AGREEMENT,
}

@Inject
public class EndGameUseCase(private val repository: LocalGameRepository) {
    public suspend operator fun invoke(ending: GameEnding) {
        val current = repository.current.value
        if (current.game.isOver) return
        val opponent = current.opponent
        val ended = when (ending) {
            GameEnding.RESIGNATION -> {
                val loser = if (opponent is Opponent.Bot) opponent.humanSide else current.game.position.sideToMove
                current.game.resign(loser)
            }

            GameEnding.DRAW_BY_AGREEMENT -> {
                if (opponent is Opponent.Bot) return
                current.game.agreeDraw()
            }
        }
        repository.save(current.copy(game = ended))
    }
}

/** Who the person wants to play with in a new game. */
public sealed interface NewGameChoice {
    public data object PassAndPlay : NewGameChoice

    /** [humanSide] `null` = random. */
    public data class AgainstBot(val botId: String, val humanSide: Side?) : NewGameChoice
}

/** Archives the current game if anything was played, then starts a new one, keeping the display options. */
@Inject
public class StartNewGameUseCase(private val repository: LocalGameRepository) {
    public suspend operator fun invoke(choice: NewGameChoice = NewGameChoice.PassAndPlay, random: Random = Random) {
        val current = repository.current.value
        if (current.game.moves.isNotEmpty()) repository.archive(current.game)
        val opponent = when (choice) {
            NewGameChoice.PassAndPlay -> {
                Opponent.Human
            }

            is NewGameChoice.AgainstBot -> {
                val human = choice.humanSide ?: if (random.nextBoolean()) Side.WHITE else Side.BLACK
                Opponent.Bot(choice.botId, human.opposite)
            }
        }
        repository.save(LocalGame(game = Game.new(), rotateBoard = current.rotateBoard, opponent = opponent))
    }
}

@Inject
public class SetRotateBoardUseCase(private val repository: LocalGameRepository) {
    public suspend operator fun invoke(rotate: Boolean) {
        repository.save(repository.current.value.copy(rotateBoard = rotate))
    }
}

@Inject
public class ListBotsUseCase(private val bots: BotPlayer) {
    public operator fun invoke(): List<BotInfo> = bots.bots
}
