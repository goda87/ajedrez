package com.goda87.ajedrez.chessboard

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.chess.Square
import com.goda87.ajedrez.chessboard.resources.Res
import com.goda87.ajedrez.chessboard.resources.board_square_empty
import com.goda87.ajedrez.chessboard.resources.board_square_with_piece
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * A square chess board. Tap a piece then a destination, or drag it. Reports legal moves through [onMove]
 * (asking for the promotion piece first); the caller then supplies the next [state].
 *
 * Every square is an accessibility node ("caballo blanco en f3") tagged `square_<name>` for tests.
 */
@Composable
public fun ChessBoard(
    state: BoardUiState,
    onMove: (Move) -> Unit,
    modifier: Modifier = Modifier,
    colors: BoardColors = BoardColors.Meadow,
    showCoordinates: Boolean = true,
) {
    val currentOnMove by rememberUpdatedState(onMove)
    val currentState by rememberUpdatedState(state)
    // Outlives the interaction (recreated with the position it produces), so the next position knows how it came.
    val draggedMove = remember { DraggedMove() }
    val interaction = remember(state.position, state.movableSides) {
        BoardInteraction({ currentState }) { move, byDrag ->
            draggedMove.move = move.takeIf { byDrag }
            currentOnMove(move)
        }
    }
    val moveProgress = rememberMoveProgress(state, draggedMove)

    BoxWithConstraints(modifier.aspectRatio(1f)) {
        val squareDp = minOf(maxWidth, maxHeight) / BoardLayout.SIZE
        val geometry = BoardGeometry(with(LocalDensity.current) { squareDp.toPx() }, state.orientation)

        Box(Modifier.fillMaxSize().boardGestures(geometry, interaction)) {
            BoardBackground(state, geometry, colors, interaction.selected, showCoordinates)
            BoardPieces(state, geometry, squareDp, interaction.dragFrom, moveProgress)
            interaction.dragFrom?.let { from ->
                DraggedPiece(state.position, from, geometry, squareDp, interaction.dragPointer)
            }
            if (state.arrows.isNotEmpty()) {
                Canvas(Modifier.fillMaxSize()) { drawArrows(geometry, state.arrows, colors) }
            }
            Square.ALL.forEach { square ->
                SquareSemantics(square, state.position, interaction.selected == square, geometry, squareDp) {
                    interaction.tap(square)
                }
            }
            interaction.pendingPromotion?.let { move ->
                PromotionPicker(
                    side = state.position.sideToMove,
                    target = move.to,
                    geometry = geometry,
                    squareSize = squareDp,
                    onPick = { type -> interaction.pickPromotion(move.copy(promotion = type)) },
                    onCancel = interaction::cancelPromotion,
                )
            }
        }
    }
}

/** The move the person just dropped by hand: it is already where it belongs and must not slide in again. */
private class DraggedMove {
    var move: Move? = null
}

/** 0 → 1 while the last move slides into place; stays 1 for dragged moves and the first composition. */
@Composable
private fun rememberMoveProgress(state: BoardUiState, draggedMove: DraggedMove): Animatable<Float, *> {
    val progress = remember { Animatable(1f) }
    var shown by remember { mutableStateOf(state.position) }
    LaunchedEffect(state.position) {
        val last = state.lastMove
        val dropped = last != null && draggedMove.move?.let { it.from == last.from && it.to == last.to } == true
        draggedMove.move = null
        val animate = shown != state.position && state.lastMove != null && !dropped
        shown = state.position
        if (animate) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(BoardLayout.MOVE_ANIMATION_MS))
        }
    }
    return progress
}

@Composable
private fun BoardBackground(
    state: BoardUiState,
    geometry: BoardGeometry,
    colors: BoardColors,
    selected: Square?,
    showCoordinates: Boolean,
) {
    val textMeasurer = rememberTextMeasurer()
    val position = state.position
    Canvas(Modifier.fillMaxSize()) {
        drawSquares(geometry, colors)
        state.lastMove?.let {
            tintSquare(geometry, it.from, colors.lastMove)
            tintSquare(geometry, it.to, colors.lastMove)
        }
        state.highlights.forEach { (square, kind) -> tintSquare(geometry, square, colors.highlight(kind)) }
        selected?.let { tintSquare(geometry, it, colors.selected) }
        if (position.isCheck) drawCheck(geometry, position.kingSquare(position.sideToMove), colors.check)
        if (showCoordinates) drawCoordinates(geometry, textMeasurer, colors)
        if (selected != null && state.showLegalMoves) {
            drawLegalMoves(geometry, position, position.legalMovesFrom(selected), colors.legalMove)
        }
    }
}

@Composable
private fun BoardPieces(
    state: BoardUiState,
    geometry: BoardGeometry,
    squareSize: Dp,
    dragFrom: Square?,
    moveProgress: Animatable<Float, *>,
) {
    state.position.pieces.forEach { (square, piece) ->
        if (square == dragFrom) return@forEach
        val slidingFrom = state.lastMove?.takeIf { it.to == square }?.from
        Image(
            painter = painterResource(piece.drawable),
            contentDescription = null,
            modifier = Modifier
                .offset {
                    val target = geometry.topLeft(square)
                    val progress = moveProgress.value
                    val offset = if (slidingFrom != null && progress < 1f) {
                        lerp(geometry.topLeft(slidingFrom), target, progress)
                    } else {
                        target
                    }
                    offset.round()
                }
                .size(squareSize),
        )
    }
}

@Composable
private fun DraggedPiece(position: Position, from: Square, geometry: BoardGeometry, squareSize: Dp, pointer: Offset) {
    val piece = position[from] ?: return
    Image(
        painter = painterResource(piece.drawable),
        contentDescription = null,
        modifier = Modifier
            .offset { (pointer - Offset(geometry.squareSize / 2, geometry.squareSize / 2)).round() }
            .size(squareSize)
            .testTag("dragged_piece"),
    )
}

@Composable
private fun SquareSemantics(
    square: Square,
    position: Position,
    isSelected: Boolean,
    geometry: BoardGeometry,
    size: Dp,
    onTap: () -> Unit,
) {
    val piece = position[square]
    val description = if (piece == null) {
        stringResource(Res.string.board_square_empty, square.name)
    } else {
        stringResource(Res.string.board_square_with_piece, stringResource(piece.label), square.name)
    }
    Box(
        Modifier
            .offset { geometry.topLeft(square).round() }
            .size(size)
            .testTag("square_${square.name}")
            .semantics {
                contentDescription = description
                role = Role.Button
                selected = isSelected
                onClick {
                    onTap()
                    true
                }
            },
    )
}

internal fun Offset.round(): IntOffset = IntOffset(x.roundToInt(), y.roundToInt())

@Preview
@Composable
private fun ChessBoardPreview() {
    ChessBoard(
        state = BoardUiState(
            position = Position.fromFen("r1bqkbnr/pppp1ppp/2n5/4p3/2B1P3/5Q2/PPPP1PPP/RNB1K1NR w KQkq - 2 3"),
            lastMove = Move.parseUci("b8c6"),
            arrows = listOf(BoardArrow(Square.of(5, 2), Square.of(5, 6), ArrowKind.THREAT)),
        ),
        onMove = {},
        modifier = Modifier.size(320.dp),
    )
}
