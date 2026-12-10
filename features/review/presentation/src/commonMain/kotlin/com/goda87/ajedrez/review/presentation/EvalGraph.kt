package com.goda87.ajedrez.review.presentation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.goda87.ajedrez.coachui.color
import com.goda87.ajedrez.review.presentation.resources.Res
import com.goda87.ajedrez.review.presentation.resources.review_graph
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/**
 * Who is winning along the game: the white area grows when White does better. Tapping picks the nearest move;
 * the selected ply is a vertical line and the key moments are dots in their classification's colour.
 */
@Composable
internal fun EvalGraph(
    evals: List<Float>,
    ply: Int,
    moments: List<KeyMomentUi>,
    onSelectPly: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (evals.size < 2) return
    val description = stringResource(Res.string.review_graph)
    val dark = Color(GraphColors.DARK)
    val light = Color(GraphColors.LIGHT)
    val marker = MaterialTheme.colorScheme.primary
    val midline = Color(GraphColors.MIDLINE)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(GraphStyle.HEIGHT.dp)
            .testTag("eval_graph")
            .semantics { contentDescription = description }
            .pointerInput(evals.size) {
                detectTapGestures { offset ->
                    onSelectPly((offset.x / size.width * (evals.size - 1)).roundToInt().coerceIn(0, evals.size - 1))
                }
            },
    ) {
        val step = size.width / (evals.size - 1)

        fun point(index: Int) = Offset(index * step, size.height * (1f - evals[index].coerceIn(0f, 1f)))
        drawRect(dark)
        val area = Path().apply {
            moveTo(0f, size.height)
            evals.indices.forEach { lineTo(point(it).x, point(it).y) }
            lineTo(size.width, size.height)
            close()
        }
        drawPath(area, light)
        drawLine(midline, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = 1f)
        moments.forEach { moment ->
            // The moment is the move: its result shows at the ply after it.
            val at = (moment.index + 1).coerceAtMost(evals.lastIndex)
            drawCircle(moment.classification.color, radius = GraphStyle.DOT.dp.toPx(), center = point(at))
        }
        val x = ply.coerceIn(0, evals.lastIndex) * step
        drawLine(marker, Offset(x, 0f), Offset(x, size.height), strokeWidth = GraphStyle.MARKER.dp.toPx())
    }
}

private object GraphStyle {
    const val HEIGHT = 72
    const val DOT = 4
    const val MARKER = 2
}

private object GraphColors {
    const val DARK = 0xFF403D39
    const val LIGHT = 0xFFF2F0EB
    const val MIDLINE = 0x66888888
}
