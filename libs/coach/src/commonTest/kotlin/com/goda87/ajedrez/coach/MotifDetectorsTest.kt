package com.goda87.ajedrez.coach

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Piece
import com.goda87.ajedrez.chess.PieceType
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chess.Square
import kotlin.test.Test
import kotlin.test.assertEquals

/** Each detector: at least three positions where it fires and two where it must not (plan 3.2). */
class MotifDetectorsTest {
    private fun sq(name: String) = requireNotNull(Square.parse(name))

    private fun fen(fen: String) = Position.fromFen(fen)

    /** The position after [san] moves from the start. */
    private fun after(vararg san: String) = san.fold(Game.new()) { g, m -> g.playSan(m) }.position

    private fun MotifDetector.on(position: Position, uci: String, previous: String? = null, best: String? = null) =
        detect(MoveContext(position, move(uci), previous?.let(::move), best?.let(::move)))

    private fun MotifDetector.onSan(position: Position, san: String, previous: String? = null) =
        detect(MoveContext(position, position.parseSan(san), previous?.let(::move)))

    // --- Mate in one ---

    @Test
    fun missedMateInOne() {
        val d = MissedMateInOneDetector
        assertEquals(
            listOf(Motif.MissedMateInOne(move("a1a8"), PieceType.ROOK)),
            d.on(fen("6k1/5ppp/8/8/8/8/8/R5K1 w - - 0 1"), "g1f2"),
        )
        val scholar = after("e4", "e5", "Bc4", "Nc6", "Qh5", "Nf6")
        assertEquals(listOf(Motif.MissedMateInOne(move("h5f7"), PieceType.QUEEN)), d.onSan(scholar, "d3"))
        assertEquals(
            listOf(Motif.MissedMateInOne(move("d8h4"), PieceType.QUEEN)),
            d.onSan(after("f3", "e5", "g4"), "Nc6"),
        )
        // Negative: the mate was played; there was no mate.
        assertEquals(emptyList(), d.on(fen("6k1/5ppp/8/8/8/8/8/R5K1 w - - 0 1"), "a1a8"))
        assertEquals(emptyList(), d.onSan(Position.START, "e4"))
    }

    @Test
    fun allowedMateInOne() {
        val d = AllowedMateInOneDetector
        assertEquals(listOf(Motif.AllowedMateInOne(move("d8h4"), PieceType.QUEEN)), d.onSan(after("f3", "e5"), "g4"))
        assertEquals(
            listOf(Motif.AllowedMateInOne(move("h5f7"), PieceType.QUEEN)),
            d.onSan(after("e4", "e5", "Bc4", "Nc6", "Qh5"), "Nf6"),
        )
        // A pawn move elsewhere leaves the back rank weak.
        val backRank = fen("6k1/5ppp/8/1p6/8/8/5PPP/R5K1 b - - 0 1")
        assertEquals(listOf(Motif.AllowedMateInOne(move("a1a8"), PieceType.ROOK)), d.on(backRank, "b5b4"))
        // Negative: an ordinary opening move; making luft keeps the back rank safe.
        assertEquals(emptyList(), d.onSan(Position.START, "e4"))
        assertEquals(emptyList(), d.on(backRank, "h7h6"))
    }

    // --- Material ---

    @Test
    fun hangingPiece() {
        val d = HangingPieceDetector
        val bishop = Motif.HangingPiece(sq("a6"), Piece(Side.WHITE, PieceType.BISHOP), sq("b7"), PieceType.PAWN)
        assertEquals(listOf(bishop), d.onSan(after("e4", "e5"), "Ba6"))
        val queen = Motif.HangingPiece(sq("e5"), Piece(Side.WHITE, PieceType.QUEEN), sq("c6"), PieceType.KNIGHT)
        assertEquals(listOf(queen), d.onSan(after("e4", "e5", "Qh5", "Nc6"), "Qxe5+"))
        val pawn = Motif.HangingPiece(sq("e5"), Piece(Side.BLACK, PieceType.PAWN), sq("d4"), PieceType.PAWN)
        assertEquals(listOf(pawn), d.onSan(after("d4"), "e5"))
        // Negative: e5 is defended by the knight, and Nxe5 would give a knight for a pawn; nothing is attacked.
        assertEquals(emptyList(), d.onSan(after("e4", "e5", "Nf3"), "Nc6"))
        assertEquals(emptyList(), d.onSan(Position.START, "e4"))
    }

