package com.goda87.ajedrez.play.domain

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Side
import kotlinx.coroutines.flow.StateFlow

/** The game on this device: against someone sitting next to you, or against a bot. */
public data class LocalGame(
    val game: Game = Game.new(),
    /** Turn the board towards whoever has to move (only meaningful against a human). */
    val rotateBoard: Boolean = true,
    val opponent: Opponent = Opponent.Human,
    val players: Players = Players(),
    /** Against a bot: the result already counted in the bot results (see [RecordBotResultUseCase]). */
    val countedOutcome: BotOutcome? = null,
)

/**
 * Who plays each side, by the name shown and written to the PGN `White`/`Black` tags: a profile's nickname or a
 * bot's name, copied when the game starts so renaming a profile later does not rewrite old games. `null` = a guest
 * without a profile, or a game saved before names existed.
 *
 * [whiteProfile] and [blackProfile] are the ids of the profiles playing (`ProfileId.value`), `null` for a guest or
 * a bot: a two-player game is archived for both players.
 */
public data class Players(
    val white: String? = null,
    val black: String? = null,
    val whiteProfile: String? = null,
    val blackProfile: String? = null,
) {
    public fun of(side: Side): String? = if (side == Side.WHITE) white else black

    public fun profileOf(side: Side): String? = if (side == Side.WHITE) whiteProfile else blackProfile

    /** The profiles that played this game. */
    val profiles: Set<String> get() = setOfNotNull(whiteProfile, blackProfile)
}

/**
 * A finished or abandoned game kept in the archive. [botSide]: the side a bot played, `null` in a game between people
 * (and in games archived before it was recorded).
 */
public data class ArchivedGame(val game: Game, val players: Players = Players(), val botSide: Side? = null)

/** The game as PGN, with the players' names; unknown names stay `?`, as the PGN standard asks. */
public fun Game.toPgn(players: Players): String = toPgn(
    buildMap {
        players.white?.let { put("White", it) }
        players.black?.let { put("Black", it) }
    },
)

public sealed interface Opponent {
    /** Pass and play: both sides are people on this device. */
    public data object Human : Opponent

    /** [botId] (see [BotInfo.id]) plays [botSide]; the person plays the other side. */
    public data class Bot(val botId: String, val botSide: Side) : Opponent {
        val humanSide: Side get() = botSide.opposite
    }
}

/** The game in progress (resumed after a restart) and the archive of earlier ones. */
public interface LocalGameRepository {
    /** The current game; a fresh one if nothing was saved. */
    public val current: StateFlow<LocalGame>

    /**
     * Replaces the current game with [transform] of it. The transform sees the game of the profile it is saved for:
     * a switch of profile in between cannot send one child's game to another. Returning the same instance saves
     * nothing.
     */
    public suspend fun update(transform: (LocalGame) -> LocalGame)

    /** The active profile's finished or abandoned games, most recent first. */
    public suspend fun archived(): List<ArchivedGame>

    /** Into the active profile's archive and that of every other existing profile in [ArchivedGame.players]. */
    public suspend fun archive(game: ArchivedGame)
}

/** A bot of the gallery, as the domain sees it: names and pictures belong to the UI. */
public data class BotInfo(val id: String, val approxElo: Int)

/** The bots. Implemented on top of `libs/engine` in the data layer. */
public interface BotPlayer {
    /** Weakest first. */
    public val bots: List<BotInfo>

    /**
     * The move [botId] plays in [game]. Takes a human-looking amount of time, never answers instantly, and falls
     * back to a simple bot if the engine fails, so a game never gets stuck.
     */
    public suspend fun chooseMove(botId: String, game: Game): Move
}

/** Side shown at the bottom of the board. */
public val LocalGame.orientation: Side
    get() = when {
        opponent is Opponent.Bot -> opponent.humanSide
        rotateBoard -> game.position.sideToMove
        else -> Side.WHITE
    }

/** Whether the bot has to move now. */
public val LocalGame.isBotTurn: Boolean
    get() = opponent is Opponent.Bot && !game.isOver && game.position.sideToMove == opponent.botSide

/** Sides a person may move on this device right now. */
public val LocalGame.humanSides: Set<Side>
    get() = when {
        game.isOver -> emptySet()
        opponent is Opponent.Bot -> setOf(opponent.humanSide)
        else -> Side.entries.toSet()
    }

/**
 * Names a game by its start and its moves, so another feature (the review) can point at a game of the archive
 * without ids: the same moves are the same game to analyse. FNV-1a, 64 bits, in hex.
 */
public val Game.contentKey: String
    get() {
        var hash = ContentKey.OFFSET
        val text = initialPosition.fen + moves.joinToString(separator = " ", prefix = "|") { it.uci }
        text.encodeToByteArray().forEach { byte ->
            hash = (hash xor (byte.toLong() and ContentKey.BYTE_MASK)) * ContentKey.PRIME
        }
        return hash.toULong().toString(ContentKey.RADIX)
    }

private object ContentKey {
    const val OFFSET = -0x340d631b7bdddcdbL
    const val PRIME = 0x100000001b3L
    const val BYTE_MASK = 0xffL
    const val RADIX = 16
}
