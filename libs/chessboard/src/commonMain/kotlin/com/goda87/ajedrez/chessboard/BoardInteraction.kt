package com.goda87.ajedrez.chessboard

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Square

/**
 * Ephemeral UI state of one board position: selection, drag and pending promotion. Recreated whenever the
 * position changes, so nothing leaks from one move to the next.
 */
@Stable
internal class BoardInteraction(
    private val state: BoardUiState,
    private val onMove: (Move) -> Unit,
) {
    var selected: Square? by mutableStateOf(null)
        private set
    var dragFrom: Square? by mutableStateOf(null)
        private set
    var dragPointer: Offset by mutableStateOf(Offset.Zero)
        private set
    var pendingPromotion: Move? by mutableStateOf(null)
        private set

    /** Whether the last emitted move came from a drag (and must not be animated). */
    var lastMoveByDrag: Boolean = false
        private set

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

    fun drop(target: Square?) {
        val from = dragFrom ?: return
        dragFrom = null
        selected = if (target != null && tryMove(from, target, byDrag = true)) null else from
    }

    fun pickPromotion(move: Move) {
        pendingPromotion = null
        onMove(move)
    }

    fun cancelPromotion() {
        pendingPromotion = null
        selected = null
    }

    private fun tryMove(from: Square, to: Square, byDrag: Boolean): Boolean {
        val candidates = state.position.legalMovesFrom(from).filter { it.to == to }
        if (!isMovable(from) || candidates.isEmpty()) return false
        lastMoveByDrag = byDrag
        if (candidates.any { it.promotion != null }) pendingPromotion = Move(from, to) else onMove(candidates.first())
        return true
    }
}

/** Tap and drag handling for the whole board. */
internal fun Modifier.boardGestures(geometry: BoardGeometry, interaction: BoardInteraction): Modifier =
    pointerInput(geometry, interaction) {
        awaitEachGesture {
            val down = awaitFirstDown()
            val start = geometry.squareAt(down.position) ?: return@awaitEachGesture
            if (interaction.pendingPromotion != null) return@awaitEachGesture
            val canDrag = interaction.isMovable(start)
            var dragging = false
            var change: PointerInputChange? = down
            while (change != null && change.pressed) {
                change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                val current = change ?: break
                if (!dragging && canDrag &&
                    (current.position - down.position).getDistance() > viewConfiguration.touchSlop
                ) {
                    dragging = true
                    interaction.startDrag(start, current.position)
                }
                if (dragging) {
                    interaction.dragTo(current.position)
                    current.consume()
                }
            }
            if (dragging) interaction.drop(geometry.squareAt(interaction.dragPointer)) else interaction.tap(start)
        }
    }
