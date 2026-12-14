package com.goda87.ajedrez.coachui

import androidx.compose.material3.Text
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import com.goda87.ajedrez.chess.Piece
import com.goda87.ajedrez.chess.PieceType
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chess.Square
import com.goda87.ajedrez.coach.Motif
import kotlin.test.Test
import kotlin.test.assertFalse

@OptIn(ExperimentalTestApi::class)
class CoachTextUiTest {
    private fun square(name: String) = requireNotNull(Square.parse(name))

    /** "¡Horquilla! tu caballo…": after an exclamation the piece starts a new sentence, in every language. */
    @Test
    fun theSentenceAfterAnExclamationStartsWithACapital() = runComposeUiTest {
        val texts = mutableListOf<String>()
        val fork = Motif.Fork(square("e5"), Piece(Side.WHITE, PieceType.KNIGHT), listOf(square("d7"), square("f7")))
        setContent {
            texts += motifText(fork)
            Text("")
        }
        waitForIdle()
        val text = texts.last()
        val afterExclamation = text.substringAfter("! ")
        assertFalse(afterExclamation.first().isLowerCase(), text)
    }
}
