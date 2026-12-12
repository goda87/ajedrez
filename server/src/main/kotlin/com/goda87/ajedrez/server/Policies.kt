package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ErrorCodes
import java.text.Normalizer

/** The version of the terms and privacy policy an adult must accept to redeem an invitation. */
object Terms {
    /** Bump when the text changes: consents keep the version that was accepted. */
    const val CURRENT_VERSION = 1
}

/** Where a device session runs: shown to the adult next to each linked device. */
object Platforms {
    val ALL = setOf("android", "ios", "desktop", "web")
}

/**
 * Avatars come from the app's closed catalogue (docs/SAFETY_PRIVACY.md: no photos): `<piece>-<color>`, the same
 * pieces and colours as the local profiles (`ProfileAvatar` × `ProfileColor`). Moves to libs/api-contract with the
 * client (plan 5.4).
 */
object Avatars {
    private val PIECES = setOf("knight", "rook", "bishop", "queen", "king", "pawn")
    private val COLORS = setOf("red", "orange", "yellow", "green", "blue", "purple")

    fun isValid(id: String): Boolean {
        val parts = id.split('-')
        return parts.size == 2 && parts[0] in PIECES && parts[1] in COLORS
    }
}

/**
 * Children's nicknames: the only thing others see besides the avatar. Short, no contact details, nothing rude.
 * The adult types it and the club admin can rename it (docs/SAFETY_PRIVACY.md, "Moderación").
 */
object Nicknames {
    /** The same limit as local profiles, so any of them can go online. */
    const val MAX_LENGTH = 16

    /** Four digits are a year of birth or part of a phone number, however they are spaced (`600 123 456`). */
    private const val MAX_DIGITS = 3
    private val ALLOWED = Regex("[\\p{L}\\d _.-]+")
    private val LEET = mapOf('0' to 'o', '1' to 'i', '3' to 'e', '4' to 'a', '5' to 's', '7' to 't', '8' to 'b')

    private val blocked: BlockedWords by lazy { BlockedWords.load() }

    /** Trimmed, with inner runs of spaces collapsed: "  Ana  M " is "Ana M". */
    fun normalize(raw: String): String = raw.trim().split(Regex("\\s+")).joinToString(" ")

    /** Why [nickname] (already [normalize]d) is refused, as an error code, or `null` when it is fine. */
    fun problem(nickname: String): String? = when {
        nickname.isEmpty() || nickname.length > MAX_LENGTH -> ErrorCodes.NICKNAME_LENGTH
        !ALLOWED.matches(nickname) -> ErrorCodes.NICKNAME_CHARACTERS
        nickname.count(Char::isDigit) > MAX_DIGITS -> ErrorCodes.NICKNAME_DIGITS
        blocked.matches(fold(nickname)) -> ErrorCodes.NICKNAME_BLOCKED
        else -> null
    }

    /** "Pú7a" and "p.u.t.a" read the same: lower case, no accents, digits as the letters they imitate. */
    internal fun fold(nickname: String): String = Normalizer.normalize(nickname.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}"), "")
        .map { LEET[it] ?: it }
        .joinToString("")

    /**
     * `blocked-nicknames.txt`: a plain line is a whole word, matched against every word of the nickname and
     * against all of it with the separators removed ("p u t a"); a `~` line matches anywhere, for words that do
     * not hide inside innocent ones (a plain "puta" would refuse "Disputa").
     */
    private class BlockedWords(private val words: Set<String>, private val anywhere: List<String>) {
        fun matches(folded: String): Boolean {
            val tokens = folded.split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
            val joined = tokens.joinToString("")
            return (tokens + joined).any { it in words } || anywhere.any { it in joined }
        }

        companion object {
            fun load(): BlockedWords {
                val lines = Nicknames::class.java.getResourceAsStream("/blocked-nicknames.txt")
                    ?.bufferedReader()
                    ?.readLines()
                    .orEmpty()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() && !it.startsWith("#") }
                val (anywhere, words) = lines.partition { it.startsWith("~") }

                // Separators are dropped, as in the nickname: "fill de puta" matches "FillDePuta".
                fun letters(word: String) = fold(word).filter { it in 'a'..'z' }
                return BlockedWords(words.map(::letters).toSet(), anywhere.map { letters(it.drop(1)) })
            }
        }
    }
}