    @Test
    fun aPieceAttackedOnlyByAPinnedPieceIsNotHanging() {
        // Bf3 goes where the d4 knight "attacks", but the knight is pinned to its king by the d1 rook.
        assertEquals(emptyList(), HangingPieceDetector.on(fen("3k4/8/8/8/3n4/8/8/3RK2B w - - 0 1"), "h1f3"))
        // Without the pin (rook on a1), the same bishop hangs.
        val unpinned = HangingPieceDetector.on(fen("3k4/8/8/8/3n4/8/8/R3K2B w - - 0 1"), "h1f3")
        assertEquals(listOf(sq("f3")), unpinned.map { (it as Motif.HangingPiece).square })
    }

    @Test
    fun missedCapture() {
        val d = MissedCaptureDetector
        val bishop = Piece(Side.WHITE, PieceType.BISHOP)
        assertEquals(
            listOf(Motif.MissedCapture(move("b7a6"), bishop)),
            d.on(after("e4", "e5", "Ba6"), "b8c6", best = "b7a6"),
        )
        val pawn = Piece(Side.BLACK, PieceType.PAWN)
        assertEquals(listOf(Motif.MissedCapture(move("d4e5"), pawn)), d.on(after("d4", "e5"), "g1f3", best = "d4e5"))
        val queen = Piece(Side.WHITE, PieceType.QUEEN)
        val inCheck = after("e4", "e5", "Qh5", "Nc6", "Qxe5+")
        assertEquals(listOf(Motif.MissedCapture(move("c6e5"), queen)), d.on(inCheck, "f8e7", best = "c6e5"))
        // Negative: the capture was played; the engine preferred a quiet move; no engine opinion.
        assertEquals(emptyList(), d.on(after("d4", "e5"), "d4e5", best = "d4e5"))
        assertEquals(emptyList(), d.on(Position.START, "d2d4", best = "e2e4"))
        assertEquals(emptyList(), d.on(after("d4", "e5"), "g1f3"))
    }

    @Test
    fun badTrade() {
        val d = BadTradeDetector
        assertEquals(
            listOf(Motif.BadTrade(PieceType.QUEEN, PieceType.PAWN)),
            d.onSan(after("e4", "e5", "Qh5", "Nc6"), "Qxe5+"),
        )
        assertEquals(
            listOf(Motif.BadTrade(PieceType.ROOK, PieceType.KNIGHT)),
            d.on(fen("4k3/8/2p5/3n4/8/8/8/3RK3 w - - 0 1"), "d1d5"),
        )
        assertEquals(
            listOf(Motif.BadTrade(PieceType.BISHOP, PieceType.PAWN)),
            d.on(fen("4k3/8/2p5/3p4/8/8/6B1/4K3 w - - 0 1"), "g2d5"),
        )
        // Negative: the knight was undefended; knight for knight is even.
        assertEquals(emptyList(), d.on(fen("4k3/8/8/3n4/8/8/8/3RK3 w - - 0 1"), "d1d5"))
        assertEquals(emptyList(), d.on(fen("4k3/8/2p5/3n4/8/4N3/8/4K3 w - - 0 1"), "e3d5"))
    }

    // --- Tactics ---

