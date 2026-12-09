package com.goda87.ajedrez.chessboard

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.sp
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.chess.Square
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Proportions relative to the square size. */
private object Proportions {
    const val LEGAL_DOT_RADIUS = 0.16f
    const val CAPTURE_RING_RADIUS = 0.46f
    const val CAPTURE_RING_WIDTH = 0.08f
    const val ARROW_WIDTH = 0.18f
    const val ARROW_HEAD_LENGTH = 0.42f
    const val ARROW_HEAD_HALF_ANGLE = 0.55f
    const val ARROW_START_INSET = 0.25f
    const val COORDINATE_PADDING = 0.06f
    const val COORDINATE_TEXT = 0.2f
    const val CHECK_RADIUS = 0.7f
}

internal fun DrawScope.drawSquares(geometry: BoardGeometry, colors: BoardColors) {
    val size = Size(geometry.squareSize, geometry.squareSize)
    for (square in Square.ALL) {
        drawRect(
            color = if (square.isDark) colors.darkSquare else colors.lightSquare,
            topLeft = geometry.topLeft(square),
            size = size,
        )
    }
}

internal fun DrawScope.tintSquare(geometry: BoardGeometry, square: Square, color: Color) {
    drawRect(color = color, topLeft = geometry.topLeft(square), size = Size(geometry.squareSize, geometry.squareSize))
}

internal fun DrawScope.drawCheck(geometry: BoardGeometry, kingSquare: Square, color: Color) {
    val center = geometry.center(kingSquare)
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(color, Color.Transparent),
            center = center,
            radius = geometry.squareSize * Proportions.CHECK_RADIUS,
        ),
        topLeft = geometry.topLeft(kingSquare),
        size = Size(geometry.squareSize, geometry.squareSize),
    )
}

/** A dot on empty destinations and a ring on captures. */
internal fun DrawScope.drawLegalMoves(geometry: BoardGeometry, position: Position, moves: List<Move>, color: Color) {
    val s = geometry.squareSize
    moves.distinctBy { it.to }.forEach { move ->
        val center = geometry.center(move.to)
        if (position.isCapture(move)) {
            drawCircle(
                color = color,
                radius = s * Proportions.CAPTURE_RING_RADIUS,
                center = center,
                style = Stroke(width = s * Proportions.CAPTURE_RING_WIDTH),
            )
        } else {
            drawCircle(color = color, radius = s * Proportions.LEGAL_DOT_RADIUS, center = center)
        }
    }
}

internal fun DrawScope.drawArrows(geometry: BoardGeometry, arrows: List<BoardArrow>, colors: BoardColors) {
    val s = geometry.squareSize
    arrows.forEach { arrow ->
        val color = colors.arrow(arrow.kind)
        val start = geometry.center(arrow.from)
        val end = geometry.center(arrow.to)
        val angle = atan2(end.y - start.y, end.x - start.x)
        val direction = Offset(cos(angle), sin(angle))
        val headLength = s * Proportions.ARROW_HEAD_LENGTH
        val lineStart = start + direction * (s * Proportions.ARROW_START_INSET)
        val lineEnd = end - direction * headLength
        drawLine(color, lineStart, lineEnd, strokeWidth = s * Proportions.ARROW_WIDTH, cap = StrokeCap.Butt)
        val left = angle + HeadBackAngle
        val right = angle - HeadBackAngle
        val head = Path().apply {
            moveTo(end.x, end.y)
            lineTo(end.x + cos(left) * headLength, end.y + sin(left) * headLength)
            lineTo(end.x + cos(right) * headLength, end.y + sin(right) * headLength)
            close()
        }
        drawPath(head, color)
    }
}

/** The head's sides point backwards from the tip: `π - half angle`. */
private val HeadBackAngle = (PI - Proportions.ARROW_HEAD_HALF_ANGLE).toFloat()

/** File letters along the bottom row and rank numbers along the left column. */
internal fun DrawScope.drawCoordinates(geometry: BoardGeometry, textMeasurer: TextMeasurer, colors: BoardColors) {
    val s = geometry.squareSize
    val padding = s * Proportions.COORDINATE_PADDING
    val fontSize = (s * Proportions.COORDINATE_TEXT / density).sp
    for (square in Square.ALL) {
        val color = if (square.isDark) colors.lightSquare else colors.darkSquare
        val style = TextStyle(color = color, fontSize = fontSize)
        val topLeft = geometry.topLeft(square)
        if (geometry.row(square) == BoardLayout.LAST) {
            val layout = textMeasurer.measure(square.fileChar.toString(), style)
            drawText(
                layout,
                topLeft = Offset(topLeft.x + s - layout.size.width - padding, topLeft.y + s - layout.size.height),
            )
        }
        if (geometry.column(square) == 0) {
            drawText(textMeasurer.measure(square.rankChar.toString(), style), topLeft = topLeft + Offset(padding, 0f))
        }
    }
}
