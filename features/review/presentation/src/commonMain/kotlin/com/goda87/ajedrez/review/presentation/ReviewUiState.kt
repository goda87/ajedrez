package com.goda87.ajedrez.review.presentation

import com.goda87.ajedrez.chess.GameResult
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chessboard.ArrowKind
import com.goda87.ajedrez.chessboard.BoardArrow
import com.goda87.ajedrez.chessboard.BoardUiState
import com.goda87.ajedrez.chessboard.SquareHighlight
import com.goda87.ajedrez.coach.GameAnalysis
import com.goda87.ajedrez.coach.Motif
import com.goda87.ajedrez.coach.Motifs
import com.goda87.ajedrez.coach.MoveClass
import com.goda87.ajedrez.coach.MoveContext
import com.goda87.ajedrez.coach.MoveVerdict
import com.goda87.ajedrez.review.domain.KeyMoments
import com.goda87.ajedrez.review.domain.Opening
import kotlin.math.roundToInt

internal sealed interface ReviewUiState {
    data object Loading : ReviewUiState

    data object NotFound : ReviewUiState

    /** The game could not be read. */
    data object Error : ReviewUiState

    data class Ready(
        val white: String?,
        val black: String?,
        val result: GameResult?,
        val opening: Opening?,
        /** 0–1 while the engine goes through the game; `null` once the analysis is there. */
        val progress: Float?,
        /** Rounded, `null` before the analysis or for a side that made no move. */
        val whiteAccuracy: Int?,
        val blackAccuracy: Int?,
        val board: BoardUiState,
        /** Moves shown on the board: 0 is the starting position. */
        val ply: Int,
        val plies: Int,
        val moves: List<ReviewMoveUi>,
        /** The move that led to the board, with the coach's words; `null` at the start. */
        val selected: SelectedMoveUi?,
        /** White's winning chances, 0–1, after each ply (index 0: the start). Empty before the analysis. */
        val evals: List<Float>,
        val moments: List<KeyMomentUi>,
        val retry: RetryUi?,
        /** The engine could not go through the game: the moves can still be stepped through, and it can try again. */
        val analysisFailed: Boolean = false,
    ) : ReviewUiState
}

/** [number]: "1." before a white move, "1..." for a first black move, `null` otherwise. */
internal data class ReviewMoveUi(
    val number: String?,
    val san: String,
    val classification: MoveClass?,
    val isSelected: Boolean,
)

internal data class SelectedMoveUi(
    val number: String,
    val san: String,
    val mover: Side,
    val classification: MoveClass?,
    val motif: Motif?,
    /** The engine's choice, when the move was a slip and something else was better. */
    val bestSan: String?,
)

/** [index]: the move in the game (0-based). */
internal data class KeyMomentUi(
    val index: Int,
    val number: String,
    val san: String,
    val mover: Side,
    val classification: MoveClass,
    val motif: Motif?,
)

internal enum class RetryStatus { TRYING, CHECKING, SOLVED, WRONG }

internal data class RetryUi(
    val moment: KeyMomentUi,
    val status: RetryStatus,
    /** The last move tried, in SAN. */
    val triedSan: String? = null,
    val solutionShown: Boolean = false,
    /** The engine's move, in SAN, once the person asked to see it. */
    val solutionSan: String? = null,
)

/** Everything the review knows; [toUiState] turns it into what the screen draws. */
internal data class ReviewModel(
    val game: ReviewableGame,
    val opening: Opening? = null,
    val progress: Float? = 0f,
    val analysis: GameAnalysis? = null,
    val ply: Int = 0,
    val retry: Retry? = null,
    val analysisFailed: Boolean = false,
)

/** Retrying the move [index]: [tried] is the last attempt, [status] how it went. */
internal data class Retry(
    val index: Int,
    val status: RetryStatus = RetryStatus.TRYING,
    val tried: Move? = null,
    val solutionShown: Boolean = false,
)

internal fun ReviewModel.toUiState(): ReviewUiState.Ready {
    val chess = game.game
    val analysis = analysis?.takeIf { it.verdicts.size == chess.moves.size }
    val moments = analysis?.let { a ->
        KeyMoments.of(a, game.humanSides).map { keyMoment(it, a) }
    }.orEmpty()
    return ReviewUiState.Ready(
        white = game.players.white,
        black = game.players.black,
        result = chess.result,
        opening = opening,
        progress = progress.takeIf { analysis == null && !analysisFailed },
        whiteAccuracy = analysis?.accuracyOf(Side.WHITE)?.roundToInt(),
        blackAccuracy = analysis?.accuracyOf(Side.BLACK)?.roundToInt(),
        board = board(analysis),
        ply = ply,
        plies = chess.moves.size,
        moves = chess.sanMoves.mapIndexed { i, san ->
            ReviewMoveUi(
                moveNumber(i).takeIf {
                    mover(i) == Side.WHITE || i == 0
                },
                san,
                analysis?.verdicts?.get(i)?.classification,
                i == ply - 1,
            )
        },
        selected = (ply - 1).takeIf { it >= 0 }?.let { selectedMove(it, analysis) },
        evals = analysis?.let(::whiteWinningChances).orEmpty(),
        moments = moments,
        retry = retry?.let { r ->
            moments.firstOrNull { it.index == r.index }?.let { moment ->
                val before = chess.positions[r.index]
                RetryUi(
                    moment = moment,
                    status = r.status,
                    triedSan = r.tried?.let(before::san),
                    solutionShown = r.solutionShown,
                    solutionSan = analysis?.verdicts?.get(r.index)?.bestMove?.takeIf {
                        r.solutionShown
                    }?.let(before::san),
                )
            }
        },
        analysisFailed = analysisFailed && analysis == null,
    )
}

