package com.goda87.ajedrez.chessboard

import androidx.compose.ui.geometry.Offset
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chess.Square

/** Maps squares to pixels and back for a board of `8 × squareSize` seen from [orientation]. */
internal data class BoardGeometry(val squareSize: Float, val orientation: Side) {
    /** Screen column (0 = left) of [square]. */
    fun column(square: Square): Int = if (orientation == Side.WHITE) square.file else BoardLayout.LAST - square.file

    /** Screen row (0 = top) of [square]. */
    fun row(square: Square): Int = if (orientation == Side.WHITE) BoardLayout.LAST - square.rank else square.rank

    fun topLeft(square: Square): Offset = Offset(column(square) * squareSize, row(square) * squareSize)

    fun center(square: Square): Offset = topLeft(square) + Offset(squareSize / 2, squareSize / 2)

    /** The square under [offset], or `null` outside the board. */
    fun squareAt(offset: Offset): Square? {
        if (squareSize <= 0f || offset.x < 0f || offset.y < 0f) return null
        val col = (offset.x / squareSize).toInt()
        val row = (offset.y / squareSize).toInt()
        if (col > BoardLayout.LAST || row > BoardLayout.LAST) return null
        return if (orientation ==
            Side.WHITE
        ) {
            Square.of(col, BoardLayout.LAST - row)
        } else {
            Square.of(BoardLayout.LAST - col, row)
        }
    }
}

internal object BoardLayout {
    /** Squares per side. */
    const val SIZE: Int = 8
    const val LAST: Int = SIZE - 1
    const val MOVE_ANIMATION_MS: Int = 180
}
