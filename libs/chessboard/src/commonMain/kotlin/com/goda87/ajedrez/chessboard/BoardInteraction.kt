package com.goda87.ajedrez.chessboard

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Square
import kotlinx.coroutines.CancellationException

/**
 * Ephemeral UI state of one board position: selection, drag and pending promotion. Recreated whenever the
 * position (or who may move) changes, so nothing leaks from one move to the next — but not when only arrows or
 * highlights change, which must not cancel a drag or an open promotion picker. [currentState] is read on use.
 */
@Stable
internal class BoardInteraction(
    private val currentState: () -> BoardUiState,
    private val onMove: (move: Move, byDrag: Boolean) -> Unit,
) {
    private val state get() = currentState()

    var selected: Square? by mutableStateOf(null)
        private set
    var dragFrom: Square? by mutableStateOf(null)
        private set
    var dragPointer: Offset by mutableStateOf(Offset.Zero)
        private set
    var pendingPromotion: Move? by mutableStateOf(null)
        private set

    /** Whether the move being chosen comes from a drag (and must not be animated). */
    private var byDrag: Boolean = false

    fun isMovable(square: Square): Boolean {
        val side = state.position.sideToMove
        return side in state.movableSides && state.position[square]?.side == side
    }

    /** Tap on [square]: move the selected piece there, or (de)select. */
    fun tap(square: Square) {
        if (pendingPromotion != null) return
        val from = selected
        selected = when {
            from != null && from != square && tryMove(from, square, byDrag = false) -> null
            from == square -> null
            isMovable(square) -> square
            else -> null
        }
    }

    fun startDrag(square: Square, pointer: Offset) {
        selected = square
        dragFrom = square
        dragPointer = pointer
    }

    fun dragTo(pointer: Offset) {
        dragPointer = pointer
    }

    /** The gesture ended without a drop (the board changed size or turned): the piece goes back to its square. */
    fun cancelDrag() {
        dragFrom = null
    }

    fun drop(target: Square?) {
        val from = dragFrom ?: return
        dragFrom = null
        selected = if (target != null && tryMove(from, target, byDrag = true)) null else from
    }

    fun pickPromotion(move: Move) {
        pendingPromotion = null
        onMove(move, byDrag)
    }

    fun cancelPromotion() {
        pendingPromotion = null
        selected = null
    }

    private fun tryMove(from: Square, to: Square, byDrag: Boolean): Boolean {
        val candidates = state.position.legalMovesFrom(from).filter { it.to == to }
        if (!isMovable(from) || candidates.isEmpty()) return false
        this.byDrag = byDrag
        if (candidates.any { it.promotion != null }) {
            pendingPromotion = Move(from, to)
        } else {
            onMove(candidates.first(), byDrag)
        }
        return true
    }
}

private enum class Gesture { TAP, DRAG, NONE }

/**
 * Follows the pointer until it is lifted. A gesture that moved past the slop without dragging a piece (a scroll, a
 * swipe) or that someone else consumed is not a tap: tapping there could play the selected piece by accident.
 */
private suspend fun AwaitPointerEventScope.followGesture(
    down: PointerInputChange,
    start: Square,
    interaction: BoardInteraction,
): Gesture {
    val canDrag = interaction.isMovable(start)
    var dragging = false
    var tapping = true
    var change: PointerInputChange? = down
    while (change?.pressed == true) {
        change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
        val current = change ?: break
        if (!dragging && current.leftTheTap(down, viewConfiguration.touchSlop)) {
            tapping = false
            dragging = canDrag && !current.isConsumed
            if (dragging) interaction.startDrag(start, current.position)
        }
        if (dragging) {
            interaction.dragTo(current.position)
            current.consume()
        }
    }
    return when {
        dragging -> Gesture.DRAG
        tapping && change != null -> Gesture.TAP
        else -> Gesture.NONE
    }
}

private fun PointerInputChange.leftTheTap(down: PointerInputChange, touchSlop: Float): Boolean =
    isConsumed || (position - down.position).getDistance() > touchSlop

/** Tap and drag handling for the whole board. */
internal fun Modifier.boardGestures(geometry: BoardGeometry, interaction: BoardInteraction): Modifier =
    pointerInput(geometry, interaction) {
        awaitEachGesture {
            val down = awaitFirstDown()
            val start = geometry.squareAt(down.position) ?: return@awaitEachGesture
            if (interaction.pendingPromotion != null) return@awaitEachGesture
            val gesture = try {
                followGesture(down, start, interaction)
            } catch (e: CancellationException) {
                // The gesture handler restarts with a new geometry (resized, turned) while this interaction lives on:
                // without this the piece would stay hidden on its square and frozen where the pointer was.
                interaction.cancelDrag()
                throw e
            }
            when (gesture) {
                Gesture.DRAG -> interaction.drop(geometry.squareAt(interaction.dragPointer))
                Gesture.TAP -> interaction.tap(start)
                Gesture.NONE -> Unit
            }
        }
    }
