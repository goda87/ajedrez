package com.goda87.ajedrez.lessons.presentation

import com.goda87.ajedrez.lessons.presentation.resources.Res
import com.goda87.ajedrez.lessons.presentation.resources.lesson_bishop_1
import com.goda87.ajedrez.lessons.presentation.resources.lesson_bishop_title
import com.goda87.ajedrez.lessons.presentation.resources.lesson_castling_1
import com.goda87.ajedrez.lessons.presentation.resources.lesson_castling_2
import com.goda87.ajedrez.lessons.presentation.resources.lesson_castling_title
import com.goda87.ajedrez.lessons.presentation.resources.lesson_check_1
import com.goda87.ajedrez.lessons.presentation.resources.lesson_check_2
import com.goda87.ajedrez.lessons.presentation.resources.lesson_check_title
import com.goda87.ajedrez.lessons.presentation.resources.lesson_checkmate_1
import com.goda87.ajedrez.lessons.presentation.resources.lesson_checkmate_2
import com.goda87.ajedrez.lessons.presentation.resources.lesson_checkmate_3
import com.goda87.ajedrez.lessons.presentation.resources.lesson_checkmate_title
import com.goda87.ajedrez.lessons.presentation.resources.lesson_enpassant_1
import com.goda87.ajedrez.lessons.presentation.resources.lesson_enpassant_title
import com.goda87.ajedrez.lessons.presentation.resources.lesson_king_1
import com.goda87.ajedrez.lessons.presentation.resources.lesson_king_title
import com.goda87.ajedrez.lessons.presentation.resources.lesson_knight_1
import com.goda87.ajedrez.lessons.presentation.resources.lesson_knight_title
import com.goda87.ajedrez.lessons.presentation.resources.lesson_ladder_1
import com.goda87.ajedrez.lessons.presentation.resources.lesson_ladder_title
import com.goda87.ajedrez.lessons.presentation.resources.lesson_pawn_1
import com.goda87.ajedrez.lessons.presentation.resources.lesson_pawn_2
import com.goda87.ajedrez.lessons.presentation.resources.lesson_pawn_title
import com.goda87.ajedrez.lessons.presentation.resources.lesson_queen_1
import com.goda87.ajedrez.lessons.presentation.resources.lesson_queen_title
import com.goda87.ajedrez.lessons.presentation.resources.lesson_rook_1
import com.goda87.ajedrez.lessons.presentation.resources.lesson_rook_2
import com.goda87.ajedrez.lessons.presentation.resources.lesson_rook_title
import com.goda87.ajedrez.lessons.presentation.resources.lesson_values_1
import com.goda87.ajedrez.lessons.presentation.resources.lesson_values_title
import org.jetbrains.compose.resources.StringResource

/** A lesson's title and the text of each step, by lesson id ([com.goda87.ajedrez.lessons.domain.LessonCatalog]). */
internal data class LessonTexts(val title: StringResource, val steps: List<StringResource>)

internal val lessonTexts: Map<String, LessonTexts> = mapOf(
    "rook" to LessonTexts(Res.string.lesson_rook_title, listOf(Res.string.lesson_rook_1, Res.string.lesson_rook_2)),
    "bishop" to LessonTexts(Res.string.lesson_bishop_title, listOf(Res.string.lesson_bishop_1)),
    "queen" to LessonTexts(Res.string.lesson_queen_title, listOf(Res.string.lesson_queen_1)),
    "knight" to LessonTexts(Res.string.lesson_knight_title, listOf(Res.string.lesson_knight_1)),
    "king" to LessonTexts(Res.string.lesson_king_title, listOf(Res.string.lesson_king_1)),
    "pawn" to LessonTexts(Res.string.lesson_pawn_title, listOf(Res.string.lesson_pawn_1, Res.string.lesson_pawn_2)),
    "values" to LessonTexts(Res.string.lesson_values_title, listOf(Res.string.lesson_values_1)),
    "check" to LessonTexts(Res.string.lesson_check_title, listOf(Res.string.lesson_check_1, Res.string.lesson_check_2)),
    "checkmate" to
        LessonTexts(
            Res.string.lesson_checkmate_title,
            listOf(Res.string.lesson_checkmate_1, Res.string.lesson_checkmate_2, Res.string.lesson_checkmate_3),
        ),
    "ladder" to LessonTexts(Res.string.lesson_ladder_title, listOf(Res.string.lesson_ladder_1)),
    "castling" to
        LessonTexts(
            Res.string.lesson_castling_title,
            listOf(Res.string.lesson_castling_1, Res.string.lesson_castling_2),
        ),
    "enpassant" to LessonTexts(Res.string.lesson_enpassant_title, listOf(Res.string.lesson_enpassant_1)),
)
