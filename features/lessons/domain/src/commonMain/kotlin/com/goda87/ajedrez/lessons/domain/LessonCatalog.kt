package com.goda87.ajedrez.lessons.domain

import com.goda87.ajedrez.chess.Square

/**
 * The lessons, easiest first (plan 4). Every position is legal (both kings on the board); in the "capture" and
 * "walk" steps the other side stands still. Texts live in the UI as `lesson_<id>_title` and `lesson_<id>_<step>`.
 */
public object LessonCatalog {
    private fun square(name: String) = checkNotNull(Square.parse(name))

    public val lessons: List<Lesson> = listOf(
        Lesson(
            "rook",
            listOf(
                LessonStep("7k/8/3p2p1/8/8/8/6p1/K2R4 w - - 0 1", LessonGoal.CaptureAll, maxMoves = 8),
                LessonStep("7k/1p6/8/8/4p3/8/1p6/4R2K w - - 0 1", LessonGoal.CaptureAll, maxMoves = 8),
            ),
        ),
        Lesson(
            "bishop",
            listOf(LessonStep("7k/8/3p4/8/1p3p2/8/8/K1B5 w - - 0 1", LessonGoal.CaptureAll, maxMoves = 8)),
        ),
        Lesson(
            "queen",
            listOf(LessonStep("7k/8/1p4p1/8/8/4p3/8/K2Q4 w - - 0 1", LessonGoal.CaptureAll, maxMoves = 8)),
        ),
        Lesson(
            "knight",
            listOf(LessonStep("7k/8/5p2/3p4/8/2p5/8/KN6 w - - 0 1", LessonGoal.CaptureAll, maxMoves = 8)),
        ),
        Lesson(
            "king",
            listOf(LessonStep("8/8/8/2p2p2/8/8/4K3/k7 w - - 0 1", LessonGoal.CaptureAll, maxMoves = 12)),
        ),
        Lesson(
            "pawn",
            listOf(
                LessonStep("k7/8/8/3p4/4P3/8/8/4K3 w - - 0 1", LessonGoal.CaptureAll, maxMoves = 1),
                LessonStep("k7/8/8/8/8/8/4P3/4K3 w - - 0 1", LessonGoal.Promote, maxMoves = 6),
            ),
        ),
        Lesson(
            "values",
            listOf(LessonStep("4k3/8/2n1q3/3P4/8/8/8/4K3 w - - 0 1", LessonGoal.Capture(square("e6")))),
        ),
        Lesson(
            "check",
            listOf(
                LessonStep("4k3/8/8/8/8/8/8/R3K3 w - - 0 1", LessonGoal.Check),
                LessonStep("4k3/8/8/8/4N3/8/8/4K3 w - - 0 1", LessonGoal.Check),
            ),
        ),
        Lesson(
            "checkmate",
            listOf(
                LessonStep("6k1/5ppp/8/8/8/8/8/R5K1 w - - 0 1", LessonGoal.Checkmate),
                LessonStep("k7/8/1K6/8/8/8/7Q/8 w - - 0 1", LessonGoal.Checkmate),
                LessonStep("6rk/6pp/8/6N1/8/8/8/6K1 w - - 0 1", LessonGoal.Checkmate),
            ),
        ),
        Lesson(
            "ladder",
            listOf(LessonStep("8/8/8/4k3/8/8/1R6/R6K w - - 0 1", LessonGoal.Checkmate, maxMoves = 16)),
        ),
        Lesson(
            "castling",
            listOf(
                LessonStep("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1", LessonGoal.Castle),
                LessonStep("4k3/8/8/8/2b5/8/8/R3K2R w KQ - 0 1", LessonGoal.Castle),
            ),
        ),
        Lesson(
            "enpassant",
            listOf(LessonStep("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1", LessonGoal.EnPassant)),
        ),
    )

    public fun byId(id: String): Lesson? = lessons.firstOrNull { it.id == id }
}
