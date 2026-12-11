package com.goda87.ajedrez.play.data

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.GameResult
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.play.domain.ArchivedGame
import com.goda87.ajedrez.play.domain.BotOutcome
import com.goda87.ajedrez.play.domain.LocalGame
import com.goda87.ajedrez.play.domain.Opponent
import com.goda87.ajedrez.play.domain.Players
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
    /** The players' names (`Players`); absent in games saved before names existed. */
    val white: String? = null,
    val black: String? = null,
    /** The players' profile ids; absent for guests, bots and games saved before they were recorded. */
    val whiteProfile: String? = null,
    val blackProfile: String? = null,
    /** In the archive, the `Side` name a bot played; absent between people and in games archived before. */
    val botSide: String? = null,
)

@Serializable
internal data class StoredLocalGameDto(
    val game: StoredGameDto,
    val rotateBoard: Boolean = true,
    /** `null` = pass and play (also what games saved before bots existed decode to). */
    val bot: StoredBotDto? = null,
    /** `BotOutcome` name already counted in the bot results; absent before results existed. */
    val counted: String? = null,
)

/** [botId] is a `BotCatalog` id; [botSide] a `Side` name. */
@Serializable
internal data class StoredBotDto(val botId: String, val botSide: String)

internal fun LocalGame.toDto(): StoredLocalGameDto = StoredLocalGameDto(
    game = ArchivedGame(game, players).toDto(),
    rotateBoard = rotateBoard,
    bot = (opponent as? Opponent.Bot)?.let { StoredBotDto(it.botId, it.botSide.name) },
    counted = countedOutcome?.name,
)

internal fun StoredLocalGameDto.toLocalGame(): LocalGame = LocalGame(
    game = game.toGame(),
    players = game.players,
    rotateBoard = rotateBoard,
    opponent = bot?.let { stored ->
        val side = Side.entries.firstOrNull { it.name == stored.botSide }
        side?.let { Opponent.Bot(stored.botId, it) }
    } ?: Opponent.Human,
    countedOutcome = BotOutcome.entries.firstOrNull { it.name == counted },
)

internal fun Game.toDto(): StoredGameDto = StoredGameDto(
    initialFen = initialPosition.fen,
    moves = moves.map { it.uci },
    manualResult = result?.toManualCode(),
)

internal fun ArchivedGame.toDto(): StoredGameDto = game.toDto().copy(
    white = players.white,
    black = players.black,
    whiteProfile = players.whiteProfile,
    blackProfile = players.blackProfile,
    botSide = botSide?.name,
)

internal fun StoredGameDto.toArchivedGame(): ArchivedGame =
    ArchivedGame(toGame(), players, Side.entries.firstOrNull { it.name == botSide })

private val StoredGameDto.players: Players get() = Players(white, black, whiteProfile, blackProfile)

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
