package com.goda87.ajedrez.chessboard

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** Board palette. The presets are chess-specific, so they live here rather than in the design system. */
@Immutable
public data class BoardColors(
    val lightSquare: Color,
    val darkSquare: Color,
    val lastMove: Color,
    val selected: Color,
    val check: Color,
    val legalMove: Color,
    val hintArrow: Color,
    val threatArrow: Color,
    val bestArrow: Color,
    val hintHighlight: Color,
    val goodHighlight: Color,
    val mistakeHighlight: Color,
) {
    public fun arrow(kind: ArrowKind): Color = when (kind) {
        ArrowKind.HINT -> hintArrow
        ArrowKind.THREAT -> threatArrow
        ArrowKind.BEST -> bestArrow
    }

    public fun highlight(kind: SquareHighlight): Color = when (kind) {
        SquareHighlight.HINT -> hintHighlight
        SquareHighlight.GOOD -> goodHighlight
        SquareHighlight.MISTAKE -> mistakeHighlight
    }

    public companion object {
        private val Overlays = BoardColors(
            lightSquare = Color.Unspecified,
            darkSquare = Color.Unspecified,
            lastMove = Color(0x66F6E05E),
            selected = Color(0x8814A2F5),
            check = Color(0xCCE53935),
            legalMove = Color(0x55000000),
            hintArrow = Color(0xCC2E7D32),
            threatArrow = Color(0xCCD32F2F),
            bestArrow = Color(0xCC1565C0),
            hintHighlight = Color(0x7766BB6A),
            goodHighlight = Color(0x7729B6F6),
            mistakeHighlight = Color(0x77EF5350),
        )

        /** Wooden browns. */
        public val Classic: BoardColors = Overlays.copy(lightSquare = Color(0xFFF0D9B5), darkSquare = Color(0xFFB58863))

        /** Soft greens, the default for children. */
        public val Meadow: BoardColors = Overlays.copy(lightSquare = Color(0xFFEEF3DC), darkSquare = Color(0xFF7FA650))

        /** Calm blues. */
        public val Ocean: BoardColors = Overlays.copy(lightSquare = Color(0xFFDEE3E6), darkSquare = Color(0xFF8CA2AD))

        public val All: List<BoardColors> = listOf(Meadow, Classic, Ocean)
    }
}
