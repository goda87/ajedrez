package com.goda87.ajedrez.chessboard

import androidx.compose.runtime.Composable
import com.goda87.ajedrez.chessboard.resources.Res
import com.goda87.ajedrez.chessboard.resources.board_san_pieces
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/**
 * Algebraic notation with the piece letters of the UI language: "Nf3" is "Cf3" in Spanish and Catalan. Only what is
 * shown changes; games, PGN and the engine keep the standard English letters.
 */
public object LocalizedSan {
    /** The English letters, in the order of [letters]: king, queen, rook, bishop, knight. */
    private const val ENGLISH = "KQRBN"

    /**
     * [san] with each English piece letter replaced by its counterpart in [letters]. SAN never uses those capitals
     * for anything else (files are lower case, castling is `O-O`), so a letter-by-letter swap is safe.
     */
    public fun of(san: String, letters: String): String {
        if (letters.length != ENGLISH.length) return san
        return san.map { char -> ENGLISH.indexOf(char).takeIf { it >= 0 }?.let(letters::get) ?: char }.joinToString("")
    }

    /** [san] in the piece letters of the current language, outside composition (tests, previews of text). */
    public suspend fun of(san: String): String = of(san, getString(Res.string.board_san_pieces))
}

/** [san] in the piece letters of the device's language. */
@Composable
public fun localizedSan(san: String): String = LocalizedSan.of(san, stringResource(Res.string.board_san_pieces))