private fun ReviewModel.mover(index: Int): Side {
    val first = game.game.initialPosition.sideToMove
    return if (index % 2 == 0) first else first.opposite
}

/** "12." for a white move, "12..." for a black one. */
private fun ReviewModel.moveNumber(index: Int): String {
    val start = game.game.initialPosition
    val number = start.fullmoveNumber + (index + if (start.sideToMove == Side.BLACK) 1 else 0) / 2
    return if (mover(index) == Side.WHITE) "$number." else "$number..."
}

private fun ReviewModel.selectedMove(index: Int, analysis: GameAnalysis?): SelectedMoveUi {
    val chess = game.game
    val verdict = analysis?.verdicts?.get(index)
    val best = verdict?.bestMove?.takeIf { it != verdict.move && verdict.classification >= MoveClass.INACCURACY }
    return SelectedMoveUi(
        number = moveNumber(index),
        san = chess.sanMoves[index],
        mover = mover(index),
        classification = verdict?.classification,
        motif = analysis?.let { motifOf(index, it) },
        bestSan = best?.let { chess.positions[index].san(it) },
    )
}

private fun ReviewModel.keyMoment(index: Int, analysis: GameAnalysis) = KeyMomentUi(
    index = index,
    number = moveNumber(index),
    san = game.game.sanMoves[index],
    mover = mover(index),
    classification = analysis.verdicts[index].classification,
    motif = motifOf(index, analysis),
)

/**
 * What the coach says about a move: what went wrong for a slip, what went right otherwise. Only for the moves of the
 * side the review looks through: the sentences talk to the mover ("tu caballo…"), and the opponent's knight is not
 * the child's.
 */
private fun ReviewModel.motifOf(index: Int, analysis: GameAnalysis): Motif? {
    if (mover(index) != game.perspective) return null
    val chess = game.game
    val verdict = analysis.verdicts[index]
    val motifs = Motifs.detect(
        MoveContext(
            before = chess.positions[index],
            move = chess.moves[index],
            previousOwnMove = chess.moves.getOrNull(index - 2),
            bestMove = verdict.bestMove,
        ),
    )
    return if (verdict.classification >= MoveClass.INACCURACY) {
        motifs.firstOrNull { !it.isGood }
    } else {
        motifs.firstOrNull { it.isGood }
    }
}

private fun ReviewModel.board(analysis: GameAnalysis?): BoardUiState {
    val chess = game.game
    val retry = retry
    if (retry != null) {
        val before = chess.positions[retry.index]
        val tried = retry.tried?.takeIf { retry.status == RetryStatus.SOLVED }
        val solution = analysis?.verdicts?.get(retry.index)?.bestMove?.takeIf { retry.solutionShown }
        return BoardUiState(
            position = tried?.let(before::play) ?: before,
            orientation = game.perspective,
            movableSides = if (retry.status == RetryStatus.TRYING || retry.status == RetryStatus.WRONG) {
                setOf(before.sideToMove)
            } else {
                emptySet()
            },
            lastMove = tried,
            arrows = listOfNotNull(solution?.let { BoardArrow(it.from, it.to, ArrowKind.BEST) }),
        )
    }
    val index = ply - 1
    val move = chess.moves.getOrNull(index)
    val verdict = analysis?.verdicts?.getOrNull(index)
    val best = verdict?.bestMove?.takeIf { it != move && verdict.classification >= MoveClass.INACCURACY }
    return BoardUiState(
        position = chess.positions[ply],
        orientation = game.perspective,
        movableSides = emptySet(),
        lastMove = move,
        arrows = listOfNotNull(best?.let { BoardArrow(it.from, it.to, ArrowKind.BEST) }),
        highlights = listOfNotNull(move?.to?.let { square -> verdict?.highlight?.let { square to it } }).toMap(),
    )
}

/** Slips in red, the best moves in green, the rest plain. */
private val MoveVerdict.highlight: SquareHighlight?
    get() = when {
        classification >= MoveClass.INACCURACY -> SquareHighlight.MISTAKE
        classification <= MoveClass.BEST -> SquareHighlight.GOOD
        else -> null
    }

/** White's chances before every move and after the last one, from the movers' chances in the verdicts. */
private fun ReviewModel.whiteWinningChances(analysis: GameAnalysis): List<Float> {
    val verdicts = analysis.verdicts
    if (verdicts.isEmpty()) return emptyList()

    fun white(index: Int, chances: Double) = if (mover(index) == Side.WHITE) chances else PERCENT - chances
    val before = verdicts.mapIndexed { i, verdict -> white(i, verdict.winBefore) }
    val last = white(verdicts.lastIndex, verdicts.last().winAfter)
    return (before + last).map { (it / PERCENT).toFloat() }
}

private const val PERCENT = 100.0
