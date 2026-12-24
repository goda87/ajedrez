package com.goda87.ajedrez.chessboard

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.PieceType
import com.goda87.ajedrez.chess.Position
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ChessBoardUiTest {
    private fun move(uci: String): Move = requireNotNull(Move.parseUci(uci))

    @Test
    fun tapPieceThenDestinationEmitsTheMove() = runComposeUiTest {
        val moves = mutableListOf<Move>()
        setContent {
            ChessBoard(BoardUiState(Position.START), onMove = { moves += it }, modifier = Modifier.size(400.dp))
        }
        onNodeWithTag("square_e2").performClick()
        onNodeWithTag("square_e2").assertIsSelected()
        onNodeWithTag("square_e4").performClick()
        assertEquals(listOf(move("e2e4")), moves)
    }

    @Test
    fun illegalDestinationDoesNothingAndOpponentPiecesCannotBeSelected() = runComposeUiTest {
        val moves = mutableListOf<Move>()
        setContent {
            ChessBoard(BoardUiState(Position.START), onMove = { moves += it }, modifier = Modifier.size(400.dp))
        }
        onNodeWithTag("square_e2").performClick()
        onNodeWithTag("square_e5").performClick()
        onNodeWithTag("square_e7").performClick()
        onNodeWithTag("square_e5").performClick()
        assertEquals(emptyList(), moves)
    }

    @Test
    fun dragAndDropEmitsTheMove() = runComposeUiTest {
        val moves = mutableListOf<Move>()
        setContent {
            ChessBoard(BoardUiState(Position.START), onMove = { moves += it }, modifier = Modifier.size(400.dp))
        }
        // 400dp board → 50dp squares. g1 is column 6, row 7; f3 is column 5, row 5.
        onNodeWithTag("square_g1").performTouchInput {
            down(center)
            moveBy(Offset(-width * 0.5f, -height * 1.0f))
            moveBy(Offset(-width * 0.5f, -height * 1.0f))
            up()
        }
        assertEquals(listOf(move("g1f3")), moves)
    }

    @Test
    fun aBoardThatChangesSizeMidDragPutsThePieceBack() = runComposeUiTest {
        var size by mutableStateOf(400.dp)
        setContent {
            ChessBoard(BoardUiState(Position.START), onMove = {}, modifier = Modifier.size(size))
        }
        onNodeWithTag("square_g1").performTouchInput {
            down(center)
            moveBy(Offset(-width * 0.5f, -height * 1.0f))
        }
        onNodeWithTag("dragged_piece").assertExists()
        size = 360.dp
        waitForIdle()
        onNodeWithTag("dragged_piece").assertDoesNotExist()
    }

    @Test
    fun promotionAsksForThePiece() = runComposeUiTest {
        val moves = mutableListOf<Move>()
        setContent {
            ChessBoard(
                BoardUiState(Position.fromFen("k7/4P3/8/8/8/8/8/4K3 w - - 0 1")),
                onMove = { moves += it },
                modifier = Modifier.size(400.dp),
            )
        }
        onNodeWithTag("square_e7").performClick()
        onNodeWithTag("square_e8").performClick()
        assertEquals(emptyList(), moves)
        onNodeWithTag("promotion_${PieceType.KNIGHT.name}").performClick()
        assertEquals(listOf(move("e7e8n")), moves)
    }

    @Test
    fun readOnlyBoardIgnoresInput() = runComposeUiTest {
        val moves = mutableListOf<Move>()
        setContent {
            ChessBoard(
                BoardUiState(Position.START, movableSides = emptySet()),
                onMove = { moves += it },
                modifier = Modifier.size(400.dp),
            )
        }
        onNodeWithTag("square_e2").performClick()
        onNodeWithTag("square_e4").performClick()
        assertEquals(emptyList(), moves)
    }

    @Test
    fun boardFollowsTheStateItIsGiven() = runComposeUiTest {
        var state by mutableStateOf(BoardUiState(Position.START))
        setContent {
            ChessBoard(
                state,
                onMove = { m -> state = state.copy(position = state.position.play(m), lastMove = m) },
                modifier = Modifier.size(400.dp),
            )
        }
        onNodeWithTag("square_e2").performClick()
        onNodeWithTag("square_e4").performClick()
        onNodeWithTag("square_e7").performClick()
        onNodeWithTag("square_e5").performClick()
        waitForIdle()
        assertEquals(Position.START.play(move("e2e4")).play(move("e7e5")), state.position)
    }

    /** New arrows or highlights (a hint, the coach) must not drop what the person is doing on the board. */
    @Test
    fun aNewArrowKeepsTheSelectionAndTheOpenPromotion() = runComposeUiTest {
        val moves = mutableListOf<Move>()
        var state by mutableStateOf(BoardUiState(Position.fromFen("k7/4P3/8/8/8/8/8/4K3 w - - 0 1")))
        setContent { ChessBoard(state, onMove = { moves += it }, modifier = Modifier.size(400.dp)) }
        onNodeWithTag("square_e7").performClick()
        state = state.copy(arrows = listOf(BoardArrow(move("e1d2").from, move("e1d2").to, ArrowKind.BEST)))
        onNodeWithTag("square_e7").assertIsSelected()
        onNodeWithTag("square_e8").performClick()
        state = state.copy(arrows = emptyList())
        onNodeWithTag("promotion_${PieceType.QUEEN.name}").performClick()
        assertEquals(listOf(move("e7e8q")), moves)
    }

    /** A scroll that starts on the board is not a tap: it must not play the selected piece where it started. */
    @Test
    fun aSwipeFromAnEmptySquareDoesNotMoveTheSelectedPiece() = runComposeUiTest {
        val moves = mutableListOf<Move>()
        setContent {
            ChessBoard(BoardUiState(Position.START), onMove = { moves += it }, modifier = Modifier.size(400.dp))
        }
        onNodeWithTag("square_e2").performClick()
        onNodeWithTag("square_e4").performTouchInput {
            down(center)
            moveBy(Offset(0f, -height * 2f))
            up()
        }
        assertEquals(emptyList(), moves)
    }
}