    @Test
    fun fork() {
        val d = ForkDetector
        val knight = d.on(fen("r3k3/8/8/1N6/8/8/8/4K3 w - - 0 1"), "b5c7").single() as Motif.Fork
        assertEquals(setOf(sq("a8"), sq("e8")), knight.targets.toSet())
        val pawn = d.on(fen("4k3/8/8/2n1b3/8/3P4/8/4K3 w - - 0 1"), "d3d4").single() as Motif.Fork
        assertEquals(setOf(sq("c5"), sq("e5")), pawn.targets.toSet())
        val queen = d.on(fen("r7/4k2r/8/8/8/8/8/1Q4K1 w - - 0 1"), "b1e4").single() as Motif.Fork
        assertEquals(setOf(sq("a8"), sq("h7"), sq("e7")), queen.targets.toSet())
        // Negative: a check with nothing else attacked; two pawns are no fork.
        assertEquals(emptyList(), d.on(fen("r3k3/8/8/1N6/8/8/8/4K3 w - - 0 1"), "b5d6"))
        assertEquals(emptyList(), d.on(fen("4k3/8/8/2p1p3/8/3P4/8/4K3 w - - 0 1"), "d3d4"))
    }

    @Test
    fun pin() {
        val d = PinAndSkewerDetector
        assertEquals(
            listOf(Motif.Pin(sq("b5"), sq("c6"), sq("e8"), PieceType.KNIGHT, PieceType.KING)),
            d.on(fen("4k3/8/2n5/8/8/8/8/4KB2 w - - 0 1"), "f1b5"),
        )
        assertEquals(
            listOf(Motif.Pin(sq("d1"), sq("d5"), sq("d8"), PieceType.BISHOP, PieceType.QUEEN)),
            d.on(fen("3q2k1/8/8/3b4/8/8/8/R5K1 w - - 0 1"), "a1d1"),
        )
        assertEquals(
            listOf(Motif.Pin(sq("b4"), sq("c3"), sq("e1"), PieceType.KNIGHT, PieceType.KING)),
            d.on(fen("4k3/8/8/b7/8/2N5/8/4K3 b - - 0 1"), "a5b4"),
        )
        // Negative: two pieces of equal value; the piece in front is our own.
        assertEquals(emptyList(), d.on(fen("3b2k1/8/8/3n4/8/8/8/R5K1 w - - 0 1"), "a1d1"))
        assertEquals(emptyList(), d.on(fen("3q2k1/8/8/3N4/8/8/8/R5K1 w - - 0 1"), "a1d1"))
    }

    @Test
    fun skewer() {
        val d = PinAndSkewerDetector
        assertEquals(
            listOf(Motif.Skewer(sq("e1"), sq("e5"), sq("e8"), PieceType.KING, PieceType.QUEEN)),
            d.on(fen("4q3/8/8/4k3/8/8/8/R5K1 w - - 0 1"), "a1e1"),
        )
        assertEquals(
            listOf(Motif.Skewer(sq("b2"), sq("d4"), sq("g7"), PieceType.QUEEN, PieceType.ROOK)),
            d.on(fen("6k1/6r1/8/8/3q4/8/8/2B4K w - - 0 1"), "c1b2"),
        )
        assertEquals(
            listOf(Motif.Skewer(sq("d4"), sq("b4"), sq("a4"), PieceType.KING, PieceType.ROOK)),
            d.on(fen("8/8/8/8/rk6/8/8/3Q2K1 w - - 0 1"), "d1d4"),
        )
        // Negative: only a pawn behind the king; nothing behind it at all.
        assertEquals(emptyList(), d.on(fen("8/4p3/8/4k3/8/8/8/R5K1 w - - 0 1"), "a1e1"))
        assertEquals(emptyList(), d.on(fen("8/8/8/4k3/8/8/8/R5K1 w - - 0 1"), "a1e1"))
    }

