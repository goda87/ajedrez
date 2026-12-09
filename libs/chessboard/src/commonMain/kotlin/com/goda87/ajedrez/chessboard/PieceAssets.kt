package com.goda87.ajedrez.chessboard

import com.goda87.ajedrez.chess.Piece
import com.goda87.ajedrez.chess.PieceType
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chessboard.resources.Res
import com.goda87.ajedrez.chessboard.resources.board_black_bishop
import com.goda87.ajedrez.chessboard.resources.board_black_king
import com.goda87.ajedrez.chessboard.resources.board_black_knight
import com.goda87.ajedrez.chessboard.resources.board_black_pawn
import com.goda87.ajedrez.chessboard.resources.board_black_queen
import com.goda87.ajedrez.chessboard.resources.board_black_rook
import com.goda87.ajedrez.chessboard.resources.board_white_bishop
import com.goda87.ajedrez.chessboard.resources.board_white_king
import com.goda87.ajedrez.chessboard.resources.board_white_knight
import com.goda87.ajedrez.chessboard.resources.board_white_pawn
import com.goda87.ajedrez.chessboard.resources.board_white_queen
import com.goda87.ajedrez.chessboard.resources.board_white_rook
import com.goda87.ajedrez.chessboard.resources.piece_cburnett_bb
import com.goda87.ajedrez.chessboard.resources.piece_cburnett_bk
import com.goda87.ajedrez.chessboard.resources.piece_cburnett_bn
import com.goda87.ajedrez.chessboard.resources.piece_cburnett_bp
import com.goda87.ajedrez.chessboard.resources.piece_cburnett_bq
import com.goda87.ajedrez.chessboard.resources.piece_cburnett_br
import com.goda87.ajedrez.chessboard.resources.piece_cburnett_wb
import com.goda87.ajedrez.chessboard.resources.piece_cburnett_wk
import com.goda87.ajedrez.chessboard.resources.piece_cburnett_wn
import com.goda87.ajedrez.chessboard.resources.piece_cburnett_wp
import com.goda87.ajedrez.chessboard.resources.piece_cburnett_wq
import com.goda87.ajedrez.chessboard.resources.piece_cburnett_wr
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource

/** Piece artwork: the "cburnett" set by Colin M.L. Burnett (GPLv2+), see `tools/pieces/`. */
internal val Piece.drawable: DrawableResource
    get() = when (side) {
        Side.WHITE -> when (type) {
            PieceType.KING -> Res.drawable.piece_cburnett_wk
            PieceType.QUEEN -> Res.drawable.piece_cburnett_wq
            PieceType.ROOK -> Res.drawable.piece_cburnett_wr
            PieceType.BISHOP -> Res.drawable.piece_cburnett_wb
            PieceType.KNIGHT -> Res.drawable.piece_cburnett_wn
            PieceType.PAWN -> Res.drawable.piece_cburnett_wp
        }

        Side.BLACK -> when (type) {
            PieceType.KING -> Res.drawable.piece_cburnett_bk
            PieceType.QUEEN -> Res.drawable.piece_cburnett_bq
            PieceType.ROOK -> Res.drawable.piece_cburnett_br
            PieceType.BISHOP -> Res.drawable.piece_cburnett_bb
            PieceType.KNIGHT -> Res.drawable.piece_cburnett_bn
            PieceType.PAWN -> Res.drawable.piece_cburnett_bp
        }
    }

/** Spoken name of the piece, e.g. "caballo blanco". */
internal val Piece.label: StringResource
    get() = when (side) {
        Side.WHITE -> when (type) {
            PieceType.KING -> Res.string.board_white_king
            PieceType.QUEEN -> Res.string.board_white_queen
            PieceType.ROOK -> Res.string.board_white_rook
            PieceType.BISHOP -> Res.string.board_white_bishop
            PieceType.KNIGHT -> Res.string.board_white_knight
            PieceType.PAWN -> Res.string.board_white_pawn
        }

        Side.BLACK -> when (type) {
            PieceType.KING -> Res.string.board_black_king
            PieceType.QUEEN -> Res.string.board_black_queen
            PieceType.ROOK -> Res.string.board_black_rook
            PieceType.BISHOP -> Res.string.board_black_bishop
            PieceType.KNIGHT -> Res.string.board_black_knight
            PieceType.PAWN -> Res.string.board_black_pawn
        }
    }
