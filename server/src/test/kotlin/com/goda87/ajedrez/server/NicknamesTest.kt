package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ErrorCodes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NicknamesTest {
    @Test
    fun ordinaryNicknamesPass() {
        listOf("Alba", "Peón Veloz", "Núria", "Jordi_10", "Disputa", "Pollastre", "Computadora", "Àlex-B").forEach {
            assertNull(Nicknames.problem(it), it)
        }
    }

    @Test
    fun rudeWordsAreCaughtHowEverTheyAreWritten() {
        listOf("puta", "PÚTA", "put4", "p u t a", "p.u.t.a", "Hijoputa", "FillDePuta", "MierdaSeca", "xFuckx").forEach {
            assertEquals(ErrorCodes.NICKNAME_BLOCKED, Nicknames.problem(Nicknames.normalize(it)), it)
        }
    }

    @Test
    fun noContactDetailsOrYears() {
        assertEquals(ErrorCodes.NICKNAME_DIGITS, Nicknames.problem("Ana2015"))
        assertEquals(ErrorCodes.NICKNAME_DIGITS, Nicknames.problem("600 1234"))
        assertEquals(ErrorCodes.NICKNAME_CHARACTERS, Nicknames.problem("ana@mail"))
        assertEquals(ErrorCodes.NICKNAME_CHARACTERS, Nicknames.problem("www/x"))
        assertNull(Nicknames.problem("Ana 201"))
        listOf("600 123 456", "612-34-56-78", "Ana 20 15", "1a2b3c4d").forEach {
            assertEquals(ErrorCodes.NICKNAME_DIGITS, Nicknames.problem(it), "spaced digits still add up: $it")
        }
    }

    @Test
    fun avatarsComeFromTheCatalogue() {
        assertEquals(true, Avatars.isValid("knight-red"))
        assertEquals(false, Avatars.isValid("knight"))
        assertEquals(false, Avatars.isValid("https://x/y.png"))
    }
}