    @Test
    fun discoveredAttack() {
        val d = DiscoveredAttackDetector
        assertEquals(
            listOf(Motif.DiscoveredAttack(sq("e1"), sq("e7"), PieceType.ROOK, PieceType.QUEEN)),
            d.on(fen("4k3/4q3/8/8/4N3/8/8/4RK2 w - - 0 1"), "e4c5"),
        )
        assertEquals(
            listOf(Motif.DiscoveredAttack(sq("b1"), sq("g6"), PieceType.BISHOP, PieceType.ROOK)),
            d.on(fen("4k3/8/6r1/8/8/3P4/8/1B2K3 w - - 0 1"), "d3d4"),
        )
        assertEquals(
            listOf(Motif.DiscoveredAttack(sq("a8"), sq("a1"), PieceType.ROOK, PieceType.QUEEN)),
            d.on(fen("r3k3/8/8/n7/8/8/8/Q3K3 b - - 0 1"), "a5c4"),
        )
        // Negative: the knight was not in the rook's way; only a pawn is uncovered.
        assertEquals(emptyList(), d.on(fen("4k3/4q3/8/8/4N3/8/8/R4K2 w - - 0 1"), "e4c5"))
        assertEquals(emptyList(), d.on(fen("4k3/4p3/8/8/4N3/8/8/4RK2 w - - 0 1"), "e4c5"))
    }

    // --- Opening principles ---

    @Test
    fun openingPrinciplesPraiseAndWarn() {
        val d = OpeningPrinciplesDetector
        assertEquals(listOf(Motif.Castled), d.on(fen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"), "e1g1"))
        assertEquals(listOf<Motif>(Motif.LostCastling), d.onSan(after("e4", "e5"), "Ke2"))
        assertEquals(listOf<Motif>(Motif.EarlyQueen), d.onSan(after("e4", "e5"), "Qh5"))
        assertEquals(
            listOf<Motif>(Motif.SamePieceTwice(sq("g5"))),
            d.onSan(after("Nf3", "e5"), "Ng5", previous = "g1f3"),
        )
        assertEquals(listOf<Motif>(Motif.Developed(sq("f3"))), d.onSan(Position.START, "Nf3"))
        assertEquals(listOf<Motif>(Motif.CentrePawn(sq("e4"))), d.onSan(Position.START, "e4"))
        assertEquals(listOf<Motif>(Motif.CentrePawn(sq("d5"))), d.onSan(after("e4"), "d5"))
    }

    @Test
    fun openingPrinciplesStayQuietWhenTheyDoNotApply() {
        val d = OpeningPrinciplesDetector
        // After move 10 the opening advice is over.
        assertEquals(emptyList(), d.on(fen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 11"), "g1f3"))
        // Taking with the queen is not "bringing it out early"; a king forced to move in check keeps quiet.
        assertEquals(emptyList(), d.onSan(after("e4", "e5", "Qh5", "Nc6"), "Qxe5+"))
        assertEquals(
            emptyList(),
            d.onSan(after("e4", "e5", "Qh5", "Nc6", "Qxe5+"), "Be7").filterIsInstance<Motif.LostCastling>(),
        )
        assertEquals(
            emptyList(),
            d.onSan(after("f4", "e5", "fxe5", "Qh4+"), "g3").filterIsInstance<Motif.LostCastling>(),
        )
        // Moving the same knight again to capture is fine.
        assertEquals(emptyList(), d.onSan(after("Nf3", "e5", "Nc3", "d6"), "Nxe5", previous = "b1c3"))
        assertEquals(emptyList(), d.onSan(after("Nf3", "e5", "h3", "d6"), "Nxe5", previous = "h2h3"))
    }

    @Test
    fun theRegistryRunsEveryDetector() {
        val motifs = Motifs.detect(MoveContext(after("e4", "e5", "Qh5", "Nc6"), move("h5e5")))
        assertEquals(true, motifs.any { it is Motif.HangingPiece })
        assertEquals(true, motifs.any { it is Motif.BadTrade })
        assertEquals(false, motifs.first().isGood)
    }
}
