package com.goda87.ajedrez.chess

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece as KPiece
import com.github.bhlangonijr.chesslib.PieceType as KPieceType
import com.github.bhlangonijr.chesslib.Side as KSide
import com.github.bhlangonijr.chesslib.Square as KSquare
import com.github.bhlangonijr.chesslib.move.Move as KMove

/**
 * The only place that touches kchesslib (ADR-0005). It is used for move generation, check detection and FEN
 * normalisation; everything else (SAN, PGN, results) is ours. A fresh [Board] is built for every call, so
 * [Position] stays immutable and thread-safe.
 */
internal object KChessAdapter {
    internal class Snapshot(
        val fen: String,
        val repetitionKey: String,
        val legalMoves: List<Move>,
        val isCheck: Boolean,
        val opponentInCheck: Boolean,
    )

    fun snapshot(fen: String): Snapshot {
        val board = load(fen)
        val sideToMove = board.sideToMove
        val opponentKing = board.getKingSquare(sideToMove.flip())
        return Snapshot(
            fen = board.fen,
            repetitionKey = board.getFen(includeCounters = false, onlyOutputEnPassantIfCapturable = true),
            legalMoves = board.legalMoves().map { it.toMove() },
            isCheck = board.isKingAttacked,
            opponentInCheck = opponentKing != KSquare.NONE && board.squareAttackedBy(opponentKing, sideToMove) != 0L,
        )
    }

    /** FEN after [move]. The caller guarantees the move is legal. */
    fun play(fen: String, move: Move): String {
        val board = load(fen)
        board.doMove(move.toKMove(board.sideToMove))
        return board.fen
    }

    private fun load(fen: String): Board = Board().apply { loadFromFen(fen) }

    private fun KMove.toMove(): Move = Move(
        from = Square(from.ordinal),
        to = Square(to.ordinal),
        promotion = promotion.takeIf { it != KPiece.NONE }?.pieceType?.toPieceType(),
    )

    private fun Move.toKMove(side: KSide): KMove = KMove(
        KSquare.squareAt(from.index),
        KSquare.squareAt(to.index),
        promotion?.let { KPiece.make(side, KPieceType.valueOf(it.name)) } ?: KPiece.NONE,
    )

    private fun KPieceType.toPieceType(): PieceType = PieceType.valueOf(name)
}
