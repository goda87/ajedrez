package com.goda87.ajedrez.play.data

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.GameResult
import com.goda87.ajedrez.chess.Side
import kotlinx.serialization.Serializable

/**
 * Storage format of a game: its start and UCI moves. Automatic results (mate, draws) are recomputed on load;
 * only the ones a player declares (resignation, agreement, timeout) are stored, as [manualResult].
 */
@Serializable
internal data class StoredGameDto(
    val initialFen: String,
    val moves: List<String>,
    val manualResult: String? = null,
)

@Serializable
internal data class StoredLocalGameDto(
    val game: StoredGameDto,
    val rotateBoard: Boolean = true,
)

internal fun Game.toDto(): StoredGameDto = StoredGameDto(
    initialFen = initialPosition.fen,
    moves = moves.map { it.uci },
    manualResult = result?.toManualCode(),
)

internal fun StoredGameDto.toGame(): Game =
    Game.fromUci(initialFen, moves, manualResult?.let(::manualResultFromCode))

private const val RESIGNATION = "resignation"
private const val TIMEOUT = "timeout"
private const val AGREEMENT = "agreement"

/** `null` for automatic results, which are derived from the moves. */
private fun GameResult.toManualCode(): String? = when (this) {
    is GameResult.Resignation -> "$RESIGNATION:${winner.name}"
    is GameResult.Timeout -> "$TIMEOUT:${winner.name}"
    GameResult.Agreement -> AGREEMENT
    else -> null
}

private fun manualResultFromCode(code: String): GameResult? {
    val kind = code.substringBefore(':')
    val winner = Side.entries.firstOrNull { it.name == code.substringAfter(':', "") }
    return when {
        kind == AGREEMENT -> GameResult.Agreement
        kind == RESIGNATION && winner != null -> GameResult.Resignation(winner)
        kind == TIMEOUT && winner != null -> GameResult.Timeout(winner)
        else -> null
    }
}
