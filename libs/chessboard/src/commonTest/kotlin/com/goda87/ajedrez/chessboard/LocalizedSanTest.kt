package com.goda87.ajedrez.chessboard

import kotlin.test.Test
import kotlin.test.assertEquals

class LocalizedSanTest {
    private val spanish = "RDTAC"

    @Test
    fun swapsThePieceLettersOnly() {
        assertEquals("Cf3", LocalizedSan.of("Nf3", spanish))
        assertEquals("Axb5+", LocalizedSan.of("Bxb5+", spanish))
        assertEquals("Dxf7#", LocalizedSan.of("Qxf7#", spanish))
        assertEquals("Tad1", LocalizedSan.of("Rad1", spanish))
        assertEquals("Rxe2", LocalizedSan.of("Kxe2", spanish))
        assertEquals("Cbd7", LocalizedSan.of("Nbd7", spanish))
    }

    @Test
    fun pawnsCastlingAndPromotionsKeepTheirShape() {
        assertEquals("e4", LocalizedSan.of("e4", spanish))
        assertEquals("bxc6", LocalizedSan.of("bxc6", spanish))
        assertEquals("O-O-O", LocalizedSan.of("O-O-O", spanish))
        assertEquals("e8=D+", LocalizedSan.of("e8=Q+", spanish))
        assertEquals("axb1=C", LocalizedSan.of("axb1=N", spanish))
    }

    @Test
    fun englishOrBrokenLettersLeaveTheMoveAsItIs() {
        assertEquals("Nf3", LocalizedSan.of("Nf3", "KQRBN"))
        assertEquals("Nf3", LocalizedSan.of("Nf3", ""))
    }
}
