package com.goda87.ajedrez.play.presentation

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Square
import com.goda87.ajedrez.chessboard.ArrowKind
import com.goda87.ajedrez.chessboard.BoardArrow
import com.goda87.ajedrez.chessboard.SquareHighlight
import com.goda87.ajedrez.coach.Coach
import com.goda87.ajedrez.coach.CoachReview
import com.goda87.ajedrez.coach.MoveClass
import com.goda87.ajedrez.coach.Threats
import com.goda87.ajedrez.play.domain.CoachSettings
import com.goda87.ajedrez.play.domain.CoachWarnings
import com.goda87.ajedrez.play.domain.LocalGame
import com.goda87.ajedrez.play.domain.Opponent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * What the coach is saying, and about which game. Hints and warnings belong to one exact [Game] (compared by
 * identity: an undo followed by another move is a different game) and disappear when it changes; praise stays until
 * the next review.
 */
internal data class CoachState(
    val message: CoachMessage = CoachMessage.Ready,
    val messageGame: Game? = null,
    val reviewing: Boolean = false,
    /** The last game whose last move was reviewed, so a move is reviewed once even if the screen is recreated. */
    val reviewed: Game? = null,
)

/** The in-game coach's turns: review the person's move before the bot answers, warn, praise and hint. */
internal class CoachTurns(private val coach: Coach, private val settings: StateFlow<CoachSettings>) {
    private val _state = MutableStateFlow(CoachState())
    val state: StateFlow<CoachState> = _state.asStateFlow()

    fun onGameChanged(game: Game) = _state.update { current ->
        val stale = current.messageGame != null && current.messageGame !== game
        if (stale) current.copy(message = CoachMessage.Ready, messageGame = null) else current
    }

    /**
     * Reviews the person's last move if the coach is on and it was not reviewed yet. Returns whether the bot may
     * answer now: `false` while a warning waits for the person.
     */
    suspend fun reviewBeforeBot(local: LocalGame): Boolean {
        val bot = local.opponent as? Opponent.Bot ?: return true
        val game = local.game
        val move = game.lastMove
        val before = game.positions.getOrNull(game.positions.size - 2)
        val pending = settings.value.enabled && move != null && before != null &&
            before.sideToMove == bot.humanSide && _state.value.reviewed !== game
        if (!pending) return true
        _state.update { it.copy(reviewing = true) }
        val review = try {
            coach.review(
                checkNotNull(before),
                checkNotNull(move),
                game.moves.getOrNull(game.moves.size - PLIES_PER_MOVE - 1),
            )
        } finally {
            _state.update { it.copy(reviewing = false, reviewed = game) }
        }
        val warn = !game.isOver && review.verdict.classification in settings.value.warnings.classes
        val message = if (warn) review.warning() else review.praise()
        _state.update { it.copy(message = message, messageGame = if (warn) game else null) }
        return !warn
    }

    fun dismissWarning() = _state.update { it.copy(message = CoachMessage.Ready, messageGame = null) }

    /** Level 1 names the piece, 2 marks the square, 3 draws the arrow. */
    suspend fun nextHint(local: LocalGame) {
        val game = local.game
        val humanSide = (local.opponent as? Opponent.Bot)?.humanSide
        if (!settings.value.enabled || game.isOver || game.position.sideToMove != humanSide) return
        val current = (_state.value.message as? CoachMessage.Hint)?.takeIf { _state.value.messageGame === game }
        val move = current?.move ?: coach.bestMove(game.position)
        val piece = move?.let { game.position[it.from]?.type } ?: return
        val level = ((current?.level ?: 0) + 1).coerceAtMost(MAX_HINT_LEVEL)
        _state.update { it.copy(message = CoachMessage.Hint(level, move, piece), messageGame = game) }
    }

    private fun CoachReview.warning(): CoachMessage =
        CoachMessage.Warning(verdict.classification, motifs.firstOrNull { !it.isGood })

    private fun CoachReview.praise(): CoachMessage {
        val classification = verdict.classification
        val goodMotif = motifs.firstOrNull { it.isGood }
        return when {
            classification == MoveClass.BRILLIANT -> CoachMessage.Praise(classification, null)
            classification <= MoveClass.GOOD && goodMotif != null -> CoachMessage.Praise(classification, goodMotif)
            classification == MoveClass.BEST -> CoachMessage.Praise(classification, null)
            else -> CoachMessage.Ready
        }
    }

    private val CoachWarnings.classes: Set<MoveClass>
        get() = when (this) {
            CoachWarnings.ALWAYS -> setOf(MoveClass.MISTAKE, MoveClass.BLUNDER, MoveClass.MISSED_WIN)
            CoachWarnings.BLUNDERS -> setOf(MoveClass.BLUNDER)
            CoachWarnings.NEVER -> emptySet()
        }

    private companion object {
        const val PLIES_PER_MOVE = 2
        const val MAX_HINT_LEVEL = 3
    }
}

/** Adds the coach to a game against a bot: its panel, the hint and threat marks, and what a warning unlocks. */
internal fun PlayUiState.withCoach(local: LocalGame, settings: CoachSettings, coach: CoachState): PlayUiState {
    val bot = local.opponent as? Opponent.Bot
    if (!settings.enabled || bot == null) return this
    val game = local.game
    val warning = coach.message is CoachMessage.Warning
    val personToMove = !game.isOver && game.position.sideToMove == bot.humanSide
    val hint = coach.message as? CoachMessage.Hint
    val threats = if (settings.showThreats && personToMove) {
        Threats.against(game.position, bot.humanSide).map { BoardArrow(it.attacker, it.square, ArrowKind.THREAT) }
    } else {
        emptyList()
    }
    return copy(
        board = board.copy(
            arrows = board.arrows + threats + hint.arrows(),
            highlights = board.highlights + hint.squares(),
        ),
        // The bot waits for the person: they may take the move back, and the bot is not "thinking".
        canUndo = canUndo || warning,
        bot = if (warning) this.bot?.copy(mood = BotMood.WAITING) else this.bot,
        coach = CoachUi(
            // Once the game is over, hints are pointless: the coach invites to the review instead.
            message = if (game.isOver && (coach.message is CoachMessage.Ready || hint != null)) {
                CoachMessage.GameOver
            } else {
                coach.message
            },
            canAskHint = personToMove && !coach.reviewing && (hint?.level ?: 0) < HintLevels.ARROW,
            isReviewing = coach.reviewing,
        ),
    )
}

private fun CoachMessage.Hint?.arrows(): List<BoardArrow> =
    if (this != null &&
        level >= HintLevels.ARROW
    ) {
        listOf(BoardArrow(move.from, move.to, ArrowKind.HINT))
    } else {
        emptyList()
    }

private fun CoachMessage.Hint?.squares(): Map<Square, SquareHighlight> = when {
    this == null -> emptyMap()
    level >= HintLevels.SQUARE -> mapOf(move.from to SquareHighlight.HINT, move.to to SquareHighlight.HINT)
    else -> mapOf(move.from to SquareHighlight.HINT)
}

private object HintLevels {
    const val SQUARE = 2
    const val ARROW = 3
}
